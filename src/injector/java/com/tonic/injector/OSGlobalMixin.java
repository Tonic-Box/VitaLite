package com.tonic.injector;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.GetFieldInstruction;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.analysis.instruction.InvokeStaticInstruction;
import com.tonic.bootstrap.JdkVersionUtil;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.TypeDescriptor;
import com.tonic.util.MappingProvider;
import com.tonic.yabr.util.Opcode;
import com.tonic.util.dto.JField;

import java.util.List;
import java.util.Set;

/**
 * Patches applied to every client class: what the client reports about its host, and switches for sound and headless runs.
 */
public final class OSGlobalMixin
{
    private static final String STATIC = "com/tonic/Static";
    private static final String PATH = "java/nio/file/Path";
    private static final String RUNTIME = "java/lang/Runtime";
    private static final String MIDI_GUARD = "Attempted to load patches of already loading midiplayer!";
    private static final Set<String> SOUND_ARCHIVES = Set.of("Sound FX", "Music Tracks", "Music Samples", "Music Patches");
    private static final long MAX_MEMORY = 805_306_368L;
    private static final int CRC_SEED = -1094877034;
    private static final int CALLS_SEARCHED = 10;
    private static final String PROCEED = "proceed";
    private static final String AFTER = "after";
    private static final JField RANDOM_DAT = MappingProvider.getField(MappingProvider.getClass("Client"), "randomDat");
    private static final JField MOUSE_FLAG = MappingProvider.getField(MappingProvider.getClass("Client"), "mouseFlag");

    private OSGlobalMixin()
    {
    }

    /**
     * Applies every global patch to a client class.
     *
     * @param classFile the class
     */
    public static void patch(ClassFile classFile)
    {
        StreamerMenuPatch.patch(classFile);
        for (CodeWriter code : Code.bodies(classFile))
        {
            executableName(code);
            maxMemory(code);
            systemProperties(code);
            crcSeed(code);
            midiPatches(code);
            soundArchives(code);
            randomDat(code);
            mouseFlag(code);
            isHidden(code);
            code.write();
        }
        StreamerNamePatch.patch(classFile);
    }

    private static void executableName(CodeWriter code)
    {
        List<Instruction> instructions = code.getInstructionList();
        for (int i = 0; i < instructions.size(); i++)
        {
            if (Code.calls(instructions.get(i), PATH, "toString") && isPathsGetChain(instructions, i))
            {
                Code.after(code, instructions.get(i), CodeBuilder.detached().pop().ldc("RuneLite.exe"));
                return;
            }
        }
    }

    private static boolean isPathsGetChain(List<Instruction> instructions, int toString)
    {
        int calls = 1;
        boolean fileName = false;
        for (int i = toString - 1; i >= 0 && calls < CALLS_SEARCHED; i--)
        {
            if (!(instructions.get(i) instanceof InvokeInsn))
            {
                continue;
            }
            calls++;
            if (calls == 2)
            {
                fileName = Code.calls(instructions.get(i), PATH, "getFileName");
            }
            else if (Code.calls(instructions.get(i), "java/nio/file/Paths", "get") && ((InvokeInsn) instructions.get(i)).getMethodDescriptor().startsWith("(Ljava/lang/String;"))
            {
                return fileName;
            }
        }
        return false;
    }

    private static void maxMemory(CodeWriter code)
    {
        List<Instruction> instructions = code.getInstructionList();
        for (int i = instructions.size() - 1; i > 0; i--)
        {
            if (Code.calls(instructions.get(i), RUNTIME, "maxMemory") && Code.calls(instructions.get(i - 1), RUNTIME, "getRuntime"))
            {
                Code.replace(code, instructions.get(i - 1), CodeBuilder.detached().lconst(MAX_MEMORY));
                code.removeInstruction(instructions.get(i));
            }
        }
    }

    private static void systemProperties(CodeWriter code)
    {
        List<Instruction> instructions = code.getInstructionList();
        for (int i = instructions.size() - 1; i > 0; i--)
        {
            InvokeInsn call = Code.calls(instructions.get(i), "java/lang/System", "getProperty") ? (InvokeInsn) instructions.get(i) : null;
            if (call == null || !call.getMethodDescriptor().equals("(Ljava/lang/String;)Ljava/lang/String;"))
            {
                continue;
            }
            Object key = Code.constant(instructions.get(i - 1));
            String value = "java.vendor".equals(key) ? "Eclipse Adoptium" : "java.version".equals(key) ? JdkVersionUtil.calculateJreVersion() : null;
            if (value != null)
            {
                Code.replace(code, instructions.get(i - 1), CodeBuilder.detached().ldc(value));
                code.removeInstruction(instructions.get(i));
            }
        }
    }

