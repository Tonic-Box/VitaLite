package com.tonic.services.streamer;

import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.NavigationButton;

import javax.inject.Provider;
import javax.swing.JComponent;
import java.awt.Graphics;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * RuneLite's sidebar as the streamer mirror reads it: the strip its tabs are painted on, the tabs on it and in its overflow menu in the order shown, which tab is open, hovered or dragged, and its title bar buttons. RuneLite keeps all of these private, so they are reached by reflection. Runs on the event dispatch thread only.
 */
final class RealSidebar
{
    private static final String SIDEBAR = "net.runelite.client.ui.Sidebar";

    private static Reflected reflected;

    private final JComponent sidebar;
    private final JComponent toolbar;

    private RealSidebar(JComponent sidebar, JComponent toolbar)
    {
        this.sidebar = sidebar;
        this.toolbar = toolbar;
    }

    /**
     * @param clientUI RuneLite's window
     * @return its sidebar
     */
    static RealSidebar of(ClientUI clientUI)
    {
        Reflected found = reflected();
        return new RealSidebar((JComponent) provided(found.sidebarProvider, clientUI), (JComponent) provided(found.toolbarProvider, clientUI));
    }

    /**
     * Puts the stock tabs ahead of the others on the strip and in the overflow menu, keeping each group in RuneLite's order, without touching the order RuneLite saves. Called each time RuneLite lays its tabs out while streamer mode is on.
     *
     * @param sidebar RuneLite's sidebar
     */
    static void putStockFirst(Object sidebar)
    {
        Reflected found = reflected();
        for (Field container : new Field[]{found.strip, found.overflow})
        {
            Object tabContainer = get(container, sidebar);
            List<Object> tabs = found.tabs(tabContainer);
            List<Object> ordered = new ArrayList<>(tabs.size());
            for (Object tab : tabs)
            {
                if (StockContent.isStock(found.button(tab)))
                {
                    ordered.add(tab);
                }
            }
            for (Object tab : tabs)
            {
                if (!StockContent.isStock(found.button(tab)))
                {
                    ordered.add(tab);
                }
            }
            if (ordered.equals(tabs))
            {
                continue;
            }
            tabs.clear();
            tabs.addAll(ordered);
            for (int index = 0; index < tabs.size(); index++)
            {
                setInt(found.index, tabs.get(index), index);
            }
            ((JComponent) tabContainer).revalidate();
            ((JComponent) tabContainer).repaint();
        }
    }

    /**
     * @return the sidebar itself
     */
    JComponent component()
    {
        return sidebar;
    }

    /**
     * @return the title bar button panel, which sits at the foot of the strip when RuneLite's own title bar is off
     */
    JComponent toolbar()
    {
        return toolbar;
    }

    /**
     * @return the strip the tabs are painted on
     */
    JComponent strip()
    {
        return (JComponent) get(reflected().strip, sidebar);
    }

    /**
     * @return the box at the foot of the strip that shows the open tab when it is in the overflow menu
     */
    JComponent overflowActive()
    {
        return (JComponent) get(reflected().overflowActive, sidebar);
    }

    /**
     * @return the tabs on the strip and then those in the overflow menu, as RuneLite shows them
     */
    List<NavigationButton> tabs()
    {
        Reflected found = reflected();
        List<NavigationButton> buttons = new ArrayList<>();
        for (Field container : new Field[]{found.strip, found.overflow})
        {
            for (Object tab : found.tabs(get(container, sidebar)))
            {
                buttons.add(found.button(tab));
            }
        }
        return buttons;
    }

    /**
     * @return the open tab, or null when no panel is open
     */
    NavigationButton selected()
    {
        Object tab = get(reflected().selected, sidebar);
        return tab == null ? null : reflected().button(tab);
    }

    /**
     * Lays RuneLite's tabs out again from the order it saves, which the streamer hook then puts the stock tabs first in while streamer mode is on.
     */
    void reassign()
    {
        invoke(reflected().reassign, sidebar);
    }

    /**
     * Paints the strip's own face, its tabs and background, without the components at its foot.
     *
     * @param graphics where to paint it, with the strip's origin at 0, 0
     */
    void paintStrip(Graphics graphics)
    {
        invoke(reflected().paintComponent, strip(), graphics);
    }

