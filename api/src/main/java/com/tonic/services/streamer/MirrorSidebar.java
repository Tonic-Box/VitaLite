package com.tonic.services.streamer;

import com.tonic.services.profiler.frames.FrameProfiler;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.SwingUtil;

import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The mirror's sidebar and title bar buttons: RuneLite's own tab strip painted with only its stock tabs, which streamer mode keeps first so they stand where the real ones do, the real open panel, or the Configuration panel while the open one is not stock, and look-alike buttons for the stock title bar buttons. Selection and hover follow RuneLite's own, since the pointer falls on the same places in both.
 */
final class MirrorSidebar
{
    private static final int BUTTON_SIZE = 23;
    private static final int PAINT = FrameProfiler.timer("mirror.edtSidebar");

    private final RealSidebar realSidebar;
    private final boolean buttonsInTitleBar;
    private final JPanel toolbar = new JPanel();
    private final Map<NavigationButton, AbstractButton> realButtons = new IdentityHashMap<>();
    private final List<JButton> copies = new ArrayList<>();
    private List<NavigationButton> buttons = List.of();
    private BufferedImage image;
    private BufferedImage spare;

    MirrorSidebar(ClientUI clientUI, boolean buttonsInTitleBar)
    {
        realSidebar = RealSidebar.of(clientUI);
        this.buttonsInTitleBar = buttonsInTitleBar;
        toolbar.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        toolbar.setLayout(buttonsInTitleBar ? new DynamicGridLayout(1, 0, 4, 0) : new DynamicGridLayout(0, 1, 0, 4));
    }

    /**
     * @return the panel of look-alike title bar buttons
     */
    JPanel toolbar()
    {
        return toolbar;
    }

    /**
     * @return the sidebar as last painted, or null while RuneLite's sidebar is closed
     */
    BufferedImage image()
    {
        return image;
    }

    /**
     * @return where RuneLite's sidebar sits in its window's content
     */
    Rectangle bounds()
    {
        return realSidebar.component().getBounds();
    }

    /**
     * Brings the title bar buttons up to date with RuneLite's and paints the sidebar, highlighting whatever lies under the mirrored pointer. Called on the event dispatch thread.
     *
     * @param contentPointer the pointer in RuneLite's content, which the mirror lays out the same way, or null when it is not over it
     * @param titlePointer the pointer where it falls on the mirror's title bar, in the title space's coordinates, or null when it is not over RuneLite's title bar
     * @param titleSpace the component the title bar pointer is measured in
     * @return whether the sidebar's image changed
     */
    boolean update(Point contentPointer, Point titlePointer, Component titleSpace)
    {
        updateToolbar(titlePointer, titleSpace);
        JComponent sidebar = realSidebar.component();
        if (!sidebar.isVisible() || sidebar.getWidth() <= 0 || sidebar.getHeight() <= 0)
        {
            boolean shown = image != null;
            image = null;
            return shown;
        }
        return paint(contentPointer);
    }

    private void updateToolbar(Point titlePointer, Component titleSpace)
    {
        TreeMap<NavigationButton, Component> real = SidebarOrder.buttons(realSidebar.toolbar());
        List<NavigationButton> stock = new ArrayList<>();
        realButtons.clear();
        for (Map.Entry<NavigationButton, Component> entry : real.entrySet())
        {
            if (entry.getValue() instanceof AbstractButton && StockContent.isStock(entry.getKey()))
            {
                stock.add(entry.getKey());
                realButtons.put(entry.getKey(), (AbstractButton) entry.getValue());
            }
        }
        stock.addAll(BlockedPlugins.standInButtons());
        if (real.comparator() != null)
        {
            stock.sort(real.comparator());
        }
        if (!stock.equals(buttons))
        {
            buttons = stock;
            copies.clear();
            toolbar.removeAll();
            for (NavigationButton button : stock)
            {
                JButton copy = new JButton(iconOf(button));
                SwingUtil.removeButtonDecorations(copy);
                copy.setToolTipText(button.getTooltip());
                copy.setFocusable(false);
                copy.setPreferredSize(new Dimension(BUTTON_SIZE, BUTTON_SIZE));
                copy.setAlignmentX(0.5f);
                copy.setAlignmentY(0.5f);
                copies.add(copy);
                toolbar.add(copy);
            }
            toolbar.setMaximumSize(toolbar.getPreferredSize());
            toolbar.revalidate();
            toolbar.repaint();
        }

        for (int i = 0; i < copies.size(); i++)
        {
            JButton copy = copies.get(i);
            Icon icon = iconOf(buttons.get(i));
            if (copy.getIcon() != icon)
            {
                copy.setIcon(icon);
            }
            if (buttonsInTitleBar)
            {
                copy.getModel().setRollover(titlePointer != null && copy.isShowing() && copy.contains(SwingUtilities.convertPoint(titleSpace, titlePointer, copy)));
            }
        }
    }

    private boolean paint(Point contentPointer)
    {
        long began = FrameProfiler.begin();
        try
        {
            return paintSidebar(contentPointer);
        }
        finally
        {
            FrameProfiler.end(PAINT, began);
        }
    }

