package com.tonic.api.widgets;

import com.tonic.Logger;
import com.tonic.Static;
import com.tonic.api.TClient;
import com.tonic.api.game.ClientScriptAPI;
import com.tonic.api.game.GameAPI;
import com.tonic.api.threaded.Delays;
import com.tonic.data.GrandExchangeSlot;
import com.tonic.data.wrappers.ItemEx;
import com.tonic.services.ClickManager;
import com.tonic.services.ClickPacket.ClickType;
import net.runelite.api.Client;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.Widget;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;


/**
 * Grand Exchange API
 */
public class GrandExchangeAPI
{

    private static final Supplier<Widget> COLLECT_BUTTON = () -> {
        Widget collect = WidgetAPI.get(InterfaceID.GeOffers.COLLECTALL);
        return collect == null ? null : collect.getChild(0);
    };

    /**
     * Closes the Grand Exchange window if it is currently open.
     */
    public static void close()
    {
        Widget frame = WidgetAPI.get(InterfaceID.GeOffers.FRAME);
        Widget exitButton = frame == null ? null : frame.getChild(11);
        if (WidgetAPI.isVisible(exitButton) && GrandExchangeAPI.isOpen())
        {
            GameAPI.invokeMenuAction(1, 57, 11, InterfaceID.GeOffers.FRAME, -1);
        }
    }

    /**
     * Checks the Grand Exchange window if its currently able to collect.
     */
    public static boolean canCollect() {
        return WidgetAPI.isVisible(COLLECT_BUTTON.get());
    }

    /**
     * Returns a list of the Grand Exchange offers.
     */
    public static List<GrandExchangeOffer> getOffers() {
        List<GrandExchangeOffer> out = new ArrayList<>();

        try {
            Client client = Static.getClient();
            GrandExchangeOffer[] offers = Static.invoke(client::getGrandExchangeOffers);

            if (offers != null) {
                for (GrandExchangeOffer offer : offers) {
                    if (offer != null && offer.getItemId() > 0) {
                        out.add(offer);
                    }
                }
            }
        } catch (Exception e) {
            Logger.error(e);
        }

        return out;
    }

    /**
     * Aborts the active Grand Exchange offer slot which currently has the itemId.
     */
    public static void abortOffer(int itemId) {
        try {
            Client client = Static.getClient();
            GrandExchangeOffer[] offers = Static.invoke(client::getGrandExchangeOffers);

            if (offers == null) {
                return;
            }

            for (int i = 0; i < offers.length; i++) {
                GrandExchangeOffer offer = offers[i];

                if (offer == null) {
                    continue;
                }

                if (offer.getItemId() == itemId
                        && offer.getState() != GrandExchangeOfferState.EMPTY
                        && offer.getState() != GrandExchangeOfferState.CANCELLED_BUY
                        && offer.getState() != GrandExchangeOfferState.CANCELLED_SELL) {

                    GrandExchangeSlot slot = GrandExchangeSlot.getBySlot(i + 1);
                    if (slot != null) {
                        GrandExchangeAPI.cancel(slot);
                        return;
                    }
                }
            }
        } catch (Exception e) {
            Logger.error(e);
        }
    }

    /**
     * Bypasses the high offer warning dialog if it is open.
     */
    public static void bypassHighOfferWarning()
    {
        Client client = Static.getClient();
        TClient tclient = Static.getClient();
        Static.invoke(() -> {
            Widget w = client.getWidget(InterfaceID.Popupoverlay.BUTTON_1);
            if(w == null || !WidgetAPI.isVisible(w))
                return;

            ClickManager.click(ClickType.WIDGET);
            tclient.getPacketWriter().resumeCountDialoguePacket(1);
        });
    }

    /**
     * Cancels an active Grand Exchange offer in the specified slot.
     * @param slot The GrandExchangeSlot to cancel.
     */
    public static void cancel(GrandExchangeSlot slot)
    {
        WidgetAPI.interact(2, slot.getId(), 2, -1);
        Delays.tick(2);
    }

    /**
     * Collects items from a canceled or completed Grand Exchange offer in the specified slot.
     * @param slot The GrandExchangeSlot to collect from.
     * @param noted True to collect noted items, false to collect unnoted items.
     */
    public static void collectAs(GrandExchangeSlot slot, boolean noted)
    {
        if(slot == null)
            return;
        int itemId = slot.getItemId();
        Static.invoke(() -> {
            if(!isOfferDetailsOpenForItem(itemId))
            {
                WidgetAPI.interact(1, slot.getId(), 2, -1);
            }
            int option = noted == (slot.getQuantity() != 1) ? 1 : 2;
            WidgetAPI.interact(option, InterfaceID.GeOffers.DETAILS_COLLECT, 2, itemId);
            WidgetAPI.interact(2, InterfaceID.GeOffers.DETAILS_COLLECT, 3, ItemID.COINS);
        });
    }

