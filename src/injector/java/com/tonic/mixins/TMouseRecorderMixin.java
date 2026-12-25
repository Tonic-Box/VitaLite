package com.tonic.mixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.LoopSleepInjector;

@Mixin("MouseRecorder")
public class TMouseRecorderMixin {
    @Insert(method = "run", raw = true)
    public static void constructorHook(CodeWriter code) {
        LoopSleepInjector.injectConditionalSleepSafe(code, "com/tonic/services/ClickManager", "shouldBlockManualMovement", "()Z");
    }
}
