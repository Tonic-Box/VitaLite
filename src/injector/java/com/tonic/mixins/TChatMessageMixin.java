package com.tonic.mixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;

/**
 * Reports each chat message added through the client's addChatMessage to StreamerChat, so the streamer mirror can tell who added it.
 */
@Mixin("Client")
public class TChatMessageMixin
{
    private static final String STREAMER_CHAT = "com/tonic/services/streamer/StreamerChat";

    /**
     * Hands the added message to StreamerChat as it is returned.
     *
     * @param code the code of Client.addChatMessage(ChatMessageType, String, String, String, boolean)
     * @param insertionPoint a return of the message
     */
    @Insert(method = "addChatMessage", at = @At(value = AtTarget.RETURN), all = true, raw = true)
    public static void reportAdded(CodeWriter code, Instruction insertionPoint)
    {
        Code.before(code, insertionPoint, CodeBuilder.detached().dup().invokestatic(STREAMER_CHAT, "added", "(Ljava/lang/Object;)V"));
    }
}
