package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Delegate;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;

import java.awt.Graphics2D;

/**
 * Leaves RuneLite's overlays laid over the scene undrawn while WorldOverlays says so, as while a VR
 * headset shows the world itself, and draws the rest, those over the interfaces too, through
 * GroundHooks so their ground shapes can be drawn on the ground; also paints VitaLite's world select.
 */
@Mixin("net/runelite/client/ui/overlay/OverlayRenderer")
public class OverlayRendererMixin
{
    private static final String GROUND_HOOKS = "com/tonic/services/ground/GroundHooks";
    private static final String LAYER_HOOK = "(Ljava/awt/Graphics2D;Lnet/runelite/client/ui/overlay/OverlayLayer;)";

    @Insert(
            method = "renderOverlayLayer",
            raw = true
    )
    public static void skipWorldLayers(CodeWriter code)
    {
        for (Instruction exit : Code.returns(code))
        {
            Code.before(code, exit, CodeBuilder.detached()
                    .aload(1)
                    .aload(2)
                    .invokestatic(GROUND_HOOKS, "finish", LAYER_HOOK + "V"));
        }

        Code.atStart(code, CodeBuilder.detached()
                .aload(1)
                .aload(2)
                .invokestatic(GROUND_HOOKS, "wrap", LAYER_HOOK + "Ljava/awt/Graphics2D;")
                .astore(1)
                .aload(2)
                .invokestatic("com/tonic/services/WorldOverlays", "skips", "(Ljava/lang/Object;)Z")
                .ifeq("draw")
                .vreturn()
                .label("draw"));
    }

    /**
     * Paints VitaLite's world select over the whole canvas while it is open, on the layer drawn last each frame, the login screen included.
     *
     * @param graphics the frame's graphics
     * @param layer the layer being drawn
     */
    @Insert(method = "renderOverlayLayer", at = @At(value = AtTarget.HEAD), gate = "com/tonic/services/worldselect/WorldSelectBridge.open")
    @Delegate("com/tonic/services/worldselect/WorldSelect.paint")
    public static native void paintWorldSelect(Graphics2D graphics, Object layer);

    @Insert(
            method = "renderAfterInterface",
            raw = true
    )
    public static void captureAfterInterface(CodeWriter code)
    {
        Code.atStart(code, wrapWidgets());
    }

    @Insert(
            method = "renderAfterLayer",
            raw = true
    )
    public static void captureAfterLayer(CodeWriter code)
    {
        Code.atStart(code, wrapWidgets());
    }

    private static CodeBuilder wrapWidgets()
    {
        return CodeBuilder.detached()
                .aload(1)
                .invokestatic(GROUND_HOOKS, "wrapWidgets", "(Ljava/awt/Graphics2D;)Ljava/awt/Graphics2D;")
                .astore(1);
    }
}
