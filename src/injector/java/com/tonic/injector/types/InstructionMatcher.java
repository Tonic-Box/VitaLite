package com.tonic.injector.types;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.CheckCastInstruction;
import com.tonic.yabr.analysis.instruction.FieldInsn;
import com.tonic.yabr.analysis.instruction.GetFieldInstruction;
import com.tonic.yabr.analysis.instruction.IIncInstruction;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.analysis.instruction.MethodReturnInstruction;
import com.tonic.yabr.analysis.instruction.NewObjectInstruction;
import com.tonic.yabr.analysis.instruction.PutFieldInstruction;
import com.tonic.yabr.analysis.instruction.WideIIncInstruction;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Constant;
import com.tonic.injector.annotations.Slice;
import com.tonic.injector.util.Code;
import com.tonic.yabr.parser.attribute.Attribute;
import com.tonic.yabr.parser.attribute.LineNumberTableAttribute;
import com.tonic.yabr.parser.attribute.table.LineNumberTableEntry;
import com.tonic.util.MappingProvider;
import com.tonic.yabr.util.Opcode;
import com.tonic.util.dto.JClass;
import com.tonic.util.dto.JField;
import com.tonic.util.dto.JMethod;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the instructions of a method that an injection point describes.
 */
public final class InstructionMatcher
{
    private static final String UNSET = "\u0000UNSET\u0000";

    private final List<Instruction> instructions;
    private final CodeWriter code;
    private final JClass mapping;
    private final boolean gamepack;

    private InstructionMatcher(CodeWriter code, JClass mapping, boolean gamepack)
    {
        this.code = code;
        this.instructions = code.getInstructionList();
        this.mapping = mapping;
        this.gamepack = gamepack;
    }

    /**
     * Finds the instructions an injection point matches.
     *
     * @param code the method to search
     * @param pattern the injection point
     * @param slice the part of the method to search
     * @param mapping the mapped class unqualified member names belong to, or null
     * @param gamepack whether the method is obfuscated client code
     * @return the positions of the matching instructions in the method, in order
     * @throws IllegalStateException if a bound of the slice matches nothing
     */
    public static List<Integer> findMatches(CodeWriter code, At pattern, Slice slice, JClass mapping, boolean gamepack)
    {
        InstructionMatcher matcher = new InstructionMatcher(code, mapping, gamepack);
        if (pattern.value() == AtTarget.HEAD)
        {
            return List.of(matcher.instructions.indexOf(Code.head(code)));
        }
        int from = matcher.bound(slice.from(), 0, "start");
        int to = matcher.bound(slice.to(), matcher.instructions.size() - 1, "end");
        return matcher.matches(pattern, from, to);
    }

    private int bound(At pattern, int unbounded, String side)
    {
        if (pattern.value() == AtTarget.NONE)
        {
            return unbounded;
        }
        List<Integer> found = pattern.value() == AtTarget.HEAD ? List.of(instructions.indexOf(Code.head(code))) : matches(pattern, 0, instructions.size() - 1);
        if (found.isEmpty())
        {
            throw new IllegalStateException("slice " + side + " " + pattern.value() + " " + pattern.target() + " matched nothing in " + code.getMethodEntry().getName() + code.getMethodEntry().getDesc());
        }
        return found.get(0);
    }

    private List<Integer> matches(At pattern, int from, int to)
    {
        List<Integer> found = new ArrayList<>();
        for (int i = from; i <= to; i++)
        {
            if (matches(instructions.get(i), pattern))
            {
                found.add(i);
            }
        }
        return found;
    }

    private boolean matches(Instruction instruction, At pattern)
    {
        int opcode = instruction.getOpcode();
        switch (pattern.value())
        {
            case INVOKE:
                return instruction instanceof InvokeInsn && matchesInvoke((InvokeInsn) instruction, pattern.target(), pattern.owner());
            case GETFIELD:
            case GETSTATIC:
                return instruction instanceof GetFieldInstruction && matchesField((FieldInsn) instruction, pattern, AtTarget.GETSTATIC);
            case PUTFIELD:
            case PUTSTATIC:
                return instruction instanceof PutFieldInstruction && matchesField((FieldInsn) instruction, pattern, AtTarget.PUTSTATIC);
            case NEW:
                return instruction instanceof NewObjectInstruction && matchesClass(((NewObjectInstruction) instruction).resolveClass(), pattern.owner().isEmpty() ? pattern.target() : pattern.owner());
            case CHECKCAST:
                return instruction instanceof CheckCastInstruction && matchesClass(((CheckCastInstruction) instruction).resolveClass(), pattern.owner());
            case LDC:
                return matchesConstant(instruction, pattern.constant());
            case OPCODE:
                return !pattern.opcode().isEmpty() && opcode == opcode(pattern.opcode());
            case LINE:
                return pattern.line() != -1 && startsLine(instruction, pattern.line());
            case RETURN:
                return instruction instanceof MethodReturnInstruction;
            case JUMP:
                return opcode >= Opcode.IFEQ.getCode() && opcode <= Opcode.JSR.getCode();
            case LOAD:
                return Code.isLoad(instruction, (char) 0) && matchesLocal(instruction, pattern.local());
            case STORE:
                return Code.isStore(instruction, (char) 0) && matchesLocal(instruction, pattern.local());
            case IINC:
                return (instruction instanceof IIncInstruction || instruction instanceof WideIIncInstruction) && matchesLocal(instruction, pattern.local());
            case ARRAY_LOAD:
                return opcode >= Opcode.IALOAD.getCode() && opcode <= Opcode.SALOAD.getCode();
            case ARRAY_STORE:
                return opcode >= Opcode.IASTORE.getCode() && opcode <= Opcode.SASTORE.getCode();
            default:
                return false;
        }
    }

