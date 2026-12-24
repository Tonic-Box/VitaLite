package com.tonic.injector.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects method calls after specified instruction patterns.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Insert {
    /**
     * Target method name to inject into.
     * @return method name
     */
    String method();

    String desc() default "";
    
    /**
     * Instruction pattern to match for injection; a raw hook that edits the whole method leaves it unset.
     * @return pattern specification
     */
    At at() default @At(AtTarget.NONE);
    
    /**
     * Whether to inject after all matches or just first.
     * @return true for all matches, false for first only
     */
    boolean all() default false;
    
    /**
     * Which match to target when all=false (0-based index).
     * @return match index, -1 for last match; left unset it is the first, with a warning when there are several
     */
    int ordinal() default Integer.MIN_VALUE;
    
    /**
     * Optional slice to limit search area.
     * @return slice specification
     */
    Slice slice() default @Slice;

    /**
     * Whether the hook edits the code itself instead of being called: a static method taking (CodeWriter, Instruction) or (ClassFile, CodeWriter, Instruction), run at injection time for each match, or with at unset taking (CodeWriter) or (ClassFile, CodeWriter) and run once.
     * @return true for raw mode
     */
    boolean raw() default false;

    /**
     * How many instructions the pattern must match, or -1 for any number; a different count fails the injector run.
     * @return expected match count
     */
    int expectedMatches() default -1;

    /**
     * A static boolean field, as "owner/Class.field", that must be true for the inserted call to run, or empty for none.
     * @return gate field
     */
    String gate() default "";

    /**
     * The target parameter, by 0-based index, that the hook's return value is stored into, or -1 to discard it.
     * @return parameter index
     */
    int storeIntoParameter() default -1;
}