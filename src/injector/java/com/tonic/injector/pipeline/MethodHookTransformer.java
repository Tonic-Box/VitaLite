package com.tonic.injector.pipeline;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.MethodHook;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.MethodUtil;
import com.tonic.injector.util.TransformerUtil;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;

/**
 * Calls a hook at the start of a method.
 */
public final class MethodHookTransformer
{
    private MethodHookTransformer()
    {
    }

    /**
     * Copies a hook next to the method it names and calls it when that method starts.
     *
     * @param mixin the mixin class
     * @param method the hook
     */
    public static void patch(ClassFile mixin, MethodEntry method)
    {
        String name = Annotations.get(method, MethodHook.class).value();
        MethodEntry hooked = TransformerUtil.requireTargetMethod("@MethodHook " + mixin.getClassName() + "." + method.getName(), mixin, name, null);
        if (hooked == null)
        {
            return;
        }
        ClassFile owner = hooked.getClassFile();
        InjectTransformer.patch(owner, mixin, method);
        CodeWriter code = new CodeWriter(hooked);
        code.insertBefore(Code.head(code), MethodUtil.invokeHook(CodeBuilder.detached(), owner, hooked, method, true).assemble(owner));
        code.write();
    }
}
