package com.tonic.data.wrappers;

import com.tonic.Static;
import lombok.Getter;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;

import java.util.ArrayList;
import java.util.List;

@Getter
public class ItemContainerEx
{
    private final int containerId;
    private final List<ItemEx> items;

    public ItemContainerEx(int containerId)
    {
        this.containerId = containerId;
        Client client = Static.getClient();
        Item[] contents = contents(client);
        if(contents == null)
        {
            items = List.of();
            return;
        }
        items = new ArrayList<>();
        for(int i = 0; i < contents.length; i++)
        {
            if(contents[i] == null || contents[i].getId() < 0)
                continue;
            items.add(new ItemEx(contents[i], i));
        }
    }

    public List<ItemEx> getAll(int... itemIds)
    {
        List<ItemEx> found = new ArrayList<>();
        for(int itemId : itemIds)
        {
            for(ItemEx item : items)
            {
                if(item.getItem().getId() == itemId)
                    found.add(item);
            }
        }
        return found;
    }

    public List<ItemEx> getAll(String... itemNames)
    {
        return Static.invoke(() -> {
            Client client = Static.getClient();
            ItemComposition itemComp;
            List<ItemEx> found = new ArrayList<>();
            for(String itemName : itemNames)
            {
                for(ItemEx item : items)
                {
                    itemComp = client.getItemDefinition(item.getItem().getId());
                    if(itemName.equalsIgnoreCase(itemComp.getName()))
                        found.add(item);
                }
            }
            return found;
        });
    }

    public ItemEx getFirst(int itemId)
    {
        for(ItemEx item : items)
        {
            if(item.getItem().getId() == itemId)
                return item;
        }
        return null;
    }

    public ItemEx getFirst(String itemName)
    {
        return Static.invoke(() -> {
            Client client = Static.getClient();
            ItemComposition itemComp;
            for(ItemEx item : items)
            {
                itemComp = client.getItemDefinition(item.getItem().getId());
                if(itemName.equalsIgnoreCase(itemComp.getName()))
                    return item;
            }
            return null;
        });
    }

    public ItemEx getFirstContains(String partialName)
    {
        return Static.invoke(() -> {
            Client client = Static.getClient();
            ItemComposition itemComp;
            for(ItemEx item : items)
            {
                itemComp = client.getItemDefinition(item.getItem().getId());
                if(itemComp.getName().toLowerCase().contains(partialName.toLowerCase()))
                    return item;
            }
            return null;
        });
    }

    public int getNextEmptySlot() {
        Client client = Static.getClient();
        Item[] contents = contents(client);
        if(contents == null)
        {
            return -1;
        }
        for(int i = 0; i < contents.length; i++)
        {
            if(contents[i] == null || contents[i].getId() <= 0)
            {
                return i;
            }
        }
        return -1;
    }

    private Item[] contents(Client client)
    {
        return Static.invoke(() -> {
            ItemContainer container = client.getItemContainer(containerId);
            return container == null ? null : container.getItems();
        });
    }
}
