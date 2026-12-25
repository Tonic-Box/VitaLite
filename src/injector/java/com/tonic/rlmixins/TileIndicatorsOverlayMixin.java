package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.LocalPlayerGuard;

/**
 * Stops the tile indicators overlay throwing on every frame drawn while the local player is not loaded, which it reads unchecked to find the hovered tile.
 */
@Mixin("net/runelite/client/plugins/tileindicators/TileIndicatorsOverlay")
public class TileIndicatorsOverlayMixin
{
    /**
     * Has the overlay draw nothing while the local player is not loaded.
     *
     * @param code the code of TileIndicatorsOverlay.render(Graphics2D)
     */
    @Insert(
            method = "render",
            desc = "(Ljava/awt/Graphics2D;)Ljava/awt/Dimension;",
            raw = true
    )
    public static void skipWithoutLocalPlayer(CodeWriter code)
    {
        LocalPlayerGuard.returnWhenMissing(code);
    }
}
