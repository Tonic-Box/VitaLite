package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.*;
import com.tonic.injector.util.Code;
import com.tonic.yabr.util.Opcode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Mixin("net/runelite/client/plugins/PluginManager")
public class PluginManagerMixin {
    private static final List<String> allowed = new ArrayList<>()
    {{
        add("net.runelite.client.plugins.config");
        add("net.runelite.client.plugins.lowmemory");
        add("net.runelite.client.plugins.loginscreen");
    }};

    private static final List<String> disallowed = new ArrayList<>()
    {{
        add("net.runelite.client.plugins.account");
        add("net.runelite.client.plugins.crowdsourcing");
        add("net.runelite.client.plugins.twitch");
        add("net.runelite.client.plugins.xtea");
        add("net.runelite.client.plugins.jagexauth");
    }};

    @Insert(
            method = "loadSideLoadPlugins",
            raw = true
    )
    public static void loadSideLoadPlugins(CodeWriter code)
    {
        code.replaceBody(CodeBuilder.detached()
                .aload(0)
                .invokestatic("com/tonic/services/hotswapper/PluginReloader", "loadSideloaded", "(Lnet/runelite/client/plugins/PluginManager;)V")
                .vreturn()
                .assemble(Code.owner(code)));
    }

    @Insert(
            method = "loadPlugins",
            at = @At(
                    value = AtTarget.GETFIELD,
                    owner = "net/runelite/client/plugins/PluginManager",
                    target = "developerMode"
            ),
            raw = true
    )
    public static void loadPlugins(CodeWriter code, Instruction insertionPoint)
    {
        Code.replace(code, code.previous(insertionPoint), CodeBuilder.detached().iconst(1));
        code.removeInstruction(insertionPoint);

        List<Instruction> instructions = code.getInstructionList();
        int target = -1;
        for (int i = 0; i < instructions.size() - 2; i++)
        {
            if (Code.calls(instructions.get(i), "java/lang/Class", "getSuperclass") && Code.is(instructions.get(i + 2), Opcode.IF_ACMPEQ))
            {
                target = i;
            }
        }

        if (target != -1) {
            Instruction ldc = instructions.get(target + 1);
            Instruction jump = instructions.get(target + 2);
            Instruction matched = code.getBranchTargets().get(jump).get(0);

            code.insertAfter(instructions.get(target), CodeBuilder.detached()
                    .externalLabel("matched")
                    .ldcClass("net/runelite/client/plugins/Plugin")
                    .swap()
                    .invokevirtual("java/lang/Class", "isAssignableFrom", "(Ljava/lang/Class;)Z")
                    .ifne("matched")
                    .assemble(Code.owner(code)), Map.of("matched", matched));
            code.removeInstructions(List.of(ldc, code.next(ldc)));
        }
    }

    @Insert(
            method = "loadCorePlugins",
            at = @At(
                    value = AtTarget.STORE,
                    local = 2
            ),
            ordinal = -1,
            raw = true
    )
    public static void loadCorePlugins(CodeWriter code, Instruction insertionPoint)
    {
        CodeBuilder filter = CodeBuilder.detached()
                .new_("java/util/ArrayList")
                .dup()
                .invokespecial("java/util/ArrayList", "<init>", "()V")
                .astore(3)
                .invokestatic("com/tonic/vitalite/Main", "isMinMode", "()Z")
                .istore(7)
                .invokestatic("com/tonic/Static", "isRunningFromShadedJar", "()Z")
                .istore(8)
                .aload(2)
                .invokeinterface("java/util/List", "iterator", "()Ljava/util/Iterator;")
                .astore(4)
                .label("next")
                .aload(4)
                .invokeinterface("java/util/Iterator", "hasNext", "()Z")
                .ifeq("filtered")
                .aload(4)
                .invokeinterface("java/util/Iterator", "next", "()Ljava/lang/Object;")
                .checkcast("java/lang/Class")
                .astore(5)
                .aload(5)
                .invokevirtual("java/lang/Class", "getName", "()Ljava/lang/String;")
                .astore(6)
                .iload(8)
                .ifeq("anyBuild")
                .aload(6)
                .ldc("net.runelite.client.plugins.devtools")
                .invokevirtual("java/lang/String", "startsWith", "(Ljava/lang/String;)Z")
                .ifne("next")
                .label("anyBuild")
                .iload(7)
                .ifeq("checkDisallowed");
        startsWithAny(filter, allowed)
                .ifne("addPlugin")
                .goto_("next")
                .label("checkDisallowed");
        startsWithAny(filter, disallowed)
                .ifne("next")
                .label("addPlugin")
                .aload(3)
                .aload(5)
                .invokeinterface("java/util/List", "add", "(Ljava/lang/Object;)Z")
                .pop()
                .goto_("next")
                .label("filtered")
                .aload(3)
                .astore(2)
                .new_("com/tonic/model/RuneLite")
                .dup()
                .getstatic(
                        "com/tonic/vitalite/Main",
                        "CLASSLOADER",
                        "Lcom/tonic/classloader/RLClassLoader;"
                )
                .invokevirtual(
                        "com/tonic/classloader/RLClassLoader",
                        "getMain",
                        "()Ljava/lang/Class;"
                )
                .invokespecial(
                        "com/tonic/model/RuneLite",
                        "<init>",
                        "(Ljava/lang/Class;)V"
                )
                .ldc("RL")
                .invokestatic(
                        "com/tonic/Static",
                        "set",
                        "(Ljava/lang/Object;Ljava/lang/String;)V"
                )
                .invokestatic(
                        "com/tonic/services/GameManager",
                        "init",
                        "()V"
                )
                .invokestatic("com/tonic/Static",
                        "getInjector",
                        "()Lcom/google/inject/Injector;")
                .ldcClass("com/tonic/runelite/Install")
                .invokeinterface("com/google/inject/Injector",
                        "getInstance",
                        "(Ljava/lang/Class;)Ljava/lang/Object;")
                .checkcast("com/tonic/runelite/Install")
                .aload(2)
                .invokevirtual("com/tonic/runelite/Install",
                        "injectBuiltInPlugins",
                        "(Ljava/util/List;)V");

        Code.after(code, insertionPoint, filter);
    }

    private static CodeBuilder startsWithAny(CodeBuilder code, List<String> prefixes)
    {
        code.iconst(0);
        for (String prefix : prefixes)
        {
            code.aload(6)
                    .ldc(prefix)
                    .invokevirtual("java/lang/String", "startsWith", "(Ljava/lang/String;)Z")
                    .ior();
        }
        return code;
    }
}
