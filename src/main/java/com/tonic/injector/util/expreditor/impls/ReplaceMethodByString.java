package com.tonic.injector.util.expreditor.impls;

import com.tonic.injector.util.InjectionFailures;
import com.tonic.injector.util.expreditor.ExprEditor;
import com.tonic.injector.util.expreditor.LiteralValue;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Makes every method holding a given string return false at once while music is turned off for the run.
 */
public class ReplaceMethodByString extends ExprEditor
{
    private final String target;
    private final Set<MethodNode> patched = Collections.newSetFromMap(new IdentityHashMap<>());

    public ReplaceMethodByString(String target)
    {
        this.target = target;
    }

    @Override
    public void edit(LiteralValue literal) {
        if (!literal.isString() || !literal.getStringValue().equals(target)) {
            return;
        }
        MethodNode method = literal.getMethod();
        if (!patched.add(method)) {
            return;
        }
        if (!InjectionFailures.require(method.desc.endsWith(")Z") || method.desc.endsWith(")I"), "ReplaceMethodByString: " + literal.getClassNode().name + "." + method.name + method.desc + " does not return a boolean or int")) {
            return;
        }

        LabelNode proceed = new LabelNode();
        InsnList insns = new InsnList();
        insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/tonic/Static", "isNoMusic", "()Z", false));
        insns.add(new JumpInsnNode(Opcodes.IFEQ, proceed));
        insns.add(new InsnNode(Opcodes.ICONST_0));
        insns.add(new InsnNode(Opcodes.IRETURN));
        insns.add(proceed);
        method.instructions.insert(insns);
    }
}