    /**
     * Makes the sidebar paint as stock RuneLite would: only the tabs a test keeps, with a given tab open, and hover or a drag shown only on kept tabs. Changes only what the painting reads, nothing laid out, and must be undone before anything else runs on the event dispatch thread.
     *
     * @param kept which tabs to show
     * @param shown the tab to show open, or null for none
     * @return what puts everything back
     */
    Runnable showOnly(Predicate<NavigationButton> kept, NavigationButton shown)
    {
        Reflected found = reflected();
        List<Runnable> restore = new ArrayList<>();
        try
        {
            Object shownTab = null;
            for (Field container : new Field[]{found.strip, found.overflow})
            {
                List<Object> tabs = found.tabs(get(container, sidebar));
                List<Object> real = new ArrayList<>(tabs);
                List<Object> stock = new ArrayList<>();
                for (Object tab : real)
                {
                    NavigationButton button = found.button(tab);
                    if (kept.test(button))
                    {
                        stock.add(tab);
                    }
                    if (button == shown)
                    {
                        shownTab = tab;
                    }
                }
                tabs.clear();
                tabs.addAll(stock);
                restore.add(() ->
                {
                    tabs.clear();
                    tabs.addAll(real);
                });
            }

            List<Object> active = found.tabs(get(found.overflowActive, sidebar));
            List<Object> realActive = new ArrayList<>(active);
            boolean shownInOverflow = shownTab != null && found.tabs(get(found.overflow, sidebar)).contains(shownTab);
            for (int index = 0; index < active.size(); index++)
            {
                active.set(index, shownInOverflow ? shownTab : null);
            }
            restore.add(() ->
            {
                active.clear();
                active.addAll(realActive);
            });

            swap(found.selected, shownTab, restore);
            Object hovered = get(found.hovered, sidebar);
            if (hovered != null && !kept.test(found.button(hovered)))
            {
                swap(found.hovered, null, restore);
            }
            Object dragged = get(found.dragged, sidebar);
            if (dragged != null && !kept.test(found.button(dragged)))
            {
                swap(found.dragged, null, restore);
            }
        }
        catch (RuntimeException e)
        {
            undo(restore);
            throw e;
        }
        return () -> undo(restore);
    }

    private void swap(Field field, Object value, List<Runnable> restore)
    {
        Object real = get(field, sidebar);
        set(field, sidebar, value);
        restore.add(() -> set(field, sidebar, real));
    }

    private static void undo(List<Runnable> restore)
    {
        for (int index = restore.size() - 1; index >= 0; index--)
        {
            restore.get(index).run();
        }
    }

    private static Object provided(Field provider, ClientUI clientUI)
    {
        return ((Provider<?>) get(provider, clientUI)).get();
    }

    private static Reflected reflected()
    {
        if (reflected == null)
        {
            reflected = new Reflected();
        }
        return reflected;
    }

    private static Object get(Field field, Object owner)
    {
        try
        {
            return field.get(owner);
        }
        catch (IllegalAccessException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static void set(Field field, Object owner, Object value)
    {
        try
        {
            field.set(owner, value);
        }
        catch (IllegalAccessException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static void setInt(Field field, Object owner, int value)
    {
        try
        {
            field.setInt(owner, value);
        }
        catch (IllegalAccessException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static Object invoke(Method method, Object owner, Object... arguments)
    {
        try
        {
            return method.invoke(owner, arguments);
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

    /**
     * The private members of RuneLite's sidebar and of its tabs, looked up once.
     */
    private static final class Reflected
    {
        private final Field sidebarProvider;
        private final Field toolbarProvider;
        private final Field strip;
        private final Field overflow;
        private final Field overflowActive;
        private final Field selected;
        private final Field hovered;
        private final Field dragged;
        private final Method reassign;
        private final Method paintComponent;
        private final Field tabs;
        private final Field button;
        private final Field index;

        private Reflected()
        {
            try
            {
                ClassLoader loader = ClientUI.class.getClassLoader();
                Class<?> sidebar = Class.forName(SIDEBAR, false, loader);
                Class<?> container = Class.forName(SIDEBAR + "$TabButtonContainer", false, loader);
                Class<?> tab = Class.forName(SIDEBAR + "$TabButton", false, loader);
                sidebarProvider = Members.field(ClientUI.class, "sidebar");
                toolbarProvider = Members.field(ClientUI.class, "toolbarPanel");
                strip = Members.field(sidebar, "sidebarButtons");
                overflow = Members.field(sidebar, "overflowButtons");
                overflowActive = Members.field(sidebar, "overflowActive");
                selected = Members.field(sidebar, "selectedTab");
                hovered = Members.field(sidebar, "hoveredTab");
                dragged = Members.field(sidebar, "draggedTab");
                reassign = Members.method(sidebar, "reassignButtons");
                paintComponent = Members.method(container, "paintComponent", Graphics.class);
                tabs = Members.field(container, "buttons");
                button = Members.field(tab, "navBtn");
                index = Members.field(tab, "idx");
            }
            catch (ReflectiveOperationException e)
            {
                throw new IllegalStateException("RuneLite's sidebar no longer has a member the streamer mirror reads: " + e);
            }
        }

        @SuppressWarnings("unchecked")
        private List<Object> tabs(Object container)
        {
            return (List<Object>) get(tabs, container);
        }

        private NavigationButton button(Object tab)
        {
            return (NavigationButton) get(button, tab);
        }
    }
}
