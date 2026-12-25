package com.tonic.mixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.analysis.instruction.InvokeSpecialInstruction;
import com.tonic.api.TPlayerComposition;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.Inject;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.util.MappingProvider;
import com.tonic.yabr.util.Opcode;
import net.runelite.api.ModelData;
import net.runelite.api.PlayerComposition;

import java.util.Arrays;
import java.util.List;

/**
 * Records where each equipment slot's faces start as the player's model is merged from its parts, a kit or a worn
 * item for each slot in slot order, so a slot's faces can be told apart in the model drawn.
 */
@Mixin("PlayerComposition")
public abstract class TPlayerCompositionMixin implements TPlayerComposition
{
    private static final int SLOTS = 12;

    @Inject
    private int[] partSlots;
    @Inject
    private int partCount;
    @Inject
    private int[] slotFaces;
    @Inject
    private int[] slotFacesEquipment;

    @Insert(method = "buildModelData", raw = true)
    public static void buildModelDataHook(CodeWriter code)
    {
        String owner = MappingProvider.getClass("PlayerComposition").getObfuscatedName();
        List<Instruction> instructions = code.getInstructionList();
        int partsLocal = -1;
        int slotLocal = -1;
        Instruction merge = null;
        for (int i = 0; i < instructions.size(); i++)
        {
            Instruction insn = instructions.get(i);
            if (Code.is(insn, Opcode.ANEWARRAY) && partsLocal == -1 && Code.isStore(instructions.get(i + 1), 'a'))
            {
                partsLocal = Code.local(instructions.get(i + 1));
            }
            else if (Code.is(insn, Opcode.IALOAD) && slotLocal == -1 && Code.isLoad(instructions.get(i - 1), 'i') && Code.isLoad(instructions.get(i - 2), 'a') && Code.local(instructions.get(i - 2)) == 1)
            {
                slotLocal = Code.local(instructions.get(i - 1));
            }
            else if (insn instanceof InvokeSpecialInstruction && ((InvokeInsn) insn).getMethodName().equals("<init>") && ((InvokeInsn) insn).getMethodDescriptor().startsWith("([L"))
            {
                merge = insn;
            }
        }
        if (partsLocal == -1 || slotLocal == -1 || merge == null)
        {
            InjectionFailures.record("TPlayerCompositionMixin: buildModelData did not match, slot faces stay unknown");
            return;
        }
        for (Instruction insn : instructions)
        {
            if (Code.is(insn, Opcode.AASTORE))
            {
                Code.after(code, insn, CodeBuilder.detached().aload(0).iload(slotLocal).invokevirtual(owner, "partAdded", "(I)V"));
            }
        }
        Code.before(code, merge, CodeBuilder.detached().aload(0).aload(partsLocal).aload(1).invokevirtual(owner, "partsMerging", "([Ljava/lang/Object;[I)V"));
        Code.atStart(code, CodeBuilder.detached().aload(0).invokevirtual(owner, "partsStarting", "()V"));
    }

    @Inject
    public void partsStarting()
    {
        if (partSlots == null)
        {
            partSlots = new int[SLOTS];
        }
        partCount = 0;
    }

    @Inject
    public void partAdded(int slot)
    {
        if (partCount < partSlots.length)
        {
            partSlots[partCount] = slot;
        }
        partCount++;
    }

    @Inject
    public void partsMerging(Object[] parts, int[] equipment)
    {
        if (partCount > SLOTS)
        {
            slotFaces = null;
            return;
        }
        int[] starts = new int[SLOTS + 1];
        int faces = 0;
        int part = 0;
        for (int slot = 0; slot < SLOTS; slot++)
        {
            starts[slot] = faces;
            while (part < partCount && partSlots[part] == slot)
            {
                faces += ((ModelData) parts[part]).getFaceCount();
                part++;
            }
        }
        starts[SLOTS] = faces;
        slotFaces = starts;
        slotFacesEquipment = equipment.clone();
    }

    @Inject
    @Override
    public int[] getSlotFaces()
    {
        return slotFaces != null && Arrays.equals(slotFacesEquipment, ((PlayerComposition) this).getEquipmentIds()) ? slotFaces.clone() : null;
    }
}
