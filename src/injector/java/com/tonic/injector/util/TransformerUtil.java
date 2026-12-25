package com.tonic.injector.util;

import com.tonic.injector.Injector;
import com.tonic.injector.RLInjector;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.util.MappingProvider;
import com.tonic.util.dto.JClass;
import com.tonic.util.dto.JMethod;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Resolves what a mixin's hooks target and runs the hooks that edit bytecode themselves.
 */
public final class TransformerUtil
{
    private TransformerUtil()
    {
    }

    /**
     * @param mixin a mixin class
     * @return the class it targets, or null when there is none
     */
    public static ClassFile getBaseClass(ClassFile mixin)
    {
        return getBaseClass(Mixins.target(mixin));
    }

    /**
     * @param className a RuneLite internal name or a mapped client class name
     * @return that class, or null when there is none
     */
    public static ClassFile getBaseClass(String className)
    {
        if (className.contains("/"))
        {
            return RLInjector.runelite.get(className);
        }
        JClass mapped = MappingProvider.getClass(className);
        return mapped == null ? null : Injector.gamepack.get(mapped.getObfuscatedName());
    }

    /**
     * Finds the method a hook targets, recording a failure when it does not exist.
     *
     * @param hook the hook, for the failure message
     * @param mixin the mixin class declaring the hook
     * @param targetMethodName the name of the targeted method
     * @param descriptor the targeted method's descriptor for RuneLite targets, or null or empty for the first of that name
     * @return the method, or null
     * @throws IllegalArgumentException if a descriptor is given for a client method
     */
    public static MethodEntry requireTargetMethod(String hook, ClassFile mixin, String targetMethodName, String descriptor)
    {
        boolean described = descriptor != null && !descriptor.isEmpty();
        MethodEntry target = targetMethod(mixin, targetMethodName, described ? descriptor : null);
        InjectionFailures.require(target != null, hook + ": target method " + targetMethodName + (described ? descriptor : "") + " not found");
        return target;
    }

    private static MethodEntry targetMethod(ClassFile mixin, String name, String descriptor)
    {
        String className = Mixins.target(mixin);
        if (Mixins.isRuneLite(mixin))
        {
            ClassFile owner = RLInjector.runelite.get(className);
            if (owner == null)
            {
                throw new IllegalStateException("Could not find runelite class for " + className);
            }
            return descriptor == null ? owner.getMethod(name) : owner.getMethod(name, descriptor);
        }
        if (descriptor != null)
        {
            throw new IllegalArgumentException("desc " + descriptor + " given for gamepack method " + name + ": gamepack methods are found by their mapping, desc is for RuneLite targets only");
        }
        JMethod method = mapped(className, name);
        ClassFile owner = Injector.gamepack.get(method.getOwnerObfuscatedName());
        if (owner == null)
        {
            throw new IllegalStateException("Could not find gamepack class for " + className + "." + name);
        }
        return owner.getMethod(method.getObfuscatedName(), method.getDescriptor());
    }

    private static JMethod mapped(String className, String methodName)
    {
        JClass owner = MappingProvider.getClass(className);
        if (owner == null)
        {
            throw new IllegalStateException("Could not find class mapping for " + className);
        }
        JMethod method = MappingProvider.getMethod(owner, methodName);
        if (method == null)
        {
            throw new IllegalStateException("Could not find method mapping for " + methodName + " in class " + className);
        }
        return method;
    }

    /**
     * Picks the matches a hook applies to, recording a failure when the matches are not what the hook asked for.
     *
     * @param hook the hook, for messages
     * @param matches everything that matched
     * @param expected how many matches there must be, or negative for any number
     * @param all whether the hook applies to every match
     * @param ordinal which match to take, -1 for the last, or Integer.MIN_VALUE for the first
     * @return the chosen matches, or null
     */
    public static <T> List<T> select(String hook, List<T> matches, int expected, boolean all, int ordinal)
    {
        if (expected >= 0 && matches.size() != expected)
        {
            InjectionFailures.record(hook + ": " + matches.size() + " matches where " + expected + " were expected");
            return null;
        }
        if (matches.isEmpty())
        {
            InjectionFailures.record(hook + ": nothing matched");
            return null;
        }
        if (all)
        {
            return matches;
        }
        boolean unset = ordinal == Integer.MIN_VALUE;
        if (unset && expected < 0 && matches.size() > 1)
        {
            System.out.println("[Injector] Warning: " + hook + ": " + matches.size() + " matches and no ordinal, all or expectedMatches; using the first");
        }
        int index = unset ? 0 : ordinal == -1 ? matches.size() - 1 : ordinal;
        if (index < 0 || index >= matches.size())
        {
            InjectionFailures.record(hook + ": ordinal " + ordinal + " but only " + matches.size() + " matches");
            return null;
        }
        return List.of(matches.get(index));
    }

    /**
     * Runs a static hook of a mixin class that edits bytecode itself.
     *
     * @param mixin the mixin class
     * @param hook the hook method
     * @param arguments what to pass it
     * @throws ReflectiveOperationException if the hook cannot be found or called
     */
    public static void invokeRaw(ClassFile mixin, MethodEntry hook, Object... arguments) throws ReflectiveOperationException
    {
        Class<?> type = Class.forName(mixin.getClassName().replace('/', '.'), true, TransformerUtil.class.getClassLoader());
        for (Method candidate : type.getDeclaredMethods())
        {
            if (candidate.getName().equals(hook.getName()) && candidate.getParameterCount() == arguments.length)
            {
                candidate.setAccessible(true);
                invoke(candidate, arguments);
                return;
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + hook.getName());
    }

    private static void invoke(Method hook, Object[] arguments) throws ReflectiveOperationException
    {
        try
        {
            hook.invoke(null, arguments);
        }
        catch (InvocationTargetException e)
        {
            if (e.getCause() instanceof RuntimeException)
            {
                throw (RuntimeException) e.getCause();
            }
            throw e;
        }
    }
}
