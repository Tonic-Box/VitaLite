package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;


@Mixin("net/runelite/client/plugins/config/TopLevelConfigPanel")
public class TopLevelConfigPanelMixin
{
    @Insert(
            method = "<init>",
            at = @At(
                    value = AtTarget.INVOKE,
                    owner = "net/runelite/client/plugins/config/TopLevelConfigPanel",
                    target = "addTab"
            ),
            ordinal = -1,
            raw = true
    )
    public static void constructorHook(CodeWriter code, Instruction insertionPoint)
    {
        Code.after(code, insertionPoint, CodeBuilder.detached()
                .aload(0)
                .invokestatic(
                        "com/tonic/ui/sdn/VitaExternalsPanel",
                        "get",
                        "()Lcom/tonic/ui/sdn/VitaExternalsPanel;"
                )
                .ldc("/com/tonic/vitalite/icon-small.png")
                .ldc("Vita Hub")
                .invokevirtual(
                        "net/runelite/client/plugins/config/TopLevelConfigPanel",
                        "addTab",
                        "(Lnet/runelite/client/ui/PluginPanel;Ljava/lang/String;Ljava/lang/String;)Lnet/runelite/client/ui/components/materialtabs/MaterialTab;"
                ).pop());
    }
}
