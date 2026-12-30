package com.tonic.injector.pipeline;

import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Construct;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.TransformerUtil;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;
import com.tonic.yabr.type.TypeDescriptor;

import java.util.Arrays;
import java.util.List;

/**
 * Turns a mixin's placeholder factory method into one that constructs a client class.
 */
public final class ConstructTransformer
{
    private ConstructTransformer()
    {
    }

    /**
     * Gives the mixin's target a factory method calling the matching constructor of the named class.
     *
     * @param mixin the mixin class
     * @param method the placeholder factory method
     * @throws IllegalStateException if a class or a matching constructor is missing
     */
    public static void patch(ClassFile mixin, MethodEntry method)
    {
        String name = Annotations.get(method, Construct.class).value();
        ClassFile constructed = TransformerUtil.getBaseClass(name);
        ClassFile site = TransformerUtil.getBaseClass(mixin);
        if (constructed == null || site == null)
        {
            throw new IllegalStateException("Construct target or injection target class not found for " + name);
        }
        TypeDescriptor[] parameters = method.getTypeDescriptor().getArgumentTypes();
        MethodEntry constructor = constructor(constructed, parameters);
        TypeDescriptor[] expected = constructor.getTypeDescriptor().getArgumentTypes();
        CodeBuilder body = Code.forward(CodeBuilder.detached().new_(constructed.getClassName()).dup(), List.of(parameters), List.of(expected), Code.firstParameterSlot(method));
        body.invokespecial(constructed.getClassName(), "<init>", constructor.getDesc()).areturn();
        Code.define(site, method.getAccess() & ~AccessFlags.ACC_ABSTRACT, method.getName(), method.getDesc(), body);
    }

    private static MethodEntry constructor(ClassFile type, TypeDescriptor[] parameters)
    {
        for (MethodEntry candidate : type.getMethods())
        {
            if (candidate.getName().equals("<init>") && accepts(candidate.getTypeDescriptor().getArgumentTypes(), parameters))
            {
                return candidate;
            }
        }
        throw new IllegalStateException("No matching constructor found in " + type.getClassName() + " for parameters " + Arrays.toString(parameters));
    }

    private static boolean accepts(TypeDescriptor[] expected, TypeDescriptor[] provided)
    {
        if (expected.length != provided.length)
        {
            return false;
        }
        for (int i = 0; i < expected.length; i++)
        {
            if (!assignable(provided[i], expected[i]))
            {
                return false;
            }
        }
        return true;
    }

    private static boolean assignable(TypeDescriptor from, TypeDescriptor to)
    {
        if (from.equals(to))
        {
            return true;
        }
        if (from.getSort() == TypeDescriptor.OBJECT && to.getSort() == TypeDescriptor.OBJECT)
        {
            return true;
        }
        return from.getSort() == TypeDescriptor.ARRAY && to.getSort() == TypeDescriptor.ARRAY && assignable(from.getElementType(), to.getElementType());
    }
}
