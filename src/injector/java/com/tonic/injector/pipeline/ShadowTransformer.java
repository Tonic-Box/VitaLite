package com.tonic.injector.pipeline;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.FieldInsn;
import com.tonic.yabr.analysis.instruction.GetFieldInstruction;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Shadow;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.injector.util.Mixins;
import com.tonic.injector.util.TransformerUtil;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;
import com.tonic.yabr.type.TypeDescriptor;
import com.tonic.util.MappingProvider;
import com.tonic.util.dto.JClass;
import com.tonic.util.dto.JField;

import java.util.Arrays;
import java.util.List;

/**
 * Connects the placeholder members a mixin declares to the real members of the class it targets.
 */
public final class  ShadowTransformer
{
    private ShadowTransformer()
    {
    }

    /**
     * Gives the target class a method that forwards a mixin's placeholder method to the real one.
     *
     * @param mixin the mixin class
     * @param method the placeholder method
     * @throws IllegalArgumentException if a RuneLite method of that name and those parameters does not exist
     */
    public static void patch(ClassFile mixin, MethodEntry method)
    {
        Shadow shadow = Annotations.get(method, Shadow.class);
        ClassFile site = TransformerUtil.getBaseClass(mixin);
        if (shadow.isRuneLites())
        {
            bridge(site, method, shadow.value());
            return;
        }
        String targetName = Mixins.target(mixin);
        MethodEntry real = TransformerUtil.requireTargetMethod("@Shadow " + mixin.getClassName() + "." + method.getName(), mixin, shadow.value(), null);
        if (real == null)
        {
            return;
        }
        ClassFile owner = real.getClassFile();
        Number garbage = Mixins.isRuneLite(mixin) ? null : MappingProvider.getMethod(MappingProvider.getClass(targetName), shadow.value()).getGarbageValue();
        TypeDescriptor[] parameters = method.getTypeDescriptor().getArgumentTypes();
        TypeDescriptor[] realParameters = real.getTypeDescriptor().getArgumentTypes();
        boolean realStatic = AccessFlags.isStatic(real.getAccess());
        boolean shadowStatic = AccessFlags.isStatic(method.getAccess());
        boolean receiverFirst = realStatic && !shadowStatic && realParameters.length > 0 && owner.getClassName().equals(realParameters[0].getInternalName());
        boolean receiverParameter = !realStatic && shadowStatic && parameters.length > 0;
        int first = receiverFirst ? 1 : 0;
        int skip = receiverParameter ? 1 : 0;
        int slot = shadowStatic ? 0 : 1;
        CodeBuilder body = CodeBuilder.detached();
        if (!realStatic || receiverFirst)
        {
            body.aload(0);
            if (receiverParameter)
            {
                if (!owner.getClassName().equals(parameters[0].getInternalName()))
                {
                    body.checkcast(owner.getClassName());
                }
                slot += parameters[0].getSize();
            }
        }
        Code.forward(body, List.of(parameters).subList(skip, parameters.length), List.of(realParameters).subList(first, realParameters.length), slot);
        if (garbage != null && realParameters.length > parameters.length - skip + first)
        {
            garbage(body, garbage, realParameters[realParameters.length - 1]);
        }
        Code.invoke(body, owner, real);
        Code.define(site, method.getAccess() & ~AccessFlags.ACC_ABSTRACT, method.getName(), method.getDesc(), result(body, real.getTypeDescriptor().getReturnType(), method.getTypeDescriptor().getReturnType()));
    }

    /**
     * Points every use of a mixin's placeholder field at the real client field, with its multiplier applied.
     *
     * @param mixin the mixin class
     * @param field the placeholder field
     */
    public static void patch(ClassFile mixin, FieldEntry field)
    {
        try
        {
            JClass mapped = MappingProvider.getClass(Mixins.target(mixin));
            JField real = MappingProvider.getField(mapped, Annotations.get(field, Shadow.class).value());
            for (CodeWriter code : Code.bodies(mixin))
            {
                redirect(code, mixin.getClassName(), field, real);
                code.write();
            }
        }
        catch (RuntimeException e)
        {
            InjectionFailures.record("@Shadow " + mixin.getClassName() + "." + field.getName() + ": " + e);
            e.printStackTrace();
        }
    }

    /**
     * Points every use of a mixin's placeholder field at the RuneLite field it names.
     *
     * @param mixin the mixin class
     * @param field the placeholder field
     * @param target the RuneLite class the mixin targets, or null when it is missing
     */
    public static void patch(ClassFile mixin, FieldEntry field, ClassFile target)
    {
        String name = Annotations.get(field, Shadow.class).value();
        boolean present = target != null && target.getFields().stream().anyMatch(candidate -> candidate.getName().equals(name) && candidate.getDesc().equals(field.getDesc()));
        if (!InjectionFailures.require(present, "@Shadow " + mixin.getClassName() + "." + field.getName() + ": no field " + name + " " + field.getDesc() + " in " + (target == null ? "a missing class" : target.getClassName())))
        {
            return;
        }
        for (CodeWriter code : Code.bodies(mixin))
        {
            List<Instruction> instructions = code.getInstructionList();
            for (int i = instructions.size() - 1; i >= 0; i--)
            {
                Instruction instruction = instructions.get(i);
                if (Code.uses(instruction, mixin.getClassName(), field.getName()))
                {
                    Code.replace(code, instruction, access(CodeBuilder.detached(), instruction, mixin.getClassName(), name, field.getDesc()));
                }
            }
            code.write();
        }
    }

