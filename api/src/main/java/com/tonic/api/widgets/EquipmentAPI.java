package com.tonic.api.widgets;

import com.tonic.Static;
import com.tonic.api.TClient;
import com.tonic.api.loadouts.EquipmentLoadout;
import com.tonic.api.loadouts.item.LoadoutItem;
import com.tonic.queries.InventoryQuery;
import com.tonic.data.EquipmentSlot;
import com.tonic.data.wrappers.ItemEx;
import com.tonic.services.ClickManager;
import com.tonic.services.ClickPacket.ClickType;
import net.runelite.api.gameval.InventoryID;
import java.util.List;
import java.util.function.Predicate;

/**
 * Equipment automation api
 */
public class EquipmentAPI
{
    private static final String[] EQUIP_ACTIONS = {"Wear", "Wield", "Equip"};

    /**
     * Creates an instance of InventoryQuery from equipment
     * @return InventoryQuery
     */
    public static InventoryQuery search() {
        return InventoryQuery.fromInventoryId(InventoryID.WORN);
    }
    /**
     * check if an item is equipped
     * @param itemId item id
     * @return bool
     */
    public static boolean isEquipped(int itemId)
    {
        return Static.invoke(() -> !InventoryQuery.fromInventoryId(InventoryID.WORN).withId(itemId).collect().isEmpty());
    }

    /**
     * check if an item is equipped
     * @param itemName item name
     * @return bool
     */
    public static boolean isEquipped(String itemName)
    {
        return Static.invoke(() -> !InventoryQuery.fromInventoryId(InventoryID.WORN).withName(itemName).collect().isEmpty());
    }

    /**
     * check if an item is equipped
     * @param predicate predicate
     * @return bool
     */
    public static boolean isEquipped(Predicate<ItemEx> predicate)
    {
        return Static.invoke(() -> !InventoryQuery.fromInventoryId(InventoryID.WORN).keepIf(predicate).collect().isEmpty());
    }

    /**
     * get an equipped item by id
     * @param itemId item id
     * @return ItemEx
     */
    public static ItemEx getItem(int itemId)
    {
        return Static.invoke(() -> InventoryQuery.fromInventoryId(InventoryID.WORN).withId(itemId).first());
    }

    /**
     * get an equipped item by name
     * @param itemName name
     * @return ItemEx
     */
    public static ItemEx getItem(String itemName)
    {
        return Static.invoke(() -> InventoryQuery.fromInventoryId(InventoryID.WORN).withName(itemName).first());
    }

    /**
     * get an equipped item by predicate
     * @param predicate predicate
     * @return ItemEx
     */
    public static ItemEx getItem(Predicate<ItemEx> predicate)
    {
        return Static.invoke(() -> InventoryQuery.fromInventoryId(InventoryID.WORN).keepIf(predicate).first());
    }

    /**
     * unequip an item
     * @param item item
     */
    public static void unEquip(ItemEx item)
    {
        interact(item, 1);
    }

    /**
     * unequip an item in a specific slot
     * @param slot slot
     */
    public static void unEquip(EquipmentSlot slot)
    {
        ItemEx item = fromSlot(slot);
        if(item != null) {
            interact(item, 1);
        }
    }

    /**
     * Equips a loadout
     * @param loadout The loadout to equip
     */
    public static void equip(EquipmentLoadout loadout)
    {
        for (LoadoutItem item : loadout)
        {
            List<ItemEx> carried = item.getCarried();
            List<ItemEx> worn = item.getWorn();
            if (carried.isEmpty() && worn.isEmpty())
            {
                if (!item.isOptional() && loadout.getItemDepletionListener() != null)
                {
                    loadout.getItemDepletionListener().onDeplete(item);
                }

                continue;
            }

            if (!item.isStackable() && !worn.isEmpty())
            {
                continue;
            }

            for (ItemEx equippable : carried)
            {
                InventoryAPI.interact(equippable, EQUIP_ACTIONS);
                if (!item.isStackable())
                {
                    break;
                }
            }
        }
    }

    /**
     * equip an item by id
     * @param itemId item id
     */
    public static void equip(int itemId)
    {
        ItemEx item = InventoryAPI.getItem(itemId);
        if (item != null)
        {
            InventoryAPI.interact(item, EQUIP_ACTIONS);
        }
    }

    /**
     * equip an item by name
     * @param itemName item name
     */
    public static void equip(String itemName)
    {
        ItemEx item = InventoryAPI.getItem(itemName);
        if (item != null)
        {
            InventoryAPI.interact(item, EQUIP_ACTIONS);
        }
    }

    /**
     * interact with an item in your inventory by action name
     * @param item item
     * @param action action name
     */
    public static void interact(ItemEx item, String action)
    {
        itemAction(item.getSlot(), ItemEx.getEquippedActionIndex(item, action));
    }

    /**
     * interact with an equipped item
     * @param item item
     * @param action action
     */
    public static void interact(ItemEx item, int action)
    {
        itemAction(item.getSlot(), action);
    }

    /**
     * invoke an action on an equipped item
     * @param slot slot
     * @param action action
     */
    public static void itemAction(int slot, int action)
    {
        if (action == -1)
            return;
        TClient client = Static.getClient();
        Static.invoke(() -> {
            ClickManager.click(ClickType.WIDGET);
            client.getPacketWriter().widgetActionPacket(action, EquipmentSlot.findBySlot(slot).getWidgetId(), -1, -1);
        });
    }

    /**
     * get an equipped item in a specific slot
     * @param slot slot
     * @return ItemEx
     */
    public static ItemEx fromSlot(EquipmentSlot slot)
    {
        return Static.invoke(() -> InventoryQuery.fromInventoryId(InventoryID.WORN).fromSlot(slot.getSlotIdx()).first());
    }

    /**
     * get all equipped items
     * @return List<ItemEx>
     */
    public static List<ItemEx> getAll(){
        return Static.invoke(() -> InventoryQuery.fromInventoryId(InventoryID.WORN).collect());
    }

    /**
     * unequip all items
     */
    public static void unequipAll(){
        unEquip(EquipmentSlot.AMULET);
        unEquip(EquipmentSlot.BODY);
        unEquip(EquipmentSlot.WEAPON);
        unEquip(EquipmentSlot.LEGS);
        unEquip(EquipmentSlot.SHIELD);
        unEquip(EquipmentSlot.AMMO);
        unEquip(EquipmentSlot.BOOTS);
        unEquip(EquipmentSlot.HEAD);
        unEquip(EquipmentSlot.CAPE);
        unEquip(EquipmentSlot.GLOVES);
        unEquip(EquipmentSlot.RING);
    }

    /**
     * get the count of a specific equipped item by id
     * @param id item id
     * @return int
     */
    public static int getCount(int id) {
        return Static.invoke(() -> InventoryQuery.fromInventoryId(InventoryID.WORN).withId(id).count());
    }
}
