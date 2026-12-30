package com.tonic.injector.pipeline;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.PutFieldInstruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.Injector;
import com.tonic.injector.annotations.FieldHook;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.Mixins;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.constpool.FieldRefItem;
import com.tonic.yabr.parser.constpool.Item;
import com.tonic.yabr.type.TypeDescriptor;
import com.tonic.util.MappingProvider;
import com.tonic.util.dto.JField;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lets hooks veto writes to client fields.
 */
public final class FieldHookTransformer
{
    private static final String WRITE = "write";
    private static final String AFTER = "after";
    private static final Map<MethodEntry, JField> HOOKS = new LinkedHashMap<>();

    private FieldHookTransformer()
    {
    }

    /**
     * Copies a field hook into the class owning its field and registers it for instrumentation.
     *
     * @param mixin the mixin class
     * @param method the hook, which takes the value being written and returns whether to keep the write
     */
    public static void patch(ClassFile mixin, MethodEntry method)
    {
        JField field = MappingProvider.getField(MappingProvider.getClass(Mixins.target(mixin)), Annotations.get(method, FieldHook.class).value());
        InjectTransformer.patch(Injector.gamepack.get(field.getOwnerObfuscatedName()), mixin, method);
        HOOKS.put(method, field);
    }

    /**
     * Routes every write of a hooked field in a class through its hook.
     *
     * @param classFile the class to instrument
     */
    public static void instrument(ClassFile classFile)
    {
        for (Map.Entry<MethodEntry, JField> hooked : HOOKS.entrySet())
        {
            MethodEntry hook = hooked.getKey();
            if (!writes(classFile.getConstPool(), hooked.getValue()))
            {
                continue;
            }
            for (CodeWriter code : Code.bodies(classFile))
            {
                MethodEntry method = code.getMethodEntry();
                if (!method.getName().equals(hook.getName()) || !method.getDesc().equals(hook.getDesc()))
                {
                    instrument(code, hooked.getValue(), hook);
                    code.write();
                }
            }
        }
    }

    private static boolean writes(ConstPool constPool, JField field)
    {
        for (Item<?> item : constPool.getItems())
        {
            if (item instanceof FieldRefItem && matches(field, ((FieldRefItem) item).getClassName(), ((FieldRefItem) item).getName(), ((FieldRefItem) item).getDescriptor()))
            {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(JField field, String owner, String name, String descriptor)
    {
        return owner.equals(field.getOwnerObfuscatedName()) && name.equals(field.getObfuscatedName()) && descriptor.equals(field.getDescriptor());
    }

    private static void instrument(CodeWriter code, JField field, MethodEntry hook)
    {
        TypeDescriptor type = TypeDescriptor.parse(field.getDescriptor());
        List<Instruction> instructions = code.getInstructionList();
        for (int i = instructions.size() - 1; i >= 0; i--)
        {
            Instruction instruction = instructions.get(i);
            if (!(instruction instanceof PutFieldInstruction))
            {
                continue;
            }
            PutFieldInstruction write = (PutFieldInstruction) instruction;
            if (write.isStatic() != field.isStatic() || !matches(field, write.getOwnerClass(), write.getFieldName(), write.getFieldDescriptor()))
            {
                continue;
            }
            CodeBuilder guard = CodeBuilder.detached().externalLabel(AFTER);
            if (field.isStatic() && type.getSize() == 1)
            {
                guard.dup();
            }
            else
            {
                guard.dup2();
            }
            ShadowTransformer.multiply(guard, field.getGetter(), field.getDescriptor());
            if (field.isStatic())
            {
                guard.invokestatic(field.getOwnerObfuscatedName(), hook.getName(), hook.getDesc());
            }
            else
            {
                guard.invokevirtual(field.getOwnerObfuscatedName(), hook.getName(), hook.getDesc());
            }
            guard.ifne(WRITE).pop(type);
            if (!field.isStatic())
            {
                guard.pop();
            }
            guard.goto_(AFTER).label(WRITE);
            code.insertEntryBefore(write, guard.assemble(Code.owner(code)).bindLabel(AFTER, code.next(write)));
        }
    }
}
