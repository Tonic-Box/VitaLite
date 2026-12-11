package com.tonic.injector.util.expreditor.impls;

import com.tonic.injector.util.InjectionFailures;
import com.tonic.injector.util.expreditor.ExprEditor;
import com.tonic.injector.util.expreditor.LiteralValue;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

/**
 * Skips loading the sound and music archives while music is turned off for the run.
 */
public class ModifyResourceLoading extends ExprEditor
{
    private static final int LOAD_SIZES = 4 << 2;
    private final ExprEditor subEditor = new ExprEditor() {
        @Override
        public void edit(LiteralValue literal) {
            if (literal.isString()) {
                switch (literal.getStringValue()) {
                    case "Sound FX":
                    case "Music Tracks":
                    case "Music Samples":
                    case "Music Patches":
                        patchSoundLoad(literal);
                        break;
                }
            }
        }

        private void patchSoundLoad(LiteralValue literal)
        {
            MethodNode method = literal.getMethod();
            AbstractInsnNode call = literal.getLiteralInstruction().getNext().getNext();
            boolean loads = call.getOpcode() == Opcodes.INVOKESTATIC && Type.getArgumentsAndReturnSizes(((MethodInsnNode) call).desc) == LOAD_SIZES;
            if (!InjectionFailures.require(loads, "ModifyResourceLoading: the load of \"" + literal.getStringValue() + "\" in " + literal.getClassNode().name + "." + method.name + " is not the expected call"))
            {
                return;
            }

            LabelNode load = new LabelNode();
            LabelNode skipped = new LabelNode();
            InsnList before = new InsnList();
            before.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/tonic/Static", "isNoMusic", "()Z", false));
            before.add(new JumpInsnNode(Opcodes.IFEQ, load));
            before.add(new InsnNode(Opcodes.POP2));
            before.add(new InsnNode(Opcodes.POP));
            before.add(new JumpInsnNode(Opcodes.GOTO, skipped));
            before.add(load);
            method.instructions.insertBefore(call, before);
            method.instructions.insert(call, skipped);
        }
    };

    @Override
    public void edit(LiteralValue literal) {
        if (!literal.isString() || !literal.getStringValue().equals("Sound FX"))
            return;

        subEditor.instrument(literal.getClassNode(), literal.getMethod());
    }
}
