package com.tonic.mixins;

import com.tonic.Static;
import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.GetFieldInstruction;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.api.TClient;
import com.tonic.api.TPacketBuffer;
import com.tonic.api.TPacketWriter;
import com.tonic.api.TServerPacket;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.events.PacketReceived;
import com.tonic.injector.annotations.*;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.model.ui.VitaLiteOptionsPanel;
import com.tonic.util.MappingProvider;
import com.tonic.yabr.util.Opcode;
import com.tonic.util.dto.JClass;
import com.tonic.util.dto.JField;

import java.util.List;
@Mixin("Client")
public class TServerPacketLoggerMixin
{
    @Insert(
            method = "processServerPacket",
            raw = true
    )
    public static void process(CodeWriter code)
    {
        JClass clazz = MappingProvider.getClass("PacketWriter");
        if(!InjectionFailures.require(clazz != null, "TServerPacketLoggerMixin: PacketWriter is not mapped"))
            return;
        JField field = MappingProvider.getField(clazz, "serverPacket");
        List<Instruction> instructions = code.getInstructionList();
        Instruction target = null;
        for(int i = 0; i < instructions.size() - 2; i++)
        {
            if(!(instructions.get(i) instanceof GetFieldInstruction))
                continue;
            GetFieldInstruction read = (GetFieldInstruction) instructions.get(i);
            if(read.isStatic() || !read.getFieldName().equals(field.getObfuscatedName()) || !read.getOwnerClass().equals(clazz.getObfuscatedName()))
                continue;
            if(!Code.is(instructions.get(i + 1), Opcode.GETSTATIC) || !Code.is(instructions.get(i + 2), Opcode.IF_ACMPNE))
                continue;
            target = read;
            break;
        }

        if(!InjectionFailures.require(target != null, "TServerPacketLoggerMixin: the server packet check was not found in processServerPacket"))
            return;

        Code.before(code, target, CodeBuilder.detached().invokestatic("client", "process", "()V"));
    }

    @Inject
    public static void process()
    {
        TClient client = Static.getClient();
        TPacketWriter writer = client.getPacketWriter();
        TServerPacket packet = writer.getServerPacket();
        TPacketBuffer buffer = writer.getServerPacketBuffer();
        byte[] bytes = new byte[writer.getServerPacketLength()];
        System.arraycopy(buffer.getArray(), 0, bytes, 0, writer.getServerPacketLength());
        int id = packet.getId();
        int length = writer.getServerPacketLength();
        PacketReceived packetReceived = PacketReceived.of(id, length, bytes);
        Static.post(packetReceived);
        VitaLiteOptionsPanel.getInstance().onPacketReceived(packetReceived);
    }
}
