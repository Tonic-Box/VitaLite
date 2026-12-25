package com.tonic.injector.util;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.TypeDescriptor;
import com.tonic.yabr.util.Opcode;

import java.util.List;

/**
 * Makes a method return when it reads the local player and there is none.
 */
public final class LocalPlayerGuard
{
    private static final String CLIENT = "net/runelite/api/Client";
    private static final String GET_LOCAL_PLAYER = "getLocalPlayer";
    private static final String PRESENT = "present";

    private LocalPlayerGuard()
    {
    }

    /**
     * Returns the method's zero, false or null after every read of the local player that yields null.
     *
     * @param code the method's code
     */
    public static void returnWhenMissing(CodeWriter code)
    {
        MethodEntry method = code.getMethodEntry();
        String where = "local player guard in " + method.getName() + method.getDesc();
        TypeDescriptor returned = method.getTypeDescriptor().getReturnType();
        List<Instruction> instructions = code.getInstructionList();
        int guarded = 0;
        int monitors = 0;
        for (Instruction instruction : instructions)
        {
            if (Code.is(instruction, Opcode.MONITORENTER))
            {
                monitors++;
            }
            else if (Code.is(instruction, Opcode.MONITOREXIT))
            {
                monitors--;
            }
            if (!Code.calls(instruction, CLIENT, GET_LOCAL_PLAYER))
            {
                continue;
            }
            if (!InjectionFailures.require(monitors <= 0, where + ": a read inside a synchronized block, where returning would skip its monitor exit"))
            {
                continue;
            }
            guarded++;
            Code.after(code, instruction, CodeBuilder.detached().dup().ifnonnull(PRESENT).pop().pushDefault(returned).return_(returned).label(PRESENT));
        }
        InjectionFailures.require(guarded > 0, where + ": no read of the local player found");
    }
}
