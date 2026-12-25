package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.LocalPlayerGuard;

/**
 * Stops the ground marker overlay throwing while the local player is not loaded, which it reads unchecked for each marked tile it draws.
 */
@Mixin("net/runelite/client/plugins/groundmarkers/GroundMarkerOverlay")
public class GroundMarkerOverlayMixin
{
    /**
     * Has each marked tile's draw skip while the local player is not loaded.
     *
     * @param code the code of GroundMarkerOverlay.drawTile(Graphics2D, WorldView, WorldPoint, Color, String, Stroke)
     */
    @Insert(
            method = "drawTile",
            desc = "(Ljava/awt/Graphics2D;Lnet/runelite/api/WorldView;Lnet/runelite/api/coords/WorldPoint;Ljava/awt/Color;Ljava/lang/String;Ljava/awt/Stroke;)V",
            raw = true
    )
    public static void skipWithoutLocalPlayer(CodeWriter code)
    {
        LocalPlayerGuard.returnWhenMissing(code);
    }
}
