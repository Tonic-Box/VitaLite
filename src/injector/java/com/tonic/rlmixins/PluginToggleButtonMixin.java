package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;

import java.util.List;

@Mixin("net/runelite/client/plugins/config/PluginToggleButton")
public class PluginToggleButtonMixin
{
    private static final String LOAD_DESCRIPTOR = "(Ljava/lang/Class;Ljava/lang/String;)Ljava/awt/image/BufferedImage;";
    private static final String SWITCHER_PATH = "switcher_on.png";
    private static final String RECOLOR_DESCRIPTOR = "(Ljava/awt/Image;Ljava/awt/Color;)Ljava/awt/image/BufferedImage;";

    @Insert(
            method = "<clinit>",
            raw = true
    )
    public static void recolorToggleButton(CodeWriter code)
    {
        List<Instruction> instructions = code.getInstructionList();
        for (int i = 1; i < instructions.size(); i++)
        {
            if (!(instructions.get(i) instanceof InvokeInsn))
            {
                continue;
            }

            InvokeInsn call = (InvokeInsn) instructions.get(i);
            if (!"net/runelite/client/util/ImageUtil".equals(call.getOwnerClass())
                    || !"loadImageResource".equals(call.getMethodName())
                    || !LOAD_DESCRIPTOR.equals(call.getMethodDescriptor())
                    || !SWITCHER_PATH.equals(Code.constant(instructions.get(i - 1))))
            {
                continue;
            }

            Code.after(code, instructions.get(i), CodeBuilder.detached()
                    .getstatic(
                        "net/runelite/client/ui/ColorScheme",
                        "BRAND_ORANGE",
                        "Ljava/awt/Color;"
                    )
                    .invokestatic(
                        "com/tonic/services/streamer/MirrorImages",
                        "recolourKeepingStock",
                        RECOLOR_DESCRIPTOR
                    ));
            break;
        }
    }
}
