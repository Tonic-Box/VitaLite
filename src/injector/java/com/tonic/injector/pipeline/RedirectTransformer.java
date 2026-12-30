package com.tonic.injector.pipeline;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Redirect;
import com.tonic.injector.types.InstructionMatcher;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.Gates;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.injector.util.Mixins;
import com.tonic.injector.util.TransformerUtil;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;
import com.tonic.yabr.type.TypeDescriptor;
import com.tonic.util.MappingProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Sends chosen calls in a class to a static hook that takes the call's receiver and arguments.
 */
public final class RedirectTransformer
{
    private static final String EVERY_METHOD = "*";
    private static final String ORIGINAL = "original";
    private static final String AFTER = "after";

    private RedirectTransformer()
    {
    }

    /**
     * Replaces the calls a hook's injection point matches with calls to the hook, recording a failure when it cannot.
     *
     * @param mixin the mixin class
     * @param method the hook
     */
    public static void patch(ClassFile mixin, MethodEntry method)
    {
        String hook = "@Redirect " + mixin.getClassName() + "." + method.getName();
        try
        {
            Redirect redirect = Annotations.get(method, Redirect.class);
            if (!AccessFlags.isStatic(method.getAccess()))
            {
                InjectionFailures.record(hook + ": the hook must be static");
                return;
            }
            String targetName = Mixins.target(mixin);
            boolean gamepack = !Mixins.isRuneLite(mixin);
            ClassFile target = TransformerUtil.getBaseClass(mixin);
            MethodEntry copied = InjectTransformer.patch(target, mixin, method);
            List<MethodEntry> searched = new ArrayList<>();
            if (redirect.method().equals(EVERY_METHOD))
            {
                for (MethodEntry candidate : target.getMethods())
                {
                    if (candidate != copied && candidate.getCodeAttribute() != null && mixin.getMethod(candidate.getName(), candidate.getDesc()) == null)
                    {
                        searched.add(candidate);
                    }
                }
            }
            else
            {
                MethodEntry single = TransformerUtil.requireTargetMethod(hook, mixin, redirect.method(), redirect.desc());
                if (single == null)
                {
                    return;
                }
                searched.add(single);
            }
            List<Map.Entry<CodeWriter, Integer>> calls = new ArrayList<>();
            for (MethodEntry searchedMethod : searched)
            {
                CodeWriter code = new CodeWriter(searchedMethod);
                for (int match : InstructionMatcher.findMatches(code, redirect.at(), redirect.slice(), gamepack ? MappingProvider.getClass(targetName) : null, gamepack))
                {
                    if (!(code.getInstructionList().get(match) instanceof InvokeInsn))
                    {
                        InjectionFailures.record(hook + ": matched " + code.getInstructionList().get(match) + ", which is not a call");
                        return;
                    }
                    calls.add(Map.entry(code, match));
                }
            }
            List<Map.Entry<CodeWriter, Integer>> chosen = TransformerUtil.select(hook, calls, redirect.expectedMatches(), redirect.all(), redirect.ordinal());
            if (chosen == null)
            {
                return;
            }
            for (int i = chosen.size() - 1; i >= 0; i--)
            {
                CodeWriter code = chosen.get(i).getKey();
                redirect(code, code.getInstructionList().get(chosen.get(i).getValue()), target.getClassName(), method, redirect.gate());
            }
            chosen.forEach(call -> call.getKey().write());
            System.out.println("Successfully redirected " + chosen.size() + " call(s) to " + method.getName());
        }
        catch (Exception | LinkageError e)
        {
            InjectionFailures.record(hook + ": " + e);
            e.printStackTrace();
        }
    }

    /**
     * Replaces one call with a call to a static hook, or chooses between the two by a gate.
     *
     * @param code the method making the call
     * @param call the call instruction
     * @param hookOwner the internal name of the class holding the hook
     * @param hook the hook
     * @param gate a static boolean as "owner/Class.field" that sends the call to the hook while true, or empty for always
     * @throws IllegalArgumentException if the hook does not take what the call passes or return what it returns
     */
    public static void redirect(CodeWriter code, Instruction call, String hookOwner, MethodEntry hook, String gate)
    {
        InvokeInsn original = (InvokeInsn) call;
        String misfit = misfit(original, hook.getDesc());
        if (misfit != null)
        {
            throw new IllegalArgumentException(misfit);
        }
        TypeDescriptor returned = TypeDescriptor.parse(original.getMethodDescriptor()).getReturnType();
        boolean cast = returned.isReference() && !returned.equals(hook.getTypeDescriptor().getReturnType());
        CodeBuilder redirected = CodeBuilder.detached();
        if (!gate.isEmpty())
        {
            Gates.read(redirected.externalLabel(AFTER), gate).ifeq(ORIGINAL);
        }
        redirected.invokestatic(hookOwner, hook.getName(), hook.getDesc());
        if (cast)
        {
            redirected.checkcast(returned);
        }
        if (gate.isEmpty())
        {
            Code.replace(code, call, redirected);
            return;
        }
        redirected.goto_(AFTER).label(ORIGINAL);
        code.insertEntryBefore(call, redirected.assemble(Code.owner(code)).bindLabel(AFTER, code.next(call)));
    }

    private static String misfit(InvokeInsn call, String hookDescriptor)
    {
        String called = call.getOwnerClass() + "." + call.getMethodName() + call.getMethodDescriptor();
        TypeDescriptor[] passed = TypeDescriptor.parse(Code.receiverFirst(call)).getArgumentTypes();
        TypeDescriptor[] taken = TypeDescriptor.parse(hookDescriptor).getArgumentTypes();
        if (taken.length != passed.length)
        {
            return "the hook takes " + taken.length + " arguments but " + called + " passes " + passed.length;
        }
        for (int i = 0; i < taken.length; i++)
        {
            if (!fits(passed[i], taken[i]))
            {
                return "argument " + i + " of " + called + " is " + passed[i] + " but the hook takes " + taken[i];
            }
        }
        TypeDescriptor returned = TypeDescriptor.parse(call.getMethodDescriptor()).getReturnType();
        TypeDescriptor hookReturn = TypeDescriptor.parse(hookDescriptor).getReturnType();
        return fits(returned, hookReturn) ? null : "the hook returns " + hookReturn + " but " + called + " returns " + returned;
    }

    private static boolean fits(TypeDescriptor a, TypeDescriptor b)
    {
        return a.isReference() ? b.isReference() : a.equals(b);
    }
}