    /**
     * Returns the first free Grand Exchange slot (1-8) or -1 if none are free.
     * @return slot
     */
    public static int freeSlot()
    {
        try
        {
            Client client = Static.getClient();
            GrandExchangeOffer[] offers = Static.invoke(client::getGrandExchangeOffers);
            for (int slot = 0; slot < 8; slot++) {
                if (offers[slot] == null || offers[slot].getState() == GrandExchangeOfferState.EMPTY)
                {
                    return slot+1;
                }
            }
        }
        catch (Exception e) {
            Logger.error(e);
        }
        return -1;
    }

    /**
     * Starts a buy offer in the first free Grand Exchange slot.
     * @param itemId The item ID to buy.
     * @param amount The amount to buy.
     * @param price The price per item.
     * @return The GrandExchangeSlot object representing the slot used, or null if no slot is free or an error occurs.
     */
    public static GrandExchangeSlot startBuyOffer(int itemId, int amount, int price)
    {
        return startBuyOffer(itemId, amount, (long) price);
    }

    /**
     * Starts a buy offer in the first free Grand Exchange slot.
     * @param itemId The item ID to buy.
     * @param amount The amount to buy.
     * @param price The price per item.
     * @return The GrandExchangeSlot object representing the slot used, or null if no slot is free or an error occurs.
     */
    public static GrandExchangeSlot startBuyOffer(int itemId, int amount, long price)
    {
        int slotNumber = freeSlot();
        if(slotNumber == -1)
            return null;
        GrandExchangeSlot slot = GrandExchangeSlot.getBySlot(slotNumber);
        if(slot == null)
            return null;
        Static.invoke(() -> {
            WidgetAPI.interact(1, slot.getId(), slot.getBuyChild(), -1);
            DialogueAPI.resumeObjectDialogue(itemId);
            WidgetAPI.interact(1, InterfaceID.GeOffers.SETUP, 12, -1);
            DialogueAPI.resumeLongNumericDialogue(price);
            WidgetAPI.interact(1, InterfaceID.GeOffers.SETUP, 7, -1);
            DialogueAPI.resumeNumericDialogue(amount);
            WidgetAPI.interact(1, InterfaceID.GeOffers.SETUP_CONFIRM, -1, -1);
        });
        ClientScriptAPI.closeNumericInputDialogue();
        return slot;
    }

    /**
     * start a buy offer priced by a # of 5%s
     * @param itemId item id
     * @param amount amount
     * @param FivePercents price
     * @param slotNumber slot
     * @return slot number
     */
    public static int startBuyOfferPercentage(int itemId, int amount, int FivePercents, int slotNumber)
    {
        GrandExchangeSlot slot = GrandExchangeSlot.getBySlot(slotNumber);
        if(slot == null)
            return -1;
        Static.invoke(() -> {
            WidgetAPI.interact(1, slot.getId(), slot.getBuyChild(), -1);
            DialogueAPI.resumeObjectDialogue(itemId);
            WidgetAPI.interact(1, InterfaceID.GeOffers.SETUP, 7, -1);
            DialogueAPI.resumeNumericDialogue(amount);
        });
        int ticker;
        if(FivePercents < 0)
        {
            ticker = 10;
            FivePercents = FivePercents * -1;
        }
        else
        {
            ticker = 13;
        }
        int finalFivePercents = FivePercents;
        Static.invoke(() -> {
            for(int i = finalFivePercents; i > 0; i--) {
                WidgetAPI.interact(1, InterfaceID.GeOffers.SETUP, ticker, -1);
            }
            WidgetAPI.interact(1, InterfaceID.GeOffers.SETUP_CONFIRM, -1, -1);
        });
        Delays.tick((finalFivePercents/10));
        ClientScriptAPI.closeNumericInputDialogue();
        return slotNumber;
    }

    /**
     * Starts a sell offer in the first free Grand Exchange slot.
     * @param itemId The item ID to sell.
     * @param amount The amount to sell. Use -1 to sell all available.
     * @param price The price per item.
     * @return The GrandExchangeSlot object representing the slot used, or null if no slot is free or an error occurs.
     */
    public static GrandExchangeSlot startSellOffer(int itemId, int amount, int price)
    {
        return startSellOffer(itemId, amount, (long) price);
    }

