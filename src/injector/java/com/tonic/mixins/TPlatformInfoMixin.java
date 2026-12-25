package com.tonic.mixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.GetFieldInstruction;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.*;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.ControlFlow;
import com.tonic.yabr.util.Opcode;

import java.util.*;

@Mixin("PlatformInfo")
public class TPlatformInfoMixin
{
    @Inject
    private static Map<Integer,String> fieldNames;

    static
    {
        int index = 0;
        fieldNames = new HashMap<>();
        fieldNames.put(index++, "osType");
        fieldNames.put(index++, "osVersion");
        fieldNames.put(index++, "vendor");
        fieldNames.put(index++, "javaMajor");
        fieldNames.put(index++, "javaMinor");
        fieldNames.put(index++, "javaPatch");
        fieldNames.put(index++, "maxMemory");
        fieldNames.put(index++, "cpuCores");
        fieldNames.put(index++, "systemMemory");
        fieldNames.put(index++, "signers");

        fieldNames.put(index++, "Unknown_3");
        fieldNames.put(index++, "Unknown_4");
        fieldNames.put(index++, "process");
        fieldNames.put(index++, "parentProcess");

        fieldNames.put(index++, "Unknown_7");
        fieldNames.put(index++, "Unknown_8");
        fieldNames.put(index++, "Unknown_9");
        fieldNames.put(index++, "Unknown_10");

        fieldNames.put(index++, "Unknown_11");
        fieldNames.put(index++, "Unknown_12");

        fieldNames.put(index++, "Unknown_13");
        fieldNames.put(index++, "clientName");
        fieldNames.put(index++, "agent");

    }

    @Insert(
            method = "write",
            at = @At(value = AtTarget.RETURN),
            ordinal = -1,
            raw = true
    )
    public static void process(CodeWriter code, Instruction insnTarget)
    {
        try {
            int mapVarIndex = code.getCodeAttribute().getMaxLocals();

            Code.atStart(code, CodeBuilder.detached().new_("java/util/HashMap").dup().invokespecial("java/util/HashMap", "<init>", "()V").astore(mapVarIndex));

            Map<Instruction, FieldInfo> points = new LinkedHashMap<>();
            int fieldIndex = 0;

            for (Instruction insn : ControlFlow.normalize(code)) {
                if (!(insn instanceof GetFieldInstruction) || ((GetFieldInstruction) insn).isStatic())
                    continue;

                GetFieldInstruction fin = (GetFieldInstruction) insn;
                if (!fin.getFieldDescriptor().equals("I") && !fin.getFieldDescriptor().equals("Ljava/lang/String;"))
                    continue;

                Instruction next = code.next(insn);
                Instruction target = insn;
                if (Code.is(next, Opcode.IMUL)) {
                    target = next;
                } else if (Code.is(code.next(next), Opcode.IMUL)) {
                    target = code.next(next);
                }

                String fieldName = fieldNames.get(fieldIndex++);
                if (fieldName == null || fieldName.startsWith("Unknown"))
                    continue;

                points.put(target, new FieldInfo(fieldName, fin.getFieldDescriptor().equals("I")));
            }

            for (var entry : points.entrySet()) {
                CodeBuilder record = CodeBuilder.detached().dup();
                if (entry.getValue().number) {
                    record.invokestatic("java/lang/String", "valueOf", "(I)Ljava/lang/String;");
                }
                record.aload(mapVarIndex)
                        .swap()
                        .ldc(entry.getValue().name)
                        .swap()
                        .invokevirtual("java/util/HashMap", "put", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;")
                        .pop();
                Code.after(code, entry.getKey(), record);
            }

            Code.before(code, insnTarget, CodeBuilder.detached().aload(mapVarIndex).invokestatic("com/tonic/model/PlatformInfoData", "post", "(Ljava/util/Map;)V"));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static class FieldInfo
    {
        final String name;
        final boolean number;

        FieldInfo(String name, boolean number)
        {
            this.name = name;
            this.number = number;
        }
    }
}
