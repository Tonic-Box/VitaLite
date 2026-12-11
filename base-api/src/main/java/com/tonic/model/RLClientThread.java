package com.tonic.model;

import com.tonic.util.ReflectBuilder;
import java.lang.reflect.InvocationTargetException;

public class RLClientThread {
    private final Class<?> main;
    private Object clientThread;

    public RLClientThread(Class<?> main)
    {
        this.main = main;
    }

    public void invokeAtTickEnd(Runnable r)
    {
        invoke(r, "invokeAtTickEnd");
    }

    public void invokeLater(Runnable runnable)
    {
        invoke(runnable, "invokeLater");
    }

    public void invoke(Runnable runnable)
    {
        invoke(runnable, "invoke");
    }

    private void invoke(Runnable runnable, String method)
    {
        if (clientThread == null)
        {
            clientThread = getClientThread();
        }

        try
        {
            clientThread.getClass().getMethod(method, Runnable.class).invoke(clientThread, runnable);
        }
        catch (InvocationTargetException e)
        {
            System.out.println("Failed to " + method + " runnable on ClientThread: " + e.getMessage());
        }
        catch (ReflectiveOperationException e)
        {
            throw new IllegalStateException("Failed to " + method + " runnable on ClientThread", e);
        }
    }

    private Object getClientThread()
    {
        try
        {
            return ReflectBuilder.runelite()
                    .staticField("rlInstance")
                    .field("clientUI")
                    .field("clientThreadProvider")
                    .method("get", null, null)
                    .get();
        }
        catch (Exception e) {
            throw new RuntimeException("Failed to get ClientThread", e);
        }
    }
}
