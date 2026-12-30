package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.*;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Code;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;

import java.util.ArrayList;
import java.util.List;

@Mixin("net/runelite/client/RuneLiteModule")
public class RuneLiteModuleMixin
{
    private static final String T_CLIENT = "com/tonic/api/TClient";

    @ClassMod
    public static void init(ClassFile module)
    {
        provide(module, "provideTClient", T_CLIENT, CodeBuilder.detached().aload(1).checkcast(T_CLIENT).areturn());
        provide(module, "provideTPacketWriter", "com/tonic/api/TPacketWriter", CodeBuilder.detached().aload(1).checkcast(T_CLIENT).invokeinterface(T_CLIENT, "getPacketWriter", "()Lcom/tonic/api/TPacketWriter;").areturn());
    }

    private static void provide(ClassFile module, String name, String type, CodeBuilder body)
    {
        MethodEntry provider = Code.define(module, AccessFlags.ACC_PUBLIC, name, "(Lnet/runelite/api/Client;)L" + type + ";", body);
        Annotations.mark(provider, "Lcom/google/inject/Provides;", "Ljavax/inject/Singleton;");
    }

    @Insert(
            method = "configure",
            raw = true
    )
    public static void configure(CodeWriter code)
    {
        List<Instruction> instructions = code.getInstructionList();
        for (int i = 1; i < instructions.size() - 2; i++)
        {
            if ("net/runelite/client/account/SessionManager".equals(Code.classConstant(instructions.get(i))))
            {
                code.removeInstructions(new ArrayList<>(instructions.subList(i - 1, i + 3)));
                return;
            }
        }
    }

    @MethodOverride("provideTelemetry")
    public Object provideTelemetry() {
        return null;
    }
}
