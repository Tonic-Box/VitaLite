package com.tonic.model;

import com.tonic.Static;
import com.tonic.model.ui.components.VPluginPanel;
import com.tonic.util.ReflectBuilder;

import java.awt.image.BufferedImage;
import java.util.Map;

public class NavButton
{
    private final Object navBuilder;
    private boolean idSet;

    public static NavButton builder() {
        try {
            return new NavButton();
        } catch (ClassNotFoundException e) {
            throw new RuntimeException(e);
        }
    }

    NavButton() throws ClassNotFoundException {
        navBuilder = ReflectBuilder.ofClass("net.runelite.client.ui.NavigationButton")
                .staticMethod("builder", null, null)
                .get();
    }

    /**
     * Sets the id RuneLite's sidebar tells tabs apart by and saves their order under. Defaults to the panel's class.
     * @param id the id
     * @return this
     */
    public NavButton id(String id)
    {
        ReflectBuilder.of(navBuilder)
                .method("id", new Class<?>[]{String.class}, new Object[]{id})
                .get();
        idSet = true;
        return this;
    }

    public NavButton tooltip(String tooltip)
    {
        ReflectBuilder.of(navBuilder)
                .method("tooltip", new Class<?>[]{String.class}, new Object[]{tooltip})
                .get();
        return this;
    }

    public NavButton icon(BufferedImage icon)
    {
        ReflectBuilder.of(navBuilder)
                .method("icon", new Class<?>[]{BufferedImage.class}, new Object[]{icon})
                .get();
        return this;
    }

    public NavButton onClick(Runnable onClick)
    {
        ReflectBuilder.of(navBuilder)
                .method("onClick", new Class<?>[]{Runnable.class}, new Object[]{onClick})
                .get();
        return this;
    }

    public NavButton popup(Map<String, Runnable> popup)
    {
        ReflectBuilder.of(navBuilder)
                .method("popup", new Class<?>[]{Map.class}, new Object[]{popup})
                .get();
        return this;
    }

    public NavButton priority(int priority)
    {
        ReflectBuilder.of(navBuilder)
                .method("priority", new Class<?>[]{int.class}, new Object[]{priority})
                .get();
        return this;
    }

    /**
     * Sets the panel the tab opens. Every panel sits in the same RuneLite proxy class, so unless an id was set, the tab takes the panel's own class as its id, as RuneLite does for its own panels.
     * @param panel the panel
     * @return this
     */
    public NavButton panel(VPluginPanel panel)
    {
        Object pluginPanel = PluginPanelConverter.toPluginPanel(panel);
        Class<?> panelClass = ReflectBuilder.lookupClass("net.runelite.client.ui.PluginPanel");
        ReflectBuilder.of(navBuilder)
                .method("panel", new Class<?>[]{panelClass}, new Object[]{pluginPanel})
                .get();
        if (!idSet && panel != null)
        {
            id(panel.getClass().getName());
        }
        return this;
    }

    public Object addToNavigation() {
        Object button = ReflectBuilder.of(navBuilder)
                .method("build", null, null)
                .get();

        Static.getRuneLite()
                .getClientUI()
                .addNavigation(button);

        return button;
    }
}
