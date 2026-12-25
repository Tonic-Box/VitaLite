package com.tonic.mixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.analysis.instruction.InvokeSpecialInstruction;
import com.tonic.yabr.analysis.instruction.NewObjectInstruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.yabr.util.Opcode;

import java.util.List;
import java.util.Map;

@Mixin("MidiPcmStream")
public class TMidiPcmStreamMixin {
    private static final String PRIORITY_QUEUE = "java/util/PriorityQueue";
    private static final String PLAIN = "plain";
    private static final String MADE = "made";

    @Insert(method = "<init>", raw = true)
    public static void constructorHook(CodeWriter code) {
        List<Instruction> instructions = code.getInstructionList();
        for (int i = 0; i < instructions.size() - 1; i++) {
            Instruction made = instructions.get(i);
            if (!(made instanceof NewObjectInstruction) || !((NewObjectInstruction) made).resolveClass().equals(PRIORITY_QUEUE)) continue;

            Instruction constructor = findPriorityQueueConstructor(instructions, i);
            Instruction dup = instructions.get(i + 1);
            if (constructor == null || !Code.is(dup, Opcode.DUP)) continue;

            Code.after(code, constructor, CodeBuilder.detached().goto_(MADE).label(PLAIN).invokespecial(PRIORITY_QUEUE, "<init>", "()V").label(MADE));
            Instruction plain = code.next(code.next(constructor));
            code.insertAfter(dup, CodeBuilder.detached().externalLabel(PLAIN).invokestatic("com/tonic/Static", "isNoMusic", "()Z").ifne(PLAIN).assemble(Code.owner(code)), Map.of(PLAIN, plain));
            return;
        }
        InjectionFailures.record("TMidiPcmStreamMixin: no PriorityQueue is made in the constructor");
    }

    private static Instruction findPriorityQueueConstructor(List<Instruction> instructions, int from) {
        for (int i = from; i < instructions.size(); i++) {
            Instruction current = instructions.get(i);
            if (current instanceof InvokeSpecialInstruction && ((InvokeInsn) current).getOwnerClass().equals(PRIORITY_QUEUE)) {
                return current;
            }
        }
        return null;
    }
}
