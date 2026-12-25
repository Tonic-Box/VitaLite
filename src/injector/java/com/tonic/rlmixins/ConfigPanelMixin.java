package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;

@Mixin("net/runelite/client/plugins/config/ConfigPanel")
public class ConfigPanelMixin
{
    @Insert(
            method = "createCheckbox",
            at = @At(value = AtTarget.RETURN),
            raw = true
    )
    public static void switchCheckbox(CodeWriter code, Instruction insertionPoint)
    {
        Code.before(code, insertionPoint, CodeBuilder.detached()
                .dup()
                .invokestatic(
                        "com/tonic/ui/sdn/HubTheme",
                        "styleSwitch",
                        "(Ljavax/swing/JCheckBox;)V"
                ));
    }
}
