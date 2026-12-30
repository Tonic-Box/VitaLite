package com.tonic.injector.util;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.AThrowInstruction;
import com.tonic.yabr.analysis.instruction.FieldInsn;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.analysis.instruction.InvokeSpecialInstruction;
import com.tonic.yabr.analysis.instruction.LdcInsn;
import com.tonic.yabr.analysis.instruction.LocalVarInstruction;
import com.tonic.yabr.analysis.instruction.MethodReturnInstruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;
import com.tonic.yabr.type.TypeDescriptor;
import com.tonic.yabr.util.Opcode;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Shorthands for reading and writing method code.
 */
public final class Code
{
    private Code()
    {
    }

    /**
     * @param code a method's code
     * @return the class the method belongs to
     */
    public static ClassFile owner(CodeWriter code)
    {
        return code.getMethodEntry().getClassFile();
    }

    /**
     * @param classFile a class
     * @return the code of each of its methods that has code, in declaration order
     */
    public static List<CodeWriter> bodies(ClassFile classFile)
    {
        List<CodeWriter> bodies = new ArrayList<>();
        for (MethodEntry method : classFile.getMethods())
        {
            if (method.getCodeAttribute() != null)
            {
                bodies.add(new CodeWriter(method));
            }
        }
        return bodies;
    }

    /**
     * @param code a method's code
     * @return its first instruction
     */
    public static Instruction first(CodeWriter code)
    {
        return code.getInstructions().iterator().next();
    }

    /**
     * @param code a method's code
     * @return its first instruction, or the one after the superclass constructor call in a constructor
     */
    public static Instruction head(CodeWriter code)
    {
        List<Instruction> instructions = code.getInstructionList();
        if (code.getMethodEntry().getName().equals("<init>"))
        {
            for (int i = 0; i < instructions.size() - 1; i++)
            {
                if (instructions.get(i) instanceof InvokeSpecialInstruction && ((InvokeInsn) instructions.get(i)).getMethodName().equals("<init>"))
                {
                    return instructions.get(i + 1);
                }
            }
        }
        return instructions.get(0);
    }

    /**
     * @param code a method's code
     * @return its return instructions, in order
     */
    public static List<Instruction> returns(CodeWriter code)
    {
        List<Instruction> found = new ArrayList<>();
        for (Instruction instruction : code.getInstructions())
        {
            if (instruction instanceof MethodReturnInstruction)
            {
                found.add(instruction);
            }
        }
        return found;
    }

    /**
     * @param instruction an instruction, or null
     * @param opcode an opcode
     * @return whether the instruction has that opcode
     */
    public static boolean is(Instruction instruction, Opcode opcode)
    {
        return instruction != null && instruction.getOpcode() == opcode.getCode();
    }

    /**
     * @param instruction an instruction
     * @return whether it leaves the method by returning or throwing
     */
    public static boolean exits(Instruction instruction)
    {
        return instruction instanceof MethodReturnInstruction || instruction instanceof AThrowInstruction;
    }

    /**
     * @param instruction an instruction, or null
     * @param owner the internal name of a class
     * @param name a method name
     * @return whether the instruction calls a method of that name on that class
     */
    public static boolean calls(Instruction instruction, String owner, String name)
    {
        return instruction instanceof InvokeInsn && ((InvokeInsn) instruction).getOwnerClass().equals(owner) && ((InvokeInsn) instruction).getMethodName().equals(name);
    }

    /**
     * @param instruction an instruction, or null
     * @param owner the internal name of a class
     * @param name a field name
     * @return whether the instruction reads or writes a field of that name on that class
     */
    public static boolean uses(Instruction instruction, String owner, String name)
    {
        return instruction instanceof FieldInsn && ((FieldInsn) instruction).getOwnerClass().equals(owner) && ((FieldInsn) instruction).getFieldName().equals(name);
    }

    /**
     * @param code a method's code
     * @param test which calls to keep
     * @return the calls the test accepts, in order
     */
    public static List<Instruction> callsTo(CodeWriter code, Predicate<InvokeInsn> test)
    {
        List<Instruction> calls = new ArrayList<>();
        for (Instruction instruction : code.getInstructions())
        {
            if (instruction instanceof InvokeInsn && test.test((InvokeInsn) instruction))
            {
                calls.add(instruction);
            }
        }
        return calls;
    }

    /**
     * @param instruction an instruction, or null
     * @param kind the first letter of a load, such as 'a' or 'i', or 0 for any
     * @return whether it loads a local of that kind
     */
    public static boolean isLoad(Instruction instruction, char kind)
    {
        return isLocal(instruction, kind, "load");
    }

    /**
     * @param instruction an instruction, or null
     * @param kind the first letter of a store, such as 'a' or 'i', or 0 for any
     * @return whether it stores a local of that kind
     */
    public static boolean isStore(Instruction instruction, char kind)
    {
        return isLocal(instruction, kind, "store");
    }

    private static boolean isLocal(Instruction instruction, char kind, String access)
    {
        if (!(instruction instanceof LocalVarInstruction))
        {
            return false;
        }
        String mnemonic = Opcode.fromCode(instruction.getOpcode()).getMnemonic();
        return mnemonic.startsWith(access, 1) && (kind == 0 || mnemonic.charAt(0) == kind);
    }

    /**
     * @param instruction an instruction that reads or writes a local
     * @return the slot of that local
     */
    public static int local(Instruction instruction)
    {
        return ((LocalVarInstruction) instruction).getVarIndex();
    }

    /**
     * @param instruction an instruction, or null
     * @return the String, number or class type an ldc loads, or null when it is no ldc or loads none of those
     */
    public static Object constant(Instruction instruction)
    {
        return instruction instanceof LdcInsn ? ((LdcInsn) instruction).getConstant() : null;
    }

    /**
     * @param instruction an instruction, or null
     * @return the internal name of the class an ldc loads, or null when it loads no class
     */
    public static String classConstant(Instruction instruction)
    {
        Object constant = constant(instruction);
        return constant instanceof TypeDescriptor ? ((TypeDescriptor) constant).getInternalName() : null;
    }

    

    

    /**
     * Replaces an instruction with a snippet; jumps to the instruction enter the snippet.
     *
     * @param code a method's code
     * @param instruction the instruction to replace
     * @param snippet what to put in its place
     */
    public static void replace(CodeWriter code, Instruction instruction, CodeBuilder snippet)
    {
        code.replaceInstruction(instruction, snippet.assemble(owner(code)));
    }

    /**
     * Inserts a snippet before an instruction, on every path that reaches the instruction.
     *
     * @param code a method's code
     * @param instruction the instruction to insert before
     * @param snippet what to insert
     */
    public static void before(CodeWriter code, Instruction instruction, CodeBuilder snippet)
    {
        code.insertEntryBefore(instruction, snippet.assemble(owner(code)));
    }

    /**
     * Inserts a snippet after an instruction.
     *
     * @param code a method's code
     * @param instruction the instruction to insert after
     * @param snippet what to insert
     */
    public static void after(CodeWriter code, Instruction instruction, CodeBuilder snippet)
    {
        code.insertAfter(instruction, snippet.assemble(owner(code)));
    }

    /**
     * Puts a snippet at the start of a method; jumps back to the start do not run it again.
     *
     * @param method the method
     * @param snippet what to insert
     */
    public static void prepend(MethodEntry method, CodeBuilder snippet)
    {
        CodeWriter code = new CodeWriter(method);
        atStart(code, snippet);
        code.write();
    }

    /**
     * Inserts a snippet at the start of a method; jumps back to the start do not run it again.
     *
     * @param code a method's code
     * @param snippet what to insert
     */
    public static void atStart(CodeWriter code, CodeBuilder snippet)
    {
        code.insertBefore(first(code), snippet.assemble(owner(code)));
    }

    /**
     * Adds a method with a body to a class.
     *
     * @param owner the class
     * @param access the method's access flags
     * @param name the method's name
     * @param descriptor the method's descriptor
     * @param body the method's code
     * @return the new method
     */
    public static MethodEntry define(ClassFile owner, int access, String name, String descriptor, CodeBuilder body)
    {
        MethodEntry method = owner.createNewMethodWithDescriptor(access, name, descriptor);
        setBody(method, body);
        return method;
    }

    /**
     * Gives a method a new body.
     *
     * @param method the method
     * @param body the code
     */
    public static void setBody(MethodEntry method, CodeBuilder body)
    {
        CodeWriter code = new CodeWriter(method);
        code.replaceBody(body.assemble(method.getClassFile()));
        code.write();
    }

    /**
     * Loads consecutive locals and casts each to the type it is passed as, where that is a different reference type.
     *
     * @param builder a snippet
     * @param passed the types of the locals, in slot order
     * @param expected the types they are passed as; locals beyond its end are loaded uncast
     * @param slot the slot of the first local
     * @return the snippet
     */
    public static CodeBuilder forward(CodeBuilder builder, List<TypeDescriptor> passed, List<TypeDescriptor> expected, int slot)
    {
        for (int i = 0; i < passed.size(); i++)
        {
            builder.load(passed.get(i), slot);
            if (i < expected.size() && expected.get(i).isReference() && !expected.get(i).equals(passed.get(i)))
            {
                builder.checkcast(expected.get(i));
            }
            slot += passed.get(i).getSize();
        }
        return builder;
    }

    /**
     * Calls a method the way its kind and its class need: static, through an interface, or virtual.
     *
     * @param builder a snippet
     * @param owner the class the call names
     * @param method the method to call
     * @return the snippet
     */
    public static CodeBuilder invoke(CodeBuilder builder, ClassFile owner, MethodEntry method)
    {
        if (AccessFlags.isStatic(method.getAccess()))
        {
            return builder.invokestatic(owner.getClassName(), method.getName(), method.getDesc());
        }
        if (AccessFlags.isInterface(owner.getAccess()))
        {
            return builder.invokeinterface(owner.getClassName(), method.getName(), method.getDesc());
        }
        return builder.invokevirtual(owner.getClassName(), method.getName(), method.getDesc());
    }

    /**
     * @param call a call instruction
     * @return the call's descriptor with its receiver, if it has one, as the first parameter
     */
    public static String receiverFirst(InvokeInsn call)
    {
        return call.isStatic() ? call.getMethodDescriptor() : "(L" + call.getOwnerClass() + ";" + call.getMethodDescriptor().substring(1);
    }

    /**
     * @param method a method
     * @return the slot of its first parameter
     */
    public static int firstParameterSlot(MethodEntry method)
    {
        return AccessFlags.isStatic(method.getAccess()) ? 0 : 1;
    }

}
