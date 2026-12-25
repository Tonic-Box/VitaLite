package com.tonic.injector.pipeline;

import com.tonic.yabr.analysis.MethodGrafter;
import com.tonic.injector.annotations.MethodOverride;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.TransformerUtil;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;

/**
 * Replaces the body of a method with the body of a mixin method.
 */
public final class MethodOverrideTransformer
{
    private MethodOverrideTransformer()
    {
    }

    /**
     * Gives the method a mixin method names that mixin method's body.
     *
     * @param mixin the mixin class
     * @param method the method whose body to use
     */
    public static void patch(ClassFile mixin, MethodEntry method)
    {
        MethodEntry replaced = TransformerUtil.requireTargetMethod("@MethodOverride " + mixin.getClassName() + "." + method.getName(), mixin, Annotations.get(method, MethodOverride.class).value(), null);
        if (replaced == null)
        {
            return;
        }
        ClassFile owner = replaced.getClassFile();
        MethodGrafter.replaceMethodBody(mixin, method, owner, replaced);
        owner.redirectClassReferences(mixin.getClassName(), owner.getClassName());
    }
}
