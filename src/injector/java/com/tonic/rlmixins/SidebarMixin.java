package com.tonic.rlmixins;

import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Delegate;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.StreamerBridges;

@Mixin("net/runelite/client/ui/Sidebar")
public class SidebarMixin
{
    /**
     * Has streamer mode put the stock tabs first, where the mirror shows them, each time RuneLite lays its tabs out from their saved order.
     */
    @Insert(method = "reassignButtons", desc = "()V", at = @At(value = AtTarget.RETURN), all = true, gate = StreamerBridges.STREAMER_ACTIVE)
    @Delegate("com/tonic/services/streamer/SidebarOrder.tabsAssigned")
    public native void streamerTabsAssigned();
}