    private boolean paintSidebar(Point contentPointer)
    {
        JComponent sidebar = realSidebar.component();
        Rectangle bounds = sidebar.getBounds();
        if (spare == null || spare.getWidth() != bounds.width || spare.getHeight() != bounds.height)
        {
            spare = new BufferedImage(bounds.width, bounds.height, BufferedImage.TYPE_INT_RGB);
        }
        Point sidebarPointer = contentPointer == null ? null : new Point(contentPointer.x - bounds.x, contentPointer.y - bounds.y);
        NavigationButton shown = shownTab();
        Graphics2D g = new MirrorPrintGraphics(spare.createGraphics());
        try
        {
            MirrorPrint.run(() ->
            {
                g.setColor(sidebar.getBackground());
                g.fillRect(0, 0, bounds.width, bounds.height);
            });
            paintStrip(g, shown);
            if (!buttonsInTitleBar)
            {
                paintToolbar(g, sidebarPointer);
            }
            if (shown != null)
            {
                Rectangle area = panelArea(sidebar, realSidebar.strip().getBounds());
                Point panelPointer = sidebarPointer == null ? null : new Point(sidebarPointer.x - area.x, sidebarPointer.y - area.y);
                paintPanel(g, shown.getPanel(), area, panelPointer);
            }
        }
        finally
        {
            g.dispose();
        }

        if (image != null && image.getWidth() == spare.getWidth() && image.getHeight() == spare.getHeight() && Arrays.equals(pixels(image), pixels(spare)))
        {
            return false;
        }
        BufferedImage painted = spare;
        spare = image;
        image = painted;
        return true;
    }

    private void paintStrip(Graphics2D g, NavigationButton shown)
    {
        JComponent strip = realSidebar.strip();
        JComponent overflowActive = realSidebar.overflowActive();
        Rectangle stripBounds = strip.getBounds();
        Rectangle activeBounds = SwingUtilities.convertRectangle(overflowActive.getParent(), overflowActive.getBounds(), realSidebar.component());
        Runnable restore = realSidebar.showOnly(StockContent::isStock, shown);
        try
        {
            Graphics2D stripGraphics = (Graphics2D) g.create(stripBounds.x, stripBounds.y, stripBounds.width, stripBounds.height);
            Graphics2D activeGraphics = (Graphics2D) g.create(activeBounds.x, activeBounds.y, activeBounds.width, activeBounds.height);
            try
            {
                MirrorPrint.run(() -> realSidebar.paintStrip(stripGraphics));
                MirrorPrint.printAll(overflowActive, activeGraphics);
            }
            finally
            {
                stripGraphics.dispose();
                activeGraphics.dispose();
            }
        }
        finally
        {
            restore.run();
        }
    }

    private void paintToolbar(Graphics2D g, Point sidebarPointer)
    {
        JComponent real = realSidebar.toolbar();
        if (!real.isShowing() || copies.isEmpty())
        {
            return;
        }
        Rectangle realBounds = SwingUtilities.convertRectangle(real.getParent(), real.getBounds(), realSidebar.component());
        Dimension size = toolbar.getPreferredSize();
        Rectangle placed = new Rectangle(realBounds.x, realBounds.y + realBounds.height - size.height, realBounds.width, size.height);
        toolbar.setBounds(placed);
        MirrorPrint.layOut(toolbar);
        for (JButton copy : copies)
        {
            Rectangle copyBounds = copy.getBounds();
            copyBounds.translate(placed.x, placed.y);
            copy.getModel().setRollover(sidebarPointer != null && copyBounds.contains(sidebarPointer));
        }
        Graphics2D toolbarGraphics = (Graphics2D) g.create(placed.x, placed.y, placed.width, placed.height);
        try
        {
            MirrorPrint.printAll(toolbar, toolbarGraphics);
        }
        finally
        {
            toolbarGraphics.dispose();
        }
    }

    private static Rectangle panelArea(JComponent sidebar, Rectangle strip)
    {
        Insets insets = sidebar.getInsets();
        int width = sidebar.getWidth() - insets.left - insets.right - strip.width;
        int x = strip.x <= insets.left ? strip.x + strip.width : insets.left;
        return new Rectangle(x, insets.top, Math.max(0, width), sidebar.getHeight() - insets.top - insets.bottom);
    }

    private static int[] pixels(BufferedImage image)
    {
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    private NavigationButton shownTab()
    {
        NavigationButton real = realSidebar.selected();
        if (real == null)
        {
            return null;
        }
        if (StockContent.isStock(real))
        {
            return real;
        }
        for (NavigationButton tab : realSidebar.tabs())
        {
            if (StockContent.isStock(tab) && tab.getPanel() != null && MirrorConfiguration.isConfiguration(tab.getPanel()))
            {
                return tab;
            }
        }
        return null;
    }

    private void paintPanel(Graphics2D g, PluginPanel panel, Rectangle area, Point pointer)
    {
        if (panel == null || area.width <= 0 || area.height <= 0)
        {
            return;
        }
        JComponent wrapped = panel.getWrappedPanel();
        MirrorPrint.fit(wrapped, area);
        Graphics2D panelGraphics = (Graphics2D) g.create(area.x, area.y, area.width, area.height);
        try
        {
            if (!MirrorConfiguration.isConfiguration(panel))
            {
                MirrorPrint.printAll(wrapped, panelGraphics);
            }
            else if (!MirrorConfiguration.print(panel, panelGraphics, pointer))
            {
                MirrorPrint.run(() ->
                {
                    panelGraphics.setColor(wrapped.getBackground());
                    panelGraphics.fillRect(0, 0, area.width, area.height);
                });
            }
        }
        finally
        {
            panelGraphics.dispose();
        }
    }

    private Icon iconOf(NavigationButton button)
    {
        AbstractButton original = realButtons.get(button);
        return original != null ? original.getIcon() : BlockedPlugins.standInIcon(button);
    }
}