    private boolean matchesInvoke(InvokeInsn call, String target, String owner)
    {
        if (target.isEmpty())
        {
            return true;
        }
        if (!owner.isEmpty() && !ownedBy(call.getOwnerClass(), owner))
        {
            return false;
        }
        if (target.contains(".") && owner.isEmpty())
        {
            String[] parts = target.split("\\.", 2);
            if (!ownedBy(call.getOwnerClass(), parts[0]))
            {
                return false;
            }
            target = parts[1];
        }
        int parenthesis = target.indexOf('(');
        String name = parenthesis == -1 ? target : target.substring(0, parenthesis);
        String descriptor = parenthesis == -1 ? null : target.substring(parenthesis);
        JClass context = !gamepack ? null : owner.isEmpty() ? mapping : MappingProvider.getClass(owner);
        return call.getMethodName().equals(methodName(context, name, descriptor)) && (descriptor == null || call.getMethodDescriptor().equals(descriptor));
    }

    private boolean ownedBy(String actual, String named)
    {
        String resolved = className(named);
        return actual.equals(resolved) || actual.endsWith("/" + resolved);
    }

    private boolean matchesField(FieldInsn access, At pattern, AtTarget staticTarget)
    {
        if (access.isStatic() != (pattern.value() == staticTarget))
        {
            return false;
        }
        if (pattern.target().isEmpty())
        {
            return true;
        }
        if (!pattern.owner().isEmpty() && !access.getOwnerClass().equals(className(pattern.owner())))
        {
            return false;
        }
        if (!gamepack)
        {
            return access.getFieldName().equals(pattern.target());
        }
        return access.getFieldName().equals(fieldName(pattern.owner().isEmpty() ? mapping : MappingProvider.getClass(pattern.owner()), pattern.target()));
    }

    private boolean matchesClass(String actual, String named)
    {
        return named.isEmpty() || actual.equals(className(named));
    }

    private static boolean matchesConstant(Instruction instruction, Constant constant)
    {
        Object value = Code.constant(instruction);
        String type = Code.classConstant(instruction);
        if (value == null && type == null)
        {
            return false;
        }
        if (constant.intValue() != Integer.MIN_VALUE && value instanceof Integer)
        {
            return value.equals(constant.intValue());
        }
        if (constant.longValue() != Long.MIN_VALUE && value instanceof Long)
        {
            return value.equals(constant.longValue());
        }
        if (constant.floatValue() != Float.NEGATIVE_INFINITY && value instanceof Float)
        {
            return value.equals(constant.floatValue());
        }
        if (constant.doubleValue() != Double.NEGATIVE_INFINITY && value instanceof Double)
        {
            return value.equals(constant.doubleValue());
        }
        if (!constant.stringValue().equals(UNSET) && value instanceof String)
        {
            return value.equals(constant.stringValue());
        }
        if (constant.classValue() != Void.class && type != null)
        {
            return type.replace('/', '.').equals(constant.classValue().getName());
        }
        return constant.intValue() == Integer.MIN_VALUE && constant.longValue() == Long.MIN_VALUE && constant.floatValue() == Float.NEGATIVE_INFINITY && constant.doubleValue() == Double.NEGATIVE_INFINITY && constant.stringValue().equals(UNSET) && constant.classValue() == Void.class;
    }

    private static int opcode(String name)
    {
        String wanted = name.toUpperCase();
        for (Opcode opcode : Opcode.values())
        {
            if (opcode.name().equals(wanted) || opcode.name().equals(wanted + "_"))
            {
                return opcode.getCode();
            }
        }
        return -1;
    }

    private boolean startsLine(Instruction instruction, int line)
    {
        for (Attribute attribute : code.getCodeAttribute().getAttributes())
        {
            if (!(attribute instanceof LineNumberTableAttribute))
            {
                continue;
            }
            for (LineNumberTableEntry entry : ((LineNumberTableAttribute) attribute).getLineNumberTable())
            {
                if (entry.getLineNumber() == line && entry.getStartPc() == instruction.getOffset())
                {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesLocal(Instruction instruction, int local)
    {
        return local == -1 || Code.local(instruction) == local;
    }

    private String className(String named)
    {
        JClass mapped = gamepack ? MappingProvider.getClass(named) : null;
        return mapped != null && mapped.getObfuscatedName() != null ? mapped.getObfuscatedName() : named.replace('.', '/');
    }

    private static String fieldName(JClass context, String name)
    {
        JField field = context == null ? null : MappingProvider.getField(context, name);
        if (field != null && field.getObfuscatedName() != null)
        {
            return field.getObfuscatedName();
        }
        for (JClass mapped : MappingProvider.getMappings())
        {
            for (JField candidate : mapped.getFields())
            {
                if (name.equals(candidate.getName()) && candidate.getObfuscatedName() != null)
                {
                    return candidate.getObfuscatedName();
                }
            }
        }
        return name;
    }

    private static String methodName(JClass context, String name, String descriptor)
    {
        JMethod method = context == null ? null : MappingProvider.getMethod(context, name);
        boolean mapped = method != null && method.getObfuscatedName() != null && (descriptor == null || method.getDescriptor().equals(descriptor));
        return mapped ? method.getObfuscatedName() : name;
    }
}
