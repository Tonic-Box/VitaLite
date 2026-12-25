package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Delegate;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.Gates;
import com.tonic.injector.util.StreamerBridges;

/**
 * Lets GroundHooks draw the frame's ground shapes into the GPU plugin's scene, after the scene and before it is shown, and has GpuMirror read the scene back for the streamer mirror just before that.
 */
@Mixin("net/runelite/client/plugins/gpu/GpuPlugin")
public class GpuPluginMixin
{
    private static final String GPU_PLUGIN = "net/runelite/client/plugins/gpu/GpuPlugin";

    /**
     * Reads the scene back for the streamer mirror, then draws the frame's ground shapes into it, just before the plugin shows it.
     *
     * @param code the code of GpuPlugin.draw(int)
     * @param insertionPoint the blitSceneFbo call
     */
    @Insert(method = "draw", desc = "(I)V", at = @At(value = AtTarget.INVOKE, owner = GPU_PLUGIN, target = "blitSceneFbo"), expectedMatches = 1, raw = true)
    public static void drawScene(CodeWriter code, Instruction insertionPoint)
    {
        Code.before(code, insertionPoint, Gates.around(StreamerBridges.STREAMER_ACTIVE, readBack -> readBack
                .aload(0)
                .getfield(GPU_PLUGIN, "fboScene", "I")
                .aload(0)
                .getfield(GPU_PLUGIN, "lastStretchedCanvasWidth", "I")
                .aload(0)
                .getfield(GPU_PLUGIN, "lastStretchedCanvasHeight", "I")
                .invokestatic("com/tonic/services/streamer/GpuMirror", "scene", "(III)V"))
                .aload(0)
                .getfield(GPU_PLUGIN, "fboScene", "I")
                .getstatic(GPU_PLUGIN, "glProgram", "I")
                .aload(0)
                .getfield(GPU_PLUGIN, "uniWorldProj", "I")
                .invokestatic("com/tonic/services/ground/GroundHooks", "drawGl", "(III)V"));
    }

    /**
     * Ends streamer mode's GPU readback at each return of the plugin's frame, which also lets go of its buffers once streamer mode is off.
     */
    @Insert(method = "draw", desc = "(I)V", at = @At(value = AtTarget.RETURN), all = true)
    @Delegate("com/tonic/services/streamer/GpuMirror.frameDone")
    public static native void streamerFrameDone();
}
