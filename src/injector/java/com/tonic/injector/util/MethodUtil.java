package com.tonic.injector.util;

import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;
import com.tonic.yabr.type.TypeDescriptor;

import java.util.List;

/**
 * Writes the call from a patched method to a hook copied into its class.
 */
public final class MethodUtil
{
    private MethodUtil()
    {
    }

    /**
     * Calls a hook with the leading parameters of the method the call is written into.
     *
     * @param code the snippet to add the call to
     * @param owner the class holding both methods
     * @param target the method the call is written into
     * @param hook the hook to call
     * @param discardReturn whether to drop what the hook returns
     * @return the snippet
     * @throws IllegalArgumentException if the hook cannot be called from the target
     */
    public static CodeBuilder invokeHook(CodeBuilder code, ClassFile owner, MethodEntry target, MethodEntry hook, boolean discardReturn)
    {
        TypeDescriptor[] hookParameters = hook.getTypeDescriptor().getArgumentTypes();
        TypeDescriptor[] targetParameters = target.getTypeDescriptor().getArgumentTypes();
        boolean hookStatic = AccessFlags.isStatic(hook.getAccess());
        boolean targetStatic = AccessFlags.isStatic(target.getAccess());
        boolean receiverFirst = !hookStatic && targetStatic && targetParameters.length > 0 && owner.getClassName().equals(targetParameters[0].getInternalName());
        if (!hookStatic)
        {
            if (targetStatic && !receiverFirst)
            {
                throw new IllegalArgumentException("Cannot call non-static injected method from static target method");
            }
            code.aload(0);
        }
        int first = receiverFirst ? 1 : 0;
        if (hookParameters.length > targetParameters.length - first)
        {
            throw new IllegalArgumentException("Hook method expects more parameters than target method has");
        }
        Code.forward(code, List.of(targetParameters).subList(first, first + hookParameters.length), List.of(hookParameters), targetStatic && !receiverFirst ? 0 : 1);
        Code.invoke(code, owner, hook);
        return discardReturn ? code.pop(hook.getTypeDescriptor().getReturnType()) : code;
    }
}
