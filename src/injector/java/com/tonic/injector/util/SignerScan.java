package com.tonic.injector.util;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.GetFieldInstruction;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeVirtualInstruction;
import com.tonic.model.Libs;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.type.TypeDescriptor;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds the classes whose signers the client checks, which have to stay unpatched in their signed jars.
 */
public final class SignerScan
{
    private SignerScan()
    {
    }

    /**
     * @param libs the RuneLite artifacts
     * @return the names of the classes whose signers are checked
     * @throws IOException if a class cannot be parsed
     */
    public static Set<String> scan(Libs libs) throws IOException
    {
        Set<String> signed = new HashSet<>();
        signed.add("net.runelite.api.hooks.Callbacks");
        signed.add("net.runelite.client.callback.Hooks");
        scan(libs.getRunelite().classes.values(), signed);
        scan(libs.getGamepack().classes.values(), signed);
        scan(libs.getOther().classes.values(), signed);
        return signed;
    }

    private static void scan(Collection<byte[]> classes, Set<String> signed) throws IOException
    {
        for (byte[] bytes : classes)
        {
            for (CodeWriter code : Code.bodies(new ClassFile(new ByteArrayInputStream(bytes))))
            {
                scan(code.getInstructionList(), signed);
            }
        }
    }

    private static void scan(List<Instruction> instructions, Set<String> signed)
    {
        for (int i = 2; i < instructions.size(); i++)
        {
            if (!(instructions.get(i) instanceof InvokeVirtualInstruction) || !(instructions.get(i - 2) instanceof GetFieldInstruction))
            {
                continue;
            }
            InvokeVirtualInstruction call = (InvokeVirtualInstruction) instructions.get(i);
            if (call.getOwnerClass().equals("java/lang/Class") && call.getMethodName().equals("getSigners"))
            {
                signed.add(TypeDescriptor.parse(((GetFieldInstruction) instructions.get(i - 2)).getFieldDescriptor()).getClassName());
            }
        }
    }
}
