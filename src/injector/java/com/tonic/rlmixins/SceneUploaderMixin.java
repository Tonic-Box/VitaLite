package com.tonic.rlmixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.GetFieldInstruction;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.ClassMod;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.util.Code;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.util.Opcode;

import java.util.List;

/**
 * Sizes the GPU plugin's zone buffers by the faces its scene uploader writes, leaving out the hidden tiles and faces it skips, so no buffer keeps an unused tail on the card and in the driver's copy.
 */
@Mixin("net/runelite/client/plugins/gpu/SceneUploader")
public class SceneUploaderMixin
{
    /**
     * Counts each tile's paint and model, and each scenery model, through ZoneFaces.
     *
     * @param uploader the scene uploader class
     */
    @ClassMod
    public static void exactZoneSizes(ClassFile uploader)
    {
        String zone = "net/runelite/client/plugins/gpu/Zone";
        String faces = "com/tonic/services/gpu/ZoneFaces";
        MethodEntry zoneSize = uploader.getMethod("zoneSize", "(L" + zone + ";Lnet/runelite/api/Tile;)V");
        if (zoneSize != null)
        {
            CodeWriter code = new CodeWriter(zoneSize);
            int paint = -1;
            for (int i = 1; i < code.getInstructionList().size() - 1; i++)
            {
                List<Instruction> instructions = code.getInstructionList();
                Instruction insn = instructions.get(i);
                Instruction next = instructions.get(i + 1);
                if (calls(insn, "getSceneTilePaint") && Code.isStore(next, 'a'))
                {
                    paint = Code.local(next);
                }
                else if (paint >= 0 && Code.is(insn, Opcode.ICONST_2) && instructions.get(i - 1) instanceof GetFieldInstruction && ((GetFieldInstruction) instructions.get(i - 1)).getFieldName().equals("sizeO") && Code.is(next, Opcode.IADD))
                {
                    Code.replace(code, insn, CodeBuilder.detached().aload(paint).invokestatic(faces, "paint", "(Lnet/runelite/api/SceneTilePaint;)I"));
                    paint = -1;
                }
                else if (calls(insn, "getFaceX") && Code.is(next, Opcode.ARRAYLENGTH))
                {
                    Code.replace(code, insn, CodeBuilder.detached().invokestatic(faces, "tileModel", "(Lnet/runelite/api/SceneTileModel;)I"));
                    code.removeInstruction(next);
                }
            }
        }
        MethodEntry renderableSize = uploader.getMethod("zoneRenderableSize", "(L" + zone + ";Lnet/runelite/api/Renderable;)V");
        if (renderableSize != null)
        {
            new CodeWriter(renderableSize).replaceBody(CodeBuilder.detached()
                    .aload(2)
                    .invokestatic(faces, "renderable", "(Lnet/runelite/api/Renderable;)J")
                    .lstore(3)
                    .aload(1)
                    .dup()
                    .getfield(zone, "sizeO", "I")
                    .lload(3)
                    .l2i()
                    .iadd()
                    .putfield(zone, "sizeO", "I")
                    .aload(1)
                    .dup()
                    .getfield(zone, "sizeA", "I")
                    .lload(3)
                    .bipush(32)
                    .lushr()
                    .l2i()
                    .iadd()
                    .putfield(zone, "sizeA", "I")
                    .vreturn()
                    .assemble(uploader));
        }
    }

    private static boolean calls(Instruction instruction, String name)
    {
        return instruction instanceof InvokeInsn && ((InvokeInsn) instruction).getMethodName().equals(name);
    }
}
