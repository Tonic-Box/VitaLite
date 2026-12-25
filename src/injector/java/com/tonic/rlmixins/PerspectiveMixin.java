package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;

/**
 * Reports every local point Perspective projects, and the corners of every tile polygon it builds, so ground shapes can be found in what overlays draw.
 */
@Mixin("net/runelite/api/Perspective")
public class PerspectiveMixin
{
    private static final String GROUND_HOOKS = "com/tonic/services/ground/GroundHooks";

    @Insert(
            method = "localToCanvas",
            desc = "(Lnet/runelite/api/Client;IIII)Lnet/runelite/api/Point;",
            raw = true
    )
    public static void reportProjection(CodeWriter code)
    {
        for (Instruction exit : Code.returns(code))
        {
            Code.before(code, exit, CodeBuilder.detached()
                    .dup()
                    .aload(0)
                    .iload(1)
                    .iload(2)
                    .iload(3)
                    .iload(4)
                    .invokestatic(GROUND_HOOKS, "projected", "(Lnet/runelite/api/Point;Lnet/runelite/api/Client;IIII)V"));
        }
    }

    @Insert(
            method = "getCanvasTileAreaPoly",
            desc = "(Lnet/runelite/api/Client;Lnet/runelite/api/coords/LocalPoint;IIII)Ljava/awt/Polygon;",
            raw = true
    )
    public static void reportTileArea(CodeWriter code)
    {
        for (Instruction exit : Code.returns(code))
        {
            Code.before(code, exit, CodeBuilder.detached().invokestatic(GROUND_HOOKS, "exitArea", "()V"));
        }

        Code.atStart(code, CodeBuilder.detached()
                .iload(4)
                .invokestatic(GROUND_HOOKS, "enterArea", "(I)V"));
    }
}