    /**
     * Starts a sell offer in the first free Grand Exchange slot.
     * @param itemId The item ID to sell.
     * @param amount The amount to sell. Use -1 to sell all available.
     * @param price The price per item.
     * @return The GrandExchangeSlot object representing the slot used, or null if no slot is free or an error occurs.
     */
    public static GrandExchangeSlot startSellOffer(int itemId, int amount, long price)
    {
        int slotNumber = freeSlot();
        if(slotNumber == -1)
            return null;
        GrandExchangeSlot slot = GrandExchangeSlot.getBySlot(slotNumber);
        if(slot == null)
            return null;
        int itemSlot = getItemSlot(itemId);
        if(itemSlot == -1)
            return null;
        TClient client = Static.getClient();
        Static.invoke(() -> {
            client.getPacketWriter().widgetActionPacket(1, slot.getId(), slot.getSellChild(), -1);
            client.getPacketWriter().widgetActionPacket(1, InterfaceID.GeOffersSide.ITEMS, itemSlot, itemId);

            client.getPacketWriter().widgetActionPacket(1, InterfaceID.GeOffers.SETUP, 12, -1);
            client.getPacketWriter().resumeCountDialogueLongPacket(price);
            if(amount != -1)
            {
                client.getPacketWriter().widgetActionPacket(1, InterfaceID.GeOffers.SETUP, 7, -1);
                client.getPacketWriter().resumeCountDialoguePacket(amount);
            }
            client.getPacketWriter().widgetActionPacket(1, InterfaceID.GeOffers.SETUP_CONFIRM, -1, -1);
            client.getPacketWriter().resumeCountDialoguePacket(1);
        });
        ClientScriptAPI.closeNumericInputDialogue();
        return slot;
    }

    /**
     * start a sell offer priced by a # of 5%s
     * @param itemId item id
     * @param amount amount
     * @param FivePercents price
     * @param slotNumber slot
     */
    public static void startSellOfferPercentage(int itemId, int amount, int FivePercents, int slotNumber)
    {
        GrandExchangeSlot slot = GrandExchangeSlot.getBySlot(slotNumber);
        if(slot == null)
            return;
        WidgetAPI.interact(1, slot.getId(), slot.getSellChild(), -1);
        WidgetAPI.interact(1, InterfaceID.GeOffersSide.ITEMS, getItemSlot(itemId), itemId);
        int ticker;
        if(FivePercents < 0) {
            ticker = 10;
            FivePercents = FivePercents * -1;
        }
        else {
            ticker = 13;
        }
        int finalFivePercents = FivePercents;
        Static.invoke(() -> {
            for(int i = finalFivePercents; i > 0; i--) {
                WidgetAPI.interact(1, InterfaceID.GeOffers.SETUP, ticker, -1);
            }
            if(amount != -1)
            {
                WidgetAPI.interact(1, InterfaceID.GeOffers.SETUP, 7, -1);
                DialogueAPI.resumeNumericDialogue(amount);
            }
            WidgetAPI.interact(1, InterfaceID.GeOffers.SETUP_CONFIRM, -1, -1);
        });
        ClientScriptAPI.closeNumericInputDialogue();
    }

    /**
     * Collects items from a specified Grand Exchange slot.
     * @param slotNumber The slot number (1-8) to collect from.
     * @param noted True to collect items as noted, false for unnoted.
     * @param amount The amount to collect. Use 1 for a single item, or any other number for all available.
     */
    public static void collectFromSlot(int slotNumber, boolean noted, int amount)
    {
        GrandExchangeSlot slot = GrandExchangeSlot.getBySlot(slotNumber);
        if(slot == null)
            return;
        Static.invoke(() -> {
            int n = noted ? 1 : 2;
            if(amount == 1)
            {
                n = noted ? 2 : 1;
            }
            int itemId = slot.getItemId();
            WidgetAPI.interact(1, slot.getId(), 2, -1);
            WidgetAPI.interact(n, InterfaceID.GeOffers.DETAILS_COLLECT, 2, itemId);
            WidgetAPI.interact(2, InterfaceID.GeOffers.DETAILS_COLLECT, 3, ItemID.COINS);
        });
    }

    /**
     * Collects gold from from a specified Grand Exchange slot (fromm sell offer).
     * @param slotNumber The slot number (1-8) to collect from.
     */
    public static void collectFromSlot(int slotNumber)
    {
        GrandExchangeSlot slot = GrandExchangeSlot.getBySlot(slotNumber);
        if(slot == null)
            return;
        Static.invoke(() -> {
            int itemId = slot.getItemId();
            WidgetAPI.interact(1, slot.getId(), 2, -1);
            WidgetAPI.interact(2, InterfaceID.GeOffers.DETAILS_COLLECT, 2, itemId);
        });
    }

    private static int getItemSlot(int id)
    {
        ItemEx item = InventoryAPI.getItem(id);
        if(item == null)
            return -1;
        return item.getSlot();
    }

    /**
     * Checks if the Grand Exchange interface is currently open.
     * @return true if the Grand Exchange interface is open, false otherwise.
     */
    public static boolean isOpen()
    {
        return WidgetAPI.isVisible(InterfaceID.GeOffers.UNIVERSE);
    }

    /**
     * Collects all completed offers in the Grand Exchange.
     */
    public static void collectAll()
    {
        WidgetAPI.interact(1, InterfaceID.GeOffers.COLLECTALL, 0, -1);
    }

    private static boolean isOfferDetailsOpenForItem(int itemId)
    {
        Client client = Static.getClient();
        return Static.invoke(() -> {
            Widget detailsWidget = client.getWidget(InterfaceID.GeOffers.DETAILS_COLLECT, 2);
            return WidgetAPI.isVisible(detailsWidget) && detailsWidget.getItemId() == itemId;
        });
    }
}
