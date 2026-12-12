package com.smi7i.sandevistan;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Быстрый слот расходников [X] в меню Arasaka OS (принимает Иммуноблокаторы, Максдок и Отскок). */
public class QuickConsumableSlot extends Slot {
    public static final TagKey<Item> QUICK_CONSUMABLES =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("sandevistan", "quick_consumables"));

    public QuickConsumableSlot(Container container, int x, int y) {
        super(container, 0, x, y);
    }

    public static boolean isQuickConsumable(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(QUICK_CONSUMABLES);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return isQuickConsumable(stack);
    }

    @Override
    public int getMaxStackSize() {
        return 16;
    }
}
