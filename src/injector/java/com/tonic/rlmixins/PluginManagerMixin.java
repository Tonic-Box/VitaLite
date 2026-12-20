package com.tonic.rlmixins;

import com.tonic.analysis.CodeWriter;
import com.tonic.analysis.instruction.CheckCastInstruction;
import com.tonic.analysis.instruction.Instruction;
import com.tonic.analysis.instruction.InvokeInsn;
import com.tonic.analysis.instruction.InvokeSpecialInstruction;
import com.tonic.analysis.instruction.InvokeStaticInstruction;
import com.tonic.analysis.instruction.NewObjectInstruction;
import com.tonic.builder.CodeBuilder;
import com.tonic.injector.annotations.*;
import com.tonic.injector.util.Code;
import com.tonic.util.Opcode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Mixin("net/runelite/client/plugins/PluginManager")
public class PluginManagerMixin {
    private static final String PLUGIN_LOADER = "net/runelite/client/plugins/PluginClassLoader";
    private static final String HOTSWAP_LOADER = "com/tonic/services/hotswapper/PluginClassLoader";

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
            at = @At(
                    value = AtTarget.GETFIELD,
                    owner = "net/runelite/client/plugins/PluginManager",
                    target = "developerMode"
            ),
            raw = true
    )
    public static void loadSideLoadPlugins(CodeWriter code, Instruction insertionPoint)
    {
        Code.after(code, insertionPoint, CodeBuilder.detached().pop().iconst(1));
        removeSideLoadLog(code);

        for (int i = code.getInstructionList().size() - 1; i >= 0; i--)
        {
            useHotswapLoader(code, code.getInstructionList().get(i));
        }

        for (int i = code.getInstructionList().size() - 1; i >= 0; i--)
        {
            List<Instruction> instructions = code.getInstructionList();
            if (!Code.calls(instructions.get(i), "com/google/common/reflect/ClassPath", "from"))
            {
                continue;
            }
            int end = i;
            while (end < instructions.size() && !(instructions.get(end) instanceof CheckCastInstruction && ((CheckCastInstruction) instructions.get(end)).resolveClass().equals("java/util/List")))
            {
                end++;
            }
            if (end == instructions.size())
            {
                continue;
            }
            List<Instruction> scan = new ArrayList<>(instructions.subList(i + 1, end + 1));
            Code.replace(code, instructions.get(i), CodeBuilder.detached().checkcast(HOTSWAP_LOADER).invokevirtual(HOTSWAP_LOADER, "getClasses", "()Ljava/util/List;"));
            code.removeInstructions(scan);
        }

        for (Instruction exit : Code.returns(code))
        {
            Code.before(code, exit, CodeBuilder.detached()
                    .aload(0)
                    .invokestatic("com/tonic/services/hotswapper/PluginReloader", "registerLoaded", "(Lnet/runelite/client/plugins/PluginManager;)V")
                    .aload(0)
                    .invokestatic("com/tonic/services/hub/HubLoader", "load", "(Lnet/runelite/client/plugins/PluginManager;)V"));
        }
    }

    private static void removeSideLoadLog(CodeWriter code)
    {
        List<Instruction> instructions = code.getInstructionList();
        for (int i = 0; i < instructions.size() - 3; i++)
        {
            if (Code.is(instructions.get(i), Opcode.GETSTATIC)
                    && "Side-loading plugin {}".equals(Code.constant(instructions.get(i + 1)))
                    && Code.isLoad(instructions.get(i + 2), 'a')
                    && instructions.get(i + 3) instanceof InvokeInsn
                    && ((InvokeInsn) instructions.get(i + 3)).getMethodName().equals("info"))
            {
                code.removeInstructions(new ArrayList<>(instructions.subList(i, i + 4)));
                return;
            }
        }
    }

    private static void useHotswapLoader(CodeWriter code, Instruction instruction)
    {
        if (instruction instanceof NewObjectInstruction && ((NewObjectInstruction) instruction).resolveClass().equals(PLUGIN_LOADER))
        {
            Code.replace(code, instruction, CodeBuilder.detached().new_(HOTSWAP_LOADER));
        }
        else if (instruction instanceof CheckCastInstruction && ((CheckCastInstruction) instruction).resolveClass().equals(PLUGIN_LOADER))
        {
            Code.replace(code, instruction, CodeBuilder.detached().checkcast(HOTSWAP_LOADER));
        }
        else if (instruction instanceof InvokeInsn && ((InvokeInsn) instruction).getOwnerClass().equals(PLUGIN_LOADER))
        {
            InvokeInsn call = (InvokeInsn) instruction;
            CodeBuilder moved = CodeBuilder.detached();
            if (call instanceof InvokeSpecialInstruction)
            {
                moved.invokespecial(HOTSWAP_LOADER, call.getMethodName(), call.getMethodDescriptor());
            }
            else if (call instanceof InvokeStaticInstruction)
            {
                moved.invokestatic(HOTSWAP_LOADER, call.getMethodName(), call.getMethodDescriptor());
            }
            else
            {
                moved.invokevirtual(HOTSWAP_LOADER, call.getMethodName(), call.getMethodDescriptor());
            }
            Code.replace(code, instruction, moved);
        }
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
