package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.At;
import com.tonic.injector.annotations.AtTarget;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.type.AccessFlags;

import java.util.ArrayList;

@Mixin("net/runelite/client/RuneLite")
public class RuneLiteMixin {
    @Insert(
            method = "main",
            at = @At(
                    value = AtTarget.CHECKCAST,
                    owner = "net/runelite/client/RuneLite"
            ),
            raw = true
    )
    public static void main(ClassFile classFile, CodeWriter code, Instruction insertionPoint) {
        classFile.createNewField(AccessFlags.ACC_PUBLIC | AccessFlags.ACC_STATIC, "rlInstance", "Lnet/runelite/client/RuneLite;", new ArrayList<>());

        Code.after(code, insertionPoint, CodeBuilder.detached()
                .dup()
                .putstatic("net/runelite/client/RuneLite", "rlInstance", "Lnet/runelite/client/RuneLite;"));
    }
}
