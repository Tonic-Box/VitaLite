package com.tonic.mixins;

import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.InjectionFailures;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

@Mixin("MidiPcmStream")
public class TMidiPcmStreamMixin {
    @Insert(method = "<init>", at = @At(value = AtTarget.RETURN), raw = true)
    public static void constructorHook(MethodNode method, AbstractInsnNode insertionPoint) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() != Opcodes.NEW) continue;

            TypeInsnNode typeInsn = (TypeInsnNode) insn;
            if (!typeInsn.desc.equals("java/util/PriorityQueue")) continue;

            AbstractInsnNode current = findPriorityQueueConstructor(insn);
            if (current == null) continue;

            AbstractInsnNode dupInsn = insn.getNext();
            if (dupInsn == null || dupInsn.getOpcode() != Opcodes.DUP) continue;

            LabelNode plain = new LabelNode();
            LabelNode made = new LabelNode();
            InsnList check = new InsnList();
            check.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/tonic/Static", "isNoMusic", "()Z", false));
            check.add(new JumpInsnNode(Opcodes.IFNE, plain));
            method.instructions.insert(dupInsn, check);

            InsnList otherwise = new InsnList();
            otherwise.add(new JumpInsnNode(Opcodes.GOTO, made));
            otherwise.add(plain);
            otherwise.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/util/PriorityQueue", "<init>", "()V", false));
            otherwise.add(made);
            method.instructions.insert(current, otherwise);
            return;
        }
        InjectionFailures.record("TMidiPcmStreamMixin: no PriorityQueue is made in the constructor");
    }

    private static AbstractInsnNode findPriorityQueueConstructor(AbstractInsnNode start) {
        AbstractInsnNode current = start;
        while (current != null) {
            if (current.getOpcode() == Opcodes.INVOKESPECIAL &&
                    current instanceof MethodInsnNode &&
                    ((MethodInsnNode) current).owner.equals("java/util/PriorityQueue")) {
                return current;
            }
            current = current.getNext();
        }
        return null;
    }
}
