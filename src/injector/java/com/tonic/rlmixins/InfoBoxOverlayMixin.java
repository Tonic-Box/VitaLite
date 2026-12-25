package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.Gates;
import com.tonic.injector.util.StreamerBridges;

/**
 * Passes the boxes an InfoBox panel draws through MirrorInfoBoxes while streamer mode is on, so the panel can be drawn for the mirror with only its stock boxes.
 */
@Mixin("net/runelite/client/ui/overlay/infobox/InfoBoxOverlay")
public class InfoBoxOverlayMixin
{
    private static final String INFO_BOX_OVERLAY = "net/runelite/client/ui/overlay/infobox/InfoBoxOverlay";

    /**
     * Passes each read of the panel's boxes through MirrorInfoBoxes while streamer mode is on.
     *
     * @param code the code of InfoBoxOverlay.render(Graphics2D)
     * @param insertionPoint a read of the boxes
     */
    @Insert(
            method = "render",
            desc = "(Ljava/awt/Graphics2D;)Ljava/awt/Dimension;",
            at = @At(value = AtTarget.GETFIELD, owner = INFO_BOX_OVERLAY, target = "infoBoxes"),
            all = true,
            raw = true
    )
    public static void filterBoxes(CodeWriter code, Instruction insertionPoint)
    {
        Code.after(code, insertionPoint, Gates.around(StreamerBridges.STREAMER_ACTIVE, filter -> filter.invokestatic("com/tonic/services/streamer/MirrorInfoBoxes", "boxes", "(Ljava/util/List;)Ljava/util/List;")));
    }
}
