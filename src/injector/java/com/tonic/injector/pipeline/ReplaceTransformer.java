package com.tonic.injector.pipeline;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Replace;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.TransformerUtil;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.TypeDescriptor;

import java.util.List;

/**
 * Makes a method return what a static hook returns.
 */
public final class ReplaceTransformer
{
    private ReplaceTransformer()
    {
    }

    /**
     * Copies a hook into the mixin's target and has the method it names pass its parameters to the hook and return the result.
     *
     * @param mixin the mixin class
     * @param method the hook
     */
    public static void patch(ClassFile mixin, MethodEntry method)
    {
        ClassFile owner = TransformerUtil.getBaseClass(mixin);
        InjectTransformer.patch(owner, mixin, method);
        MethodEntry replaced = TransformerUtil.requireTargetMethod("@Replace " + mixin.getClassName() + "." + method.getName(), mixin, Annotations.get(method, Replace.class).value(), null);
        if (replaced == null)
        {
            return;
        }
        TypeDescriptor hook = method.getTypeDescriptor();
        TypeDescriptor[] parameters = replaced.getTypeDescriptor().getArgumentTypes();
        List<TypeDescriptor> passed = List.of(parameters).subList(0, hook.getArgumentTypes().length);
        CodeBuilder body = Code.forward(CodeBuilder.detached(), passed, passed, Code.firstParameterSlot(replaced));
        body.invokestatic(owner.getClassName(), method.getName(), method.getDesc());
        new CodeWriter(replaced).replaceBody(body.return_(hook.getReturnType()).assemble(owner));
    }
}
