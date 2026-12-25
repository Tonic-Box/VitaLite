package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.*;
import com.tonic.injector.util.Code;

@Mixin("net/runelite/client/eventbus/EventBus")
public class EventBusMixin {
    @Insert(
            method = "register",
            at = @At(
                    value = AtTarget.INVOKE,
                    owner = "com/google/common/base/Preconditions",
                    target = "checkArgument(ZLjava/lang/Object;)V"
            ),
            ordinal = -1,
            raw = true
    )
    public static void register(CodeWriter code, Instruction insertionPoint)
    {
        Code.replace(code, insertionPoint, CodeBuilder.detached().pop2());
    }
}
