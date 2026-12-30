package com.tonic.injector.pipeline;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Disable;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.MethodUtil;
import com.tonic.injector.util.TransformerUtil;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.TypeDescriptor;

/**
 * Lets a hook decide whether a method runs.
 */
public final class DisableTransformer
{
    private static final String RUN = "run";

    private DisableTransformer()
    {
    }

    /**
     * Copies a hook next to the method it names and returns from that method at once while the hook returns false.
     *
     * @param mixin the mixin class
     * @param method the hook, which returns whether the method runs
     * @throws IllegalArgumentException if the hook does not return a boolean
     */
    public static void patch(ClassFile mixin, MethodEntry method)
    {
        if (!method.getDesc().endsWith(")Z"))
        {
            throw new IllegalArgumentException("Method " + method.getName() + " in mixin " + mixin.getClassName() + " must be a boolean method.");
        }
        String name = Annotations.get(method, Disable.class).value();
        MethodEntry hooked = TransformerUtil.requireTargetMethod("@Disable " + mixin.getClassName() + "." + method.getName(), mixin, name, null);
        if (hooked == null)
        {
            return;
        }
        ClassFile owner = hooked.getClassFile();
        InjectTransformer.patch(owner, mixin, method);
        CodeBuilder guard = MethodUtil.invokeHook(CodeBuilder.detached(), owner, hooked, method, false).ifne(RUN);
        TypeDescriptor returned = hooked.getTypeDescriptor().getReturnType();
        guard.pushDefault(returned).return_(returned).label(RUN);
        CodeWriter code = new CodeWriter(hooked);
        code.insertBefore(Code.head(code), guard.assemble(owner));
        code.write();
    }
}
