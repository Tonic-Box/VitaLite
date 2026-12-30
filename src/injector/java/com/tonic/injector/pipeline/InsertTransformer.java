package com.tonic.injector.pipeline;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.FieldInsn;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Shift;
import com.tonic.injector.types.InstructionMatcher;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.Gates;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.injector.util.MethodUtil;
import com.tonic.injector.util.Mixins;
import com.tonic.injector.util.TransformerUtil;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.TypeDescriptor;
import com.tonic.util.MappingProvider;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Calls a hook at chosen instructions of a method, or lets it edit the code itself there or as a whole.
 */
public final class InsertTransformer
{
    private static final Set<AtTarget> FIELD_TARGETS = EnumSet.of(AtTarget.GETFIELD, AtTarget.PUTFIELD, AtTarget.GETSTATIC, AtTarget.PUTSTATIC);

    private InsertTransformer()
    {
    }

    /**
     * Applies a hook at the instructions its injection point matches, or once to the whole method when it has none, recording a failure when it cannot be applied.
     *
     * @param mixin the mixin class
     * @param method the hook
     */
    public static void patch(ClassFile mixin, MethodEntry method)
    {
        String hook = "@Insert " + mixin.getClassName() + "." + method.getName();
        try
        {
            Insert insert = Annotations.get(method, Insert.class);
            MethodEntry target = TransformerUtil.requireTargetMethod(hook, mixin, insert.method(), insert.desc());
            if (target == null)
            {
                return;
            }
            ClassFile owner = target.getClassFile();
            if (!insert.raw())
            {
                InjectTransformer.patch(owner, mixin, method);
            }
            CodeWriter code = new CodeWriter(target);
            if (insert.at().value() == AtTarget.NONE)
            {
                if (InjectionFailures.require(insert.raw(), hook + ": only a raw hook can leave at unset"))
                {
                    edit(mixin, method, owner, List.of(code));
                    code.write();
                    System.out.println("Successfully applied " + method.getName() + " to " + target.getName());
                }
                return;
            }
            List<Integer> matches = InstructionMatcher.findMatches(code, insert.at(), insert.slice(), MappingProvider.getClass(Mixins.target(mixin)), !Mixins.isRuneLite(mixin));
            List<Integer> chosen = TransformerUtil.select(hook + " in " + target.getName() + target.getDesc(), ofTarget(code, matches, insert.at(), owner), insert.expectedMatches(), insert.all(), insert.ordinal());
            if (chosen == null)
            {
                return;
            }
            for (int i = chosen.size() - 1; i >= 0; i--)
            {
                Instruction point = code.getInstructionList().get(chosen.get(i));
                if (!insert.raw())
                {
                    call(code, point, owner, method, insert);
                }
                else
                {
                    edit(mixin, method, owner, List.of(code, point));
                }
            }
            code.write();
            System.out.println("Successfully applied " + method.getName() + " at " + chosen.size() + " point(s) of " + target.getName());
        }
        catch (Exception | LinkageError e)
        {
            InjectionFailures.record(hook + ": " + e);
            e.printStackTrace();
        }
    }

    private static void edit(ClassFile mixin, MethodEntry hook, ClassFile owner, List<Object> arguments) throws ReflectiveOperationException
    {
        List<Object> passed = new ArrayList<>(arguments);
        if (hook.getTypeDescriptor().getArgumentTypes().length > arguments.size())
        {
            passed.add(0, owner);
        }
        TransformerUtil.invokeRaw(mixin, hook, passed.toArray());
    }

    private static void call(CodeWriter code, Instruction point, ClassFile owner, MethodEntry hook, Insert insert)
    {
        MethodEntry target = code.getMethodEntry();
        int parameter = insert.storeIntoParameter();
        CodeBuilder snippet = Gates.around(insert.gate(), body ->
        {
            MethodUtil.invokeHook(body, owner, target, hook, parameter < 0);
            if (parameter >= 0)
            {
                storeIntoParameter(body, target, hook, parameter);
            }
        });
        if (insert.at().value() == AtTarget.HEAD)
        {
            code.insertBefore(point, snippet.assemble(owner));
        }
        else if (insert.at().shift() == Shift.HEAD || Code.exits(point))
        {
            code.insertEntryBefore(point, snippet.assemble(owner));
        }
        else
        {
            code.insertAfter(point, snippet.assemble(owner));
        }
    }

    private static void storeIntoParameter(CodeBuilder body, MethodEntry target, MethodEntry hook, int parameter)
    {
        TypeDescriptor[] parameters = target.getTypeDescriptor().getArgumentTypes();
        if (parameter >= parameters.length)
        {
            throw new IllegalArgumentException("storeIntoParameter " + parameter + " but " + target.getName() + target.getDesc() + " has " + parameters.length + " parameters");
        }
        TypeDescriptor returned = hook.getTypeDescriptor().getReturnType();
        TypeDescriptor type = parameters[parameter];
        if (returned.getSort() != type.getSort())
        {
            throw new IllegalArgumentException("the hook returns " + returned + " but parameter " + parameter + " of " + target.getName() + target.getDesc() + " is " + type);
        }
        int slot = Code.firstParameterSlot(target);
        for (int i = 0; i < parameter; i++)
        {
            slot += parameters[i].getSize();
        }
        if (type.getSort() == TypeDescriptor.OBJECT && !returned.equals(type))
        {
            body.checkcast(type);
        }
        body.store(type, slot);
    }

    private static List<Integer> ofTarget(CodeWriter code, List<Integer> matches, At pattern, ClassFile target)
    {
        if (!FIELD_TARGETS.contains(pattern.value()) || pattern.target().contains(".") || !pattern.owner().isEmpty())
        {
            return matches;
        }
        List<Instruction> instructions = code.getInstructionList();
        return matches.stream().filter(index -> declares(target, ((FieldInsn) instructions.get(index)).getOwnerClass())).collect(Collectors.toList());
    }

    private static boolean declares(ClassFile target, String fieldOwner)
    {
        return fieldOwner.equals(target.getClassName()) || fieldOwner.equals(target.getSuperClassName()) || target.getInterfaceNames().contains(fieldOwner);
    }
}
