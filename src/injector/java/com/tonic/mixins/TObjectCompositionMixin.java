package com.tonic.mixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.TableSwitchInstruction;
import com.tonic.api.TBuffer;
import com.tonic.api.TObjectComposition;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Inject;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.util.MappingProvider;

import java.util.List;

/**
 * Keeps what the client reads from an object definition and does not hold on to: the approach-side mask (opcode 69), and the interact type (opcodes 17 and 27, default 2) and hollow flag (opcode 74) that decide whether it collides
 */
@Mixin("ObjectComposition")
public abstract class TObjectCompositionMixin implements TObjectComposition
{
    private static final int OPCODE_NOT_SOLID = 17;
    private static final int OPCODE_SOLID_ONE = 27;
    private static final int OPCODE_ACCESS_FLAGS = 69;
    private static final int OPCODE_HOLLOW = 74;

    @Inject
    private int blockAccessFlags;

    @Inject
    private int decodedInteractType;

    @Inject
    private boolean hollow;

    /**
     * Inserts a call at the decoder's cases for opcodes 17, 27, 69 and 74, before each runs
     * @param code the code of the definition's decoding constructor
     */
    @Insert(method = "<init>", raw = true)
    public static void decodeHook(CodeWriter code)
    {
        String owner = MappingProvider.getClass("ObjectComposition").getObfuscatedName();
        List<Instruction> instructions = code.getInstructionList();
        for (int i = 0; i < instructions.size(); i++)
        {
            if (!(instructions.get(i) instanceof TableSwitchInstruction))
                continue;

            TableSwitchInstruction opcodeSwitch = (TableSwitchInstruction) instructions.get(i);
            if (opcodeSwitch.getLow() > OPCODE_NOT_SOLID || opcodeSwitch.getHigh() < OPCODE_HOLLOW)
                continue;

            insertAt(code, i, OPCODE_ACCESS_FLAGS, CodeBuilder.detached().aload(0).aload(1).invokevirtual(owner, "decodeNext", "(Lcom/tonic/api/TBuffer;)V"));
            insertAt(code, i, OPCODE_NOT_SOLID, CodeBuilder.detached().aload(0).invokevirtual(owner, "decodeNotSolid", "()V"));
            insertAt(code, i, OPCODE_SOLID_ONE, CodeBuilder.detached().aload(0).invokevirtual(owner, "decodeSolidOne", "()V"));
            insertAt(code, i, OPCODE_HOLLOW, CodeBuilder.detached().aload(0).invokevirtual(owner, "decodeHollow", "()V"));
            return;
        }
        InjectionFailures.require(false, "ObjectComposition decoder: no opcode switch covering " + OPCODE_NOT_SOLID + ".." + OPCODE_HOLLOW);
    }

    private static void insertAt(CodeWriter code, int switchIndex, int opcode, CodeBuilder snippet)
    {
        TableSwitchInstruction opcodeSwitch = (TableSwitchInstruction) code.getInstructionList().get(switchIndex);
        List<Instruction> targets = code.getBranchTargets().get(opcodeSwitch);
        Instruction target = targets.get(1 + opcode - opcodeSwitch.getLow());
        long shared = targets.stream().filter(other -> other == target).count();
        if (!InjectionFailures.require(shared == 1, "ObjectComposition decoder: opcode " + opcode + " has no case of its own"))
            return;

        Code.before(code, target, snippet);
    }

    /**
     * Stores the opcode 69 byte the buffer is about to read
     * @param buffer the definition buffer, positioned at the byte
     */
    @Inject
    public void decodeNext(TBuffer buffer)
    {
        blockAccessFlags = buffer.getArray()[buffer.getOffset()] & 0xFF;
    }

    /**
     * Notes opcode 17, which gives the definition interact type 0
     */
    @Inject
    public void decodeNotSolid()
    {
        decodedInteractType = 1;
    }

    /**
     * Notes opcode 27, which gives the definition interact type 1
     */
    @Inject
    public void decodeSolidOne()
    {
        decodedInteractType = 2;
    }

    /**
     * Notes opcode 74, which makes the definition hollow
     */
    @Inject
    public void decodeHollow()
    {
        hollow = true;
    }

    @Override
    public int getBlockAccessFlags()
    {
        return blockAccessFlags;
    }

    @Override
    public int getInteractType()
    {
        if (hollow)
            return 0;
        return decodedInteractType == 0 ? 2 : decodedInteractType - 1;
    }
}
