package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.LocalPlayerGuard;

/**
 * Stops the loot tracker's chat handler throwing when a game message arrives while the local player is not loaded,
 * such as while the world view of a boat being boarded or left is not there yet.
 */
@Mixin("net/runelite/client/plugins/loottracker/LootTrackerPlugin")
public class LootTrackerPluginMixin
{
    private static final String CLIENT = "net/runelite/api/Client";

    @Insert(
            method = "onChatMessage",
            raw = true
    )
    public static void skipWithoutLocalPlayer(CodeWriter code)
    {
        LocalPlayerGuard.returnWhenMissing(code);
    }
}
