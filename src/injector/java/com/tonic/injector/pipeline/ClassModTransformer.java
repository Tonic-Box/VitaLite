package com.tonic.injector.pipeline;

import com.tonic.injector.util.TransformerUtil;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;

/**
 * Hands a mixin's target class to a hook that edits it directly.
 */
public final class ClassModTransformer
{
    private ClassModTransformer()
    {
    }

    /**
     * Runs a hook on the class its mixin targets.
     *
     * @param mixin the mixin class
     * @param method the hook, a static method taking the class
     * @throws ReflectiveOperationException if the hook cannot be found or called
     */
    public static void patch(ClassFile mixin, MethodEntry method) throws ReflectiveOperationException
    {
        TransformerUtil.invokeRaw(mixin, method, TransformerUtil.getBaseClass(mixin));
    }
}