    private static void redirect(CodeWriter code, String mixinName, FieldEntry field, JField real)
    {
        TypeDescriptor declared = field.getTypeDescriptor();
        TypeDescriptor actual = TypeDescriptor.parse(real.getDescriptor());
        List<Instruction> instructions = code.getInstructionList();
        for (int i = instructions.size() - 1; i >= 0; i--)
        {
            Instruction instruction = instructions.get(i);
            if (!Code.uses(instruction, mixinName, field.getName()))
            {
                continue;
            }
            CodeBuilder replacement = CodeBuilder.detached();
            if (instruction instanceof GetFieldInstruction)
            {
                access(replacement, instruction, real.getOwnerObfuscatedName(), real.getObfuscatedName(), real.getDescriptor());
                if (declared.isReference())
                {
                    replacement.checkcast(declared);
                }
                else
                {
                    multiply(replacement, real.getGetter(), real.getDescriptor());
                }
            }
            else
            {
                if (declared.isReference())
                {
                    replacement.checkcast(actual);
                }
                else
                {
                    multiply(replacement, real.getSetter(), real.getDescriptor());
                }
                access(replacement, instruction, real.getOwnerObfuscatedName(), real.getObfuscatedName(), real.getDescriptor());
            }
            Code.replace(code, instruction, replacement);
        }
    }

    private static CodeBuilder access(CodeBuilder code, Instruction original, String owner, String name, String descriptor)
    {
        boolean isStatic = ((FieldInsn) original).isStatic();
        if (original instanceof GetFieldInstruction)
        {
            return isStatic ? code.getstatic(owner, name, descriptor) : code.getfield(owner, name, descriptor);
        }
        return isStatic ? code.putstatic(owner, name, descriptor) : code.putfield(owner, name, descriptor);
    }

    /**
     * Multiplies the value on the stack by a field's multiplier.
     *
     * @param code a snippet
     * @param multiplier the multiplier, or null for none
     * @param descriptor the field's descriptor
     * @return the snippet
     */
    public static CodeBuilder multiply(CodeBuilder code, Number multiplier, String descriptor)
    {
        if (multiplier == null)
        {
            return code;
        }
        if (descriptor.equals("I"))
        {
            return code.ldc(multiplier.intValue()).imul();
        }
        return descriptor.equals("J") ? code.ldc(multiplier.longValue()).lmul() : code;
    }

    private static void garbage(CodeBuilder body, Number garbage, TypeDescriptor type)
    {
        if (garbage instanceof Long)
        {
            body.ldc(garbage.longValue());
        }
        else if (garbage instanceof Float)
        {
            body.ldc(garbage.floatValue());
        }
        else if (garbage instanceof Double)
        {
            body.ldc(garbage.doubleValue());
        }
        else
        {
            body.ldc(garbage.intValue());
        }
        if (garbage instanceof Integer && type.getSort() == TypeDescriptor.BYTE)
        {
            body.i2b();
        }
        else if (garbage instanceof Integer && type.getSort() == TypeDescriptor.SHORT)
        {
            body.i2s();
        }
        else if (garbage instanceof Integer && type.getSort() == TypeDescriptor.CHAR)
        {
            body.i2c();
        }
    }

    private static CodeBuilder result(CodeBuilder body, TypeDescriptor returned, TypeDescriptor wanted)
    {
        if (wanted.isReference() && !returned.equals(wanted))
        {
            body.checkcast(wanted);
        }
        return body.return_(wanted);
    }

    private static void bridge(ClassFile site, MethodEntry method, String targetName)
    {
        TypeDescriptor[] parameters = method.getTypeDescriptor().getArgumentTypes();
        MethodEntry real = null;
        for (MethodEntry candidate : site.getMethods())
        {
            if (candidate.getName().equals(targetName) && Arrays.equals(parameters, candidate.getTypeDescriptor().getArgumentTypes()))
            {
                real = candidate;
                break;
            }
        }
        if (real == null)
        {
            throw new IllegalArgumentException("Target method " + targetName + " not found");
        }
        CodeBuilder body = Code.forward(CodeBuilder.detached().aload(0), List.of(parameters), List.of(parameters), 1);
        Code.invoke(body, site, real);
        Code.define(site, AccessFlags.ACC_PUBLIC, method.getName(), method.getDesc(), result(body, real.getTypeDescriptor().getReturnType(), method.getTypeDescriptor().getReturnType()));
    }
}
