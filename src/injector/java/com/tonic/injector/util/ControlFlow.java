package com.tonic.injector.util;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.GotoInstruction;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.LookupSwitchInstruction;
import com.tonic.yabr.analysis.instruction.TableSwitchInstruction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Orders the instructions of a method the way execution reaches them.
 */
public final class ControlFlow
{
    private ControlFlow()
    {
    }

    /**
     * @param code a method's code
     * @return its reachable instructions depth first from the start, following fall-through before jumps
     */
    public static List<Instruction> normalize(CodeWriter code)
    {
        List<Instruction> instructions = code.getInstructionList();
        Map<Instruction, List<Instruction>> targets = code.getBranchTargets();
        Map<Instruction, Integer> positions = new IdentityHashMap<>();
        for (int i = 0; i < instructions.size(); i++)
        {
            positions.put(instructions.get(i), i);
        }
        List<Instruction> order = new ArrayList<>();
        Set<Instruction> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Instruction> pending = new ArrayDeque<>();
        pending.push(instructions.get(0));
        while (!pending.isEmpty())
        {
            Instruction current = pending.pop();
            if (!visited.add(current))
            {
                continue;
            }
            order.add(current);
            List<Instruction> jumps = targets.get(current);
            if (jumps != null)
            {
                for (int i = jumps.size() - 1; i >= 0; i--)
                {
                    pending.push(jumps.get(i));
                }
            }
            int next = positions.get(current) + 1;
            if (fallsThrough(current, jumps != null) && next < instructions.size())
            {
                pending.push(instructions.get(next));
            }
        }
        return order;
    }

    private static boolean fallsThrough(Instruction instruction, boolean jumps)
    {
        boolean unconditional = instruction instanceof GotoInstruction || instruction instanceof TableSwitchInstruction || instruction instanceof LookupSwitchInstruction;
        return jumps ? !unconditional : !Code.exits(instruction);
    }
}
