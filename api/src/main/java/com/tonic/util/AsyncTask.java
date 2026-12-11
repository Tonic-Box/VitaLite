package com.tonic.util;

import com.tonic.Logger;
import com.tonic.api.threaded.Delays;
import lombok.Getter;
import lombok.NonNull;
import lombok.Setter;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A class representing a AsyncTask that can be cancelled.
 * The AsyncTask is created from a given Runnable
 */
public class AsyncTask implements Runnable {
    private static volatile boolean canceled = false;
    private static volatile AsyncTask live = null;
    private static final ThreadLocal<AsyncTask> CURRENT = new ThreadLocal<>();
    private final Runnable runnable;
    private volatile boolean taskCanceled = false;
    @Setter
    @Getter
    private boolean shouldYield = false;
    private boolean inYield = false;
    @Getter
    private final AtomicBoolean await = new AtomicBoolean(false);
    @Setter
    private Runnable interruptingChild;
    @Getter
    private long threadId = 0L;

    public AsyncTask(@NonNull Runnable runnable) {
        super();
        this.runnable = runnable;
    }

    public static boolean _isCancelled()
    {
        AsyncTask task = CURRENT.get();
        return canceled || (task != null && task.taskCanceled);
    }

    public boolean isCancelled()
    {
        return canceled || taskCanceled;
    }

    public static void _cancel()
    {
        canceled = true;
    }

    public void cancel()
    {
        taskCanceled = true;
    }

    public static void dispose()
    {
        canceled = false;
        live = null;
    }

    public void yieldTo(Runnable task)
    {
        this.interruptingChild = task;
        this.shouldYield = true;
    }

    public static void _yieldTo(Runnable task) {
        if(live == null)
            return;
        live.setInterruptingChild(task);
        live.setShouldYield(true);
    }

    public static void checkYieldStatus()
    {
        if(live == null)
        {
            return;
        }

        if(live.await.get())
        {
            while (live.await.get())
            {
                Delays.wait(100);
            }
        }

        if(!live.inYield && live.shouldYield)
        {
            live.inYield = true;
            if(live.interruptingChild != null)
            {
                live.interruptingChild.run();
                live.interruptingChild = null;
            }
            live.shouldYield = false;
            live.inYield = false;
        }
    }

    public static boolean checkYield()
    {
        if(live == null)
        {
            return false;
        }
        return live.inYield;
    }

    public void await()
    {
        await.set(true);
    }

    public static void _await()
    {
        if(live == null)
        {
            return;
        }
        live.await.set(true);
    }

    public void resume()
    {
        await.set(false);
    }

    public static void _resume()
    {
        if(live == null)
        {
            return;
        }
        live.await.set(false);
    }

    @Override
    public void run() {
        threadId = Thread.currentThread().getId();
        live = this;
        CURRENT.set(this);
        if(runnable == null)
            return;
        try {
            runnable.run();
        }
        catch (RuntimeException e)
        {
            throw e;
        }
        catch (Exception e) {
            Logger.error(e);
        }
        finally {
            CURRENT.remove();
            live = null;
            canceled = false;
        }
    }
}