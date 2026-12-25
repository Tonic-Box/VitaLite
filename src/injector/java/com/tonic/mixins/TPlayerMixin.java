package com.tonic.mixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.ClassMod;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;

import java.util.List;

/**
 * Makes a player whose name is not decoded yet, such as one reported dead in the same update that brings their
 * appearance, answer false to the friend, friends chat and clan checks instead of throwing.
 */
@Mixin("Player")
public class TPlayerMixin
{
    @ClassMod
    public static void guardUnnamed(ClassFile player)
    {
        for (MethodEntry method : List.copyOf(player.getMethods()))
        {
            boolean check = method.getName().equals("isFriend") || method.getName().equals("isFriendsChatMember") || method.getName().equals("isClanMember");
            if (!check || !method.getDesc().equals("()Z"))
            {
                continue;
            }
            Code.atStart(new CodeWriter(method), CodeBuilder.detached().aload(0).invokevirtual(player.getClassName(), "getName", "()Ljava/lang/String;").ifnonnull("named").iconst(0).ireturn().label("named"));
        }
    }
}