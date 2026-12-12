package com.smi7i.sandevistan;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Внутренние категории-подвкладки единой творческой вкладки мода (как в Create: Aeronautics):
 * 1) CYBERWARE   — все стандартные киберимпланты (оптика Кироши, Кожа, Ноги, Клинки, Горилла, Моноструна, стандартные PLS и Кибердеки);
 * 2) EDGERUNNERS — контент по аниме Cyberpunk: Edgerunners (Сандевистаны, чип Капри, Ручная пушка Мейна, пластинки OST);
 * 3) MISC        — компоненты предметов Ур. 1–5, Станция рипердока, Иммуноблокатор, Осколок неба и прочие материалы.
 */
public enum ModCreativeCategory {
    CYBERWARE("creative.sandevistan.subtab.cyberware", 0x2CE8F5, () -> new ItemStack(ModItems.KIROSHI_OPTICS)),
    EDGERUNNERS("creative.sandevistan.subtab.edgerunners", 0xFFD43B, () -> new ItemStack(ModItems.SANDEVISTAN_DAVID)),
    MISC("creative.sandevistan.subtab.misc", 0xD82B3E, () -> new ItemStack(ModItems.ITEM_COMPONENT_TIER5));

    private static final Map<Item, ModCreativeCategory> ITEM_CATEGORIES = new IdentityHashMap<>();

    public final String translationKey;
    public final int accentColor;
    private final Supplier<ItemStack> iconSupplier;
    private ItemStack cachedIcon;

    ModCreativeCategory(String translationKey, int accentColor, Supplier<ItemStack> iconSupplier) {
        this.translationKey = translationKey;
        this.accentColor = accentColor;
        this.iconSupplier = iconSupplier;
    }

    public Component displayName() {
        return Component.translatable(this.translationKey);
    }

    public ItemStack icon() {
        if (this.cachedIcon == null) {
            this.cachedIcon = this.iconSupplier.get();
        }
        return this.cachedIcon;
    }

    /** Привязать предмет или блок к конкретной подвкладке творческого режима. */
    public static <T extends Item> T assign(T item, ModCreativeCategory category) {
        ITEM_CATEGORIES.put(item, category);
        return item;
    }

    /** Определяет категорию для любого ItemStack из вкладки мода (по умолчанию — MISC). */
    public static ModCreativeCategory categoryOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return MISC;
        ModCreativeCategory explicit = ITEM_CATEGORIES.get(stack.getItem());
        if (explicit != null) return explicit;
        // Фоллбэк для будущих имплантов, добавленных через теги слотов
        if (ImplantSlot.isAnyImplant(stack)) {
            return CyberwareUpgradeHelper.isIconic(stack) ? EDGERUNNERS : CYBERWARE;
        }
        return MISC;
    }
}
