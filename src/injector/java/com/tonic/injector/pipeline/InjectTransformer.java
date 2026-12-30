package com.tonic.injector.pipeline;

import com.tonic.yabr.analysis.MethodGrafter;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Delegate;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.ClientClasses;
import com.tonic.injector.util.Code;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;
import com.tonic.yabr.type.TypeDescriptor;

import java.util.ArrayList;
import java.util.List;

/**
 * Copies the members of a mixin class into the class it targets.
 */
public final class InjectTransformer
{
    private static final String[] INJECTION_TIME_TYPES = {"Lcom/tonic/yabr/analysis/", "Lcom/tonic/yabr/parser/", "Lcom/tonic/yabr/builder/", "Lcom/tonic/injector/"};

    private InjectTransformer()
    {
    }

    /**
     * Copies a mixin method into a class, with its references to the mixin class pointing at that class.
     *
     * @param toClass the class to copy into
     * @param fromClass the mixin class
     * @param method the method to copy
     * @return the method in the class, or null for a method that only runs at injection time
     * @throws IllegalArgumentException if the method delegates to something it cannot call
     */
    public static MethodEntry patch(ClassFile toClass, ClassFile fromClass, MethodEntry method)
    {
        if (method.getName().equals("<init>") && method.getDesc().equals("()V") || isInjectionTime(method))
        {
            return null;
        }
        MethodEntry existing = toClass.getMethod(method.getName(), method.getDesc());
        if (existing != null)
        {
            return existing;
        }
        Delegate delegate = Annotations.get(method, Delegate.class);
        if (delegate != null)
        {
            return writeDelegate(method, toClass, delegate.value());
        }
        if (method.getCodeAttribute() == null)
        {
            return toClass.createNewMethodWithDescriptor(method.getAccess(), method.getName(), method.getDesc());
        }
        MethodEntry copy = MethodGrafter.graftMethod(fromClass, method, toClass);
        toClass.redirectClassReferences(fromClass.getClassName(), toClass.getClassName());
        return copy;
    }

    /**
     * Adds a mixin field to a class that does not have it yet.
     *
     * @param toClass the class to add the field to
     * @param field the mixin field
     */
    public static void patch(ClassFile toClass, FieldEntry field)
    {
        for (FieldEntry existing : toClass.getFields())
        {
            if (existing.getName().equals(field.getName()) && existing.getDesc().equals(field.getDesc()))
            {
                return;
            }
        }
        toClass.createNewField(field.getAccess(), field.getName(), field.getDesc(), new ArrayList<>());
    }

    private static boolean isInjectionTime(MethodEntry method)
    {
        for (String type : INJECTION_TIME_TYPES)
        {
            if (method.getDesc().contains(type))
            {
                return true;
            }
        }
        return false;
    }

    private static MethodEntry writeDelegate(MethodEntry hook, ClassFile owner, String target)
    {
        int dot = target.lastIndexOf('.');
        if (dot <= 0 || dot == target.length() - 1)
        {
            throw new IllegalArgumentException("@Delegate must be \"owner/Class.method\": " + target);
        }
        String calledOwner = target.substring(0, dot);
        MethodEntry called = staticMethod(ClientClasses.get(calledOwner), calledOwner, target.substring(dot + 1));
        List<TypeDescriptor> passed = new ArrayList<>();
        if (!AccessFlags.isStatic(hook.getAccess()))
        {
            passed.add(TypeDescriptor.forClass(owner.getClassName()));
        }
        passed.addAll(List.of(hook.getTypeDescriptor().getArgumentTypes()));
        TypeDescriptor[] parameters = called.getTypeDescriptor().getArgumentTypes();
        if (parameters.length != passed.size())
        {
            throw new IllegalArgumentException("@Delegate " + target + called.getDesc() + " takes " + parameters.length + " arguments but the hook passes " + passed.size());
        }
        CodeBuilder body = CodeBuilder.detached();
        int slot = 0;
        for (int i = 0; i < parameters.length; i++)
        {
            body.load(passed.get(i), slot);
            cast(body, passed.get(i), parameters[i], "argument " + i + " of @Delegate " + target);
            slot += passed.get(i).getSize();
        }
        body.invokestatic(calledOwner, called.getName(), called.getDesc());
        TypeDescriptor returned = called.getTypeDescriptor().getReturnType();
        TypeDescriptor hookReturn = hook.getTypeDescriptor().getReturnType();
        if (hookReturn.getSort() == TypeDescriptor.VOID)
        {
            body.pop(returned);
        }
        else
        {
            cast(body, returned, hookReturn, "the result of @Delegate " + target);
        }
        return Code.define(owner, hook.getAccess() & ~AccessFlags.ACC_NATIVE, hook.getName(), hook.getDesc(), body.return_(hookReturn));
    }

    private static MethodEntry staticMethod(ClassFile type, String owner, String name)
    {
        if (type == null)
        {
            throw new IllegalArgumentException("@Delegate class " + owner + " not found");
        }
        MethodEntry found = null;
        for (MethodEntry candidate : type.getMethods())
        {
            if (candidate.getName().equals(name) && AccessFlags.isStatic(candidate.getAccess()))
            {
                if (found != null)
                {
                    throw new IllegalArgumentException("@Delegate " + owner + "." + name + " is overloaded");
                }
                found = candidate;
            }
        }
        if (found == null)
        {
            throw new IllegalArgumentException("@Delegate " + owner + " has no static method " + name);
        }
        if (!AccessFlags.isPublic(found.getAccess()) || !AccessFlags.isPublic(type.getAccess()))
        {
            throw new IllegalArgumentException("@Delegate " + owner + "." + name + " is not public");
        }
        if (AccessFlags.isInterface(type.getAccess()))
        {
            throw new IllegalArgumentException("@Delegate " + owner + " is an interface");
        }
        return found;
    }

    private static void cast(CodeBuilder body, TypeDescriptor from, TypeDescriptor to, String what)
    {
        boolean reference = to.isReference();
        if (reference != from.isReference() || !reference && !from.equals(to))
        {
            throw new IllegalArgumentException(what + " is " + from + " but " + to + " is needed");
        }
        if (reference && !to.equals(from) && !to.getInternalName().equals("java/lang/Object"))
        {
            body.checkcast(to);
        }
    }
}
