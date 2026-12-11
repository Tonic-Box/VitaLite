package com.tonic.services.streamer;

import com.tonic.Logger;
import com.tonic.Static;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.NavigationButton;

import javax.swing.JComponent;
import java.awt.Component;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

/**
 * Orders RuneLite's sidebar tabs with the stock ones first, its title bar buttons with the stock ones last, and its plugin list with the stock rows first, while streamer mode is on, so they sit where the mirror shows them, and back in RuneLite's own order after. The tab order RuneLite saves is never changed. Runs on the event dispatch thread only.
 */
public final class SidebarOrder
{
    private static final String PLUGIN_LIST = "net.runelite.client.plugins.config.PluginListPanel";

    private static Comparator<? super NavigationButton> runeLiteButtonOrder;
    private static Comparator<NavigationButton> stockLast;

    private static Field toolbarEntries;

    private SidebarOrder()
    {
    }

    /**
     * @param toolbar the title bar button panel
     * @return its buttons with their components, in their order
     */
    @SuppressWarnings("unchecked")
    static TreeMap<NavigationButton, Component> buttons(Object toolbar)
    {
        if (toolbarEntries == null)
        {
            toolbarEntries = Members.inherited(toolbar.getClass(), "entries");
            if (toolbarEntries == null)
            {
                throw new IllegalStateException(toolbar.getClass().getName() + " no longer has a field the streamer mirror reads");
            }
        }
        try
        {
            return (TreeMap<NavigationButton, Component>) toolbarEntries.get(toolbar);
        }
        catch (IllegalAccessException e)
        {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Orders the sidebar's tabs, the title bar's buttons and the plugin list.
     *
     * @param streaming whether to put the stock ones where the mirror shows them, rather than in RuneLite's own order
     */
    static void apply(boolean streaming)
    {
        try
        {
            RealSidebar sidebar = RealSidebar.of(Static.getInjector().getInstance(ClientUI.class));
            sidebar.reassign();
            orderButtons(sidebar.toolbar(), streaming);
        }
        catch (RuntimeException e)
        {
            Logger.error("Streamer mode could not reorder the sidebar: " + e);
        }
        orderPluginList(streaming);
    }

    /**
     * Puts the stock tabs first. Called by RuneLite's sidebar each time it lays its tabs out while streamer mode is on.
     *
     * @param sidebar RuneLite's sidebar
     */
    public static void tabsAssigned(Object sidebar)
    {
        try
        {
            RealSidebar.putStockFirst(sidebar);
        }
        catch (RuntimeException e)
        {
            Logger.error("Streamer mode could not reorder the sidebar tabs: " + e);
        }
    }

    /**
     * Orders the plugin list as the mirror shows it: the stock rows and the stand-ins for the plugins VitaLite never loads in RuneLite's order, then the others in RuneLite's order. Called by RuneLite's plugin list in place of its search while streamer mode is on.
     *
     * @param rows the plugin list's rows
     * @param query the search text
     * @return the rows to show, in order
     */
    public static List<Object> pluginRows(Collection<?> rows, String query)
    {
        List<Object> stock = new ArrayList<>();
        List<Object> others = new ArrayList<>();
        for (Object row : rows)
        {
            (MirrorConfiguration.isStockRow((Component) row) ? stock : others).add(row);
        }
        try
        {
            BlockedPlugins.removeRealRows();
            stock.addAll(BlockedPlugins.realRows(pluginList()));
            List<Object> ordered = new ArrayList<>(MirrorConfiguration.search(stock, query));
            ordered.addAll(MirrorConfiguration.search(others, query));
            return ordered;
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            Logger.error("Streamer mode could not order the plugin list: " + e);
            return new ArrayList<>(rows);
        }
    }

    private static void orderPluginList(boolean streaming)
    {
        try
        {
            Object pluginList = pluginList();
            if (!streaming)
            {
                BlockedPlugins.removeRealRows();
            }
            Members.method(pluginList.getClass(), "onSearchBarChanged").invoke(pluginList);
            ((Component) pluginList).repaint();
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            Logger.error("Streamer mode could not reorder the plugin list: " + e);
        }
    }

    private static Object pluginList() throws ClassNotFoundException
    {
        return Static.getInjector().getInstance(Class.forName(PLUGIN_LIST, false, ClientUI.class.getClassLoader()));
    }

    private static void orderButtons(JComponent toolbar, boolean stockLastOrder)
    {
        try
        {
            TreeMap<NavigationButton, Component> entries = buttons(toolbar);
            if (entries == null)
            {
                return;
            }
            if (runeLiteButtonOrder == null)
            {
                runeLiteButtonOrder = entries.comparator();
                stockLast = Comparator.<NavigationButton, Boolean>comparing(StockContent::isStock).thenComparing(runeLiteButtonOrder);
            }
            TreeMap<NavigationButton, Component> ordered = new TreeMap<>(stockLastOrder ? stockLast : runeLiteButtonOrder);
            ordered.putAll(entries);
            toolbarEntries.set(toolbar, ordered);
            if (new ArrayList<>(ordered.keySet()).equals(new ArrayList<>(entries.keySet())))
            {
                return;
            }

            toolbar.removeAll();
            ordered.values().forEach(toolbar::add);
            toolbar.setMaximumSize(toolbar.getPreferredSize());
            toolbar.revalidate();
            toolbar.repaint();
        }
        catch (ReflectiveOperationException | RuntimeException e)
        {
            Logger.error("Streamer mode could not reorder the title bar buttons: " + e);
        }
    }
}
