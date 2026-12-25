package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;


@Mixin("net/runelite/client/plugins/config/PluginListItem")
public class PluginListItemMixin
{
    @Insert(
            method = "<init>",
            at = @At(value = AtTarget.RETURN),
            raw = true
    )
    public static void constructorHook(CodeWriter code, Instruction insertionPoint) {
        Code.before(code, insertionPoint, CodeBuilder.detached()
                .label("try")
                .aload(0)
                .aload(0)
                .getfield(
                        "net/runelite/client/plugins/config/PluginListItem",
                        "pluginConfig",
                        "Lnet/runelite/client/plugins/config/PluginConfigurationDescriptor;"
                )
                .invokevirtual(
                        "net/runelite/client/plugins/config/PluginConfigurationDescriptor",
                        "getPlugin",
                        "()Lnet/runelite/client/plugins/Plugin;"
                )
                .invokestatic(
                        "com/tonic/services/hotswapper/PluginReloader",
                        "addRedButtonAfterPin",
                        "(Ljavax/swing/JPanel;Lnet/runelite/client/plugins/Plugin;)V"
                )
                .label("tried")
                .goto_("after")
                .label("caught")
                .dup()
                .invokevirtual("java/lang/Exception", "printStackTrace", "()V")
                .pop()
                .label("after")
                .trycatch("try", "tried", "caught", "java/lang/Exception"));
    }
}
