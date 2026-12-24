package com.tonic.rlmixins;

import com.tonic.analysis.CodeWriter;
import com.tonic.analysis.instruction.Instruction;
import com.tonic.builder.CodeBuilder;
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
