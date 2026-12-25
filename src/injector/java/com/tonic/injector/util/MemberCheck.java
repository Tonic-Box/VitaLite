package com.tonic.injector.util;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.FieldInsn;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MemberEntry;
import com.tonic.yabr.parser.constpool.ClassRefItem;
import com.tonic.yabr.parser.constpool.Item;

import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Checks that the members patched code reaches exist and are reached as what they are, static or not.
 */
public final class MemberCheck
{
    private static final String VITALITE = "com/tonic/";
    private static final int MISSING = -1;
    private static final int ASSUMED = -2;

    private MemberCheck()
    {
    }

    /**
     * Records a failure for every member of the class itself that its code reaches wrongly.
     *
     * @param classFile the class to check
     * @param classes the classes its supertypes are looked up in, by internal name
     */
    public static void verify(ClassFile classFile, Map<String, ClassFile> classes)
    {
        check(classFile, owner -> owner.equals(classFile.getClassName()), classes::get);
    }

    /**
     * Records a failure for every member of the client's own classes that the class's code reaches wrongly.
     *
     * @param classFile the class to check
     */
    public static void verifyVitaLite(ClassFile classFile)
    {
        if (reaches(classFile.getConstPool()))
        {
            check(classFile, owner -> owner.startsWith(VITALITE), ClientClasses::get);
        }
    }

    private static boolean reaches(ConstPool constPool)
    {
        List<Item<?>> items = constPool.getItems();
        for (int i = 1; i < items.size(); i++)
        {
            if (items.get(i) instanceof ClassRefItem && constPool.getClassName(i).startsWith(VITALITE))
            {
                return true;
            }
        }
        return false;
    }

    private static void check(ClassFile classFile, Predicate<String> checked, Function<String, ClassFile> classes)
    {
        for (CodeWriter code : Code.bodies(classFile))
        {
            String where = classFile.getClassName() + "." + code.getMethodEntry().getName() + code.getMethodEntry().getDesc();
            for (Instruction instruction : code.getInstructions())
            {
                if (instruction instanceof InvokeInsn)
                {
                    InvokeInsn call = (InvokeInsn) instruction;
                    check(where, classFile, checked, classes, call.getOwnerClass(), call.getMethodName(), call.getMethodDescriptor(), true, call.isStatic());
                }
                else if (instruction instanceof FieldInsn)
                {
                    FieldInsn access = (FieldInsn) instruction;
                    check(where, classFile, checked, classes, access.getOwnerClass(), access.getFieldName(), access.getFieldDescriptor(), false, access.isStatic());
                }
            }
        }
    }

    private static void check(String where, ClassFile classFile, Predicate<String> checked, Function<String, ClassFile> classes, String owner, String name, String descriptor, boolean method, boolean asStatic)
    {
        if (!checked.test(owner))
        {
            return;
        }
        ClassFile type = owner.equals(classFile.getClassName()) ? classFile : classes.apply(owner);
        if (type == null)
        {
            InjectionFailures.record(where + " refers to missing class " + owner);
            return;
        }
        String member = (method ? "method " : "field ") + owner + "." + name + (method ? "" : " ") + descriptor;
        int access = access(type, name, descriptor, method, classes);
        if (access == MISSING)
        {
            InjectionFailures.record(where + " refers to missing " + member);
        }
        else if (access != ASSUMED && Modifier.isStatic(access) != asStatic)
        {
            InjectionFailures.record(where + " reaches " + member + (asStatic ? " as static, but it is not" : " as an instance member, but it is static"));
        }
    }

    private static int access(ClassFile type, String name, String descriptor, boolean method, Function<String, ClassFile> classes)
    {
        for (MemberEntry candidate : method ? type.getMethods() : type.getFields())
        {
            if (candidate.getName().equals(name) && candidate.getDesc().equals(descriptor))
            {
                return candidate.getAccess();
            }
        }
        if (type.getSuperClassName() != null)
        {
            int inherited = inherited(type.getSuperClassName(), name, descriptor, method, classes);
            if (inherited != MISSING)
            {
                return inherited;
            }
        }
        for (String face : type.getInterfaceNames())
        {
            int inherited = inherited(face, name, descriptor, method, classes);
            if (inherited != MISSING)
            {
                return inherited;
            }
        }
        return MISSING;
    }

    private static int inherited(String owner, String name, String descriptor, boolean method, Function<String, ClassFile> classes)
    {
        ClassFile known = classes.apply(owner);
        if (known != null)
        {
            return access(known, name, descriptor, method, classes);
        }
        if (!owner.equals("java/lang/Object"))
        {
            return ASSUMED;
        }
        if (!method)
        {
            return MISSING;
        }
        for (Method candidate : Object.class.getDeclaredMethods())
        {
            if (candidate.getName().equals(name) && descriptor(candidate).equals(descriptor))
            {
                return candidate.getModifiers();
            }
        }
        return MISSING;
    }

    private static String descriptor(Method method)
    {
        return MethodType.methodType(method.getReturnType(), method.getParameterTypes()).toMethodDescriptorString();
    }
}
