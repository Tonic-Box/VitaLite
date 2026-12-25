package com.tonic.injector.util;

import com.tonic.yabr.builder.CodeBuilder;

import java.util.function.Consumer;

/**
 * Wraps injected code in a check of a static boolean, so it only runs while that boolean is true.
 */
public final class Gates
{
    private static final String CLOSED = "gateClosed";

    private Gates()
    {
    }

    /**
     * @param gate the gate as "owner/Class.field", or empty for none
     * @param body writes the code to gate
     * @return a snippet running the body while the gate is open
     * @throws IllegalArgumentException if the gate is not "owner/Class.field"
     */
    public static CodeBuilder around(String gate, Consumer<CodeBuilder> body)
    {
        CodeBuilder code = CodeBuilder.detached();
        if (gate.isEmpty())
        {
            body.accept(code);
            return code;
        }
        read(code, gate).ifeq(CLOSED);
        body.accept(code);
        return code.label(CLOSED);
    }

    /**
     * @param code a snippet
     * @param gate the gate as "owner/Class.field"
     * @return the snippet, reading the gate
     * @throws IllegalArgumentException if the gate is not "owner/Class.field"
     */
    public static CodeBuilder read(CodeBuilder code, String gate)
    {
        int dot = gate.lastIndexOf('.');
        if (dot <= 0 || dot == gate.length() - 1)
        {
            throw new IllegalArgumentException("gate must be \"owner/Class.field\": " + gate);
        }
        return code.getstatic(gate.substring(0, dot), gate.substring(dot + 1), "Z");
    }
}
