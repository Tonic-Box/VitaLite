package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.*;
import com.tonic.injector.util.Code;


@Mixin("net/runelite/client/ui/SplashScreen")
public class SplashScreenMixin
{
    @Insert(
            method = "<init>",
            at = @At(value = AtTarget.RETURN),
            raw = true
    )
    public static void constructorHook(CodeWriter code, Instruction insertionPoint)
    {
        Code.before(code, insertionPoint, CodeBuilder.detached()
                .aload(0)
                .invokestatic(
                        "com/tonic/runelite/ClientUIUpdater",
                        "patchSplashScreen",
                        "(Ljavax/swing/JFrame;)V"
                ));

        for (Instruction instruction : code.getInstructionList())
        {
            if ("runelite_splash.png".equals(Code.constant(instruction)))
            {
                Code.replace(code, instruction, CodeBuilder.detached().ldc("icon_splash.png"));
            }
            else if ("net/runelite/client/ui/SplashScreen".equals(Code.classConstant(instruction)))
            {
                Code.replace(code, instruction, CodeBuilder.detached().ldcClass("com/tonic/vitalite/Main"));
            }
        }
    }
}
