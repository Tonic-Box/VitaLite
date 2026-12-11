package com.tonic.model;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Adds and removes RuneLite's sidebar tabs and title bar buttons through its ClientToolbar, which puts each on the Swing thread itself.
 */
public class RLClientUI
{
    private static final String TOOLBAR = "net.runelite.client.ui.ClientToolbar";
    private static final String NAVIGATION_BUTTON = "net.runelite.client.ui.NavigationButton";

    private final Object toolbar;
    private final Method addNavigation;
    private final Method removeNavigation;

    RLClientUI(Class<?> main, Guice injector) throws ClassNotFoundException, NoSuchMethodException
    {
        ClassLoader loader = main.getClassLoader();
        Class<?> toolbarClass = loader.loadClass(TOOLBAR);
        Class<?> buttonClass = loader.loadClass(NAVIGATION_BUTTON);
        this.toolbar = injector.getInjector().getInstance(toolbarClass);
        this.addNavigation = toolbarClass.getMethod("addNavigation", buttonClass);
        this.removeNavigation = toolbarClass.getMethod("removeNavigation", buttonClass);
    }

    /**
     * Removes a button from the sidebar or the title bar.
     * @param button the RuneLite NavigationButton
     */
    public void removeNavigation(final Object button)
    {
        call(removeNavigation, button);
    }

    /**
     * Adds a button to the sidebar when it has a panel, or else to the title bar.
     * @param button the RuneLite NavigationButton
     */
    public void addNavigation(final Object button)
    {
        call(addNavigation, button);
    }

    private void call(Method method, Object button)
    {
        try
        {
            method.invoke(toolbar, button);
        }
        catch (IllegalAccessException e)
        {
            throw new IllegalStateException(e);
        }
        catch (InvocationTargetException e)
        {
            throw new IllegalStateException(e.getCause());
        }
    }
}
