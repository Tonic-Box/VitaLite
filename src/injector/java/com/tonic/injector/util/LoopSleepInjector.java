package com.tonic.injector.util;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.GetFieldInstruction;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.yabr.util.Opcode;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Makes a "while (this.flag)" loop idle while a condition holds.
 */
public final class LoopSleepInjector
{
    private static final String LOOP = "loop";
    private static final String RUN = "run";
    private static final String SLEEP = "sleep";
    private static final String SLEPT = "slept";
    private static final String INTERRUPTED = "interrupted";

    private LoopSleepInjector()
    {
    }

    /**
     * Sleeps 50 ms and restarts the loop for as long as a static check returns true.
     *
     * @param code the code of the method holding the loop
     * @param owner the internal name of the class holding the check
     * @param name the name of the check
     * @param descriptor the descriptor of the check, which takes nothing and returns a boolean
     * @throws IllegalStateException if the method has no such loop
     */
    public static void injectConditionalSleepSafe(CodeWriter code, String owner, String name, String descriptor)
    {
        List<Instruction> instructions = code.getInstructionList();
        Set<Instruction> jumpedTo = Collections.newSetFromMap(new IdentityHashMap<>());
        code.getBranchTargets().values().forEach(jumpedTo::addAll);
        for (int i = 0; i + 2 < instructions.size(); i++)
        {
            Instruction start = instructions.get(i);
            Instruction flag = instructions.get(i + 1);
            boolean readsFlag = Code.isLoad(start, 'a') && Code.local(start) == 0 && flag instanceof GetFieldInstruction && !((GetFieldInstruction) flag).isStatic() && ((GetFieldInstruction) flag).getFieldDescriptor().equals("Z");
            if (!jumpedTo.contains(start) || !readsFlag || !Code.is(instructions.get(i + 2), Opcode.IFEQ))
            {
                continue;
            }
            CodeBuilder idle = CodeBuilder.detached().externalLabel(LOOP)
                    .invokestatic(owner, name, descriptor).ifeq(RUN)
                    .label(SLEEP).lconst(50L).invokestatic("java/lang/Thread", "sleep", "(J)V").label(SLEPT).goto_(LOOP)
                    .label(INTERRUPTED).pop().goto_(LOOP)
                    .label(RUN)
                    .trycatch(SLEEP, SLEPT, INTERRUPTED, "java/lang/InterruptedException");
            code.insertAfter(instructions.get(i + 2), idle.assemble(Code.owner(code)).bindLabel(LOOP, start));
            return;
        }
        throw new IllegalStateException("Could not find loop pattern in method");
    }
}
