package com.tonic.util;

/**
 * Thrown inside a threaded task when it has been cancelled.
 */
public class TaskCancelledException extends RuntimeException
{
    public TaskCancelledException()
    {
        super("Task cancelled");
    }
}