    private static void crcSeed(CodeWriter code)
    {
        for (Instruction instruction : code.getInstructionList())
        {
            if (Integer.valueOf(CRC_SEED).equals(Code.constant(instruction)))
            {
                Code.replace(code, instruction, CodeBuilder.detached().iconst(0));
            }
        }
    }

    private static void midiPatches(CodeWriter code)
    {
        MethodEntry method = code.getMethodEntry();
        if (!loads(code, MIDI_GUARD))
        {
            return;
        }
        if (InjectionFailures.require(method.getDesc().endsWith(")Z") || method.getDesc().endsWith(")I"), "midi patch guard: " + Code.owner(code).getClassName() + "." + method.getName() + method.getDesc() + " does not return a boolean or int"))
        {
            Code.atStart(code, noMusic().ifeq(PROCEED).iconst(0).ireturn().label(PROCEED));
        }
    }

    private static void soundArchives(CodeWriter code)
    {
        if (!loads(code, "Sound FX"))
        {
            return;
        }
        List<Instruction> instructions = code.getInstructionList();
        for (int i = instructions.size() - 3; i >= 0; i--)
        {
            Object archive = Code.constant(instructions.get(i));
            if (!(archive instanceof String) || !SOUND_ARCHIVES.contains(archive))
            {
                continue;
            }
            Instruction load = instructions.get(i + 2);
            TypeDescriptor loaded = load instanceof InvokeStaticInstruction ? TypeDescriptor.parse(((InvokeInsn) load).getMethodDescriptor()) : null;
            boolean loads = loaded != null && loaded.getArgumentsSize() == 3 && loaded.getReturnType().getSort() == TypeDescriptor.VOID;
            if (InjectionFailures.require(loads, "sound archive switch: the load of \"" + archive + "\" in " + Code.owner(code).getClassName() + "." + code.getMethodEntry().getName() + " is not the expected call"))
            {
                CodeBuilder skip = noMusic().externalLabel(AFTER).ifeq(PROCEED).pop2().pop().goto_(AFTER).label(PROCEED);
                code.insertEntryBefore(load, skip.assemble(Code.owner(code)).bindLabel(AFTER, code.next(load)));
            }
        }
    }

    private static void randomDat(CodeWriter code)
    {
        List<Instruction> instructions = code.getInstructionList();
        for (int i = 0; i < instructions.size() - 1; i++)
        {
            Instruction next = instructions.get(i + 1);
            boolean nulled = i > 0 && Code.is(instructions.get(i - 1), Opcode.ACONST_NULL) && code.getBranchTargets().containsKey(next) && !Code.is(next, Opcode.GOTO);
            if (Code.uses(instructions.get(i), RANDOM_DAT.getOwnerObfuscatedName(), RANDOM_DAT.getObfuscatedName()) && (Code.is(next, Opcode.IFNULL) || nulled))
            {
                MethodEntry method = code.getMethodEntry();
                Code.before(code, instructions.get(i), CodeBuilder.detached().ldc(Code.owner(code).getClassName() + "." + method.getName() + method.getDesc()).invokestatic("client", "setRandomDat", "(Ljava/lang/String;)V"));
                return;
            }
        }
    }

    private static void mouseFlag(CodeWriter code)
    {
        for (Instruction instruction : code.getInstructionList())
        {
            if (instruction instanceof GetFieldInstruction && ((GetFieldInstruction) instruction).isStatic() && Code.uses(instruction, MOUSE_FLAG.getOwnerObfuscatedName(), MOUSE_FLAG.getObfuscatedName()))
            {
                Code.replace(code, instruction, CodeBuilder.detached().iconst(0));
            }
        }
    }

    private static void isHidden(CodeWriter code)
    {
        MethodEntry method = code.getMethodEntry();
        if (method.getName().equals("isHidden") && method.getDesc().equals("()Z"))
        {
            Code.atStart(code, CodeBuilder.detached().invokestatic(STATIC, "isHeadless", "()Z").ifeq(PROCEED).aload(0).invokevirtual(Code.owner(code).getClassName(), "isSelfHidden", "()Z").ireturn().label(PROCEED));
        }
    }

    private static CodeBuilder noMusic()
    {
        return CodeBuilder.detached().invokestatic(STATIC, "isNoMusic", "()Z");
    }

    private static boolean loads(CodeWriter code, String text)
    {
        for (Instruction instruction : code.getInstructions())
        {
            if (text.equals(Code.constant(instruction)))
            {
                return true;
            }
        }
        return false;
    }
}
