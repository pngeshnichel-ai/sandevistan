package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;

/**
 * Уличная еда и напитки Найт-Сити из автоматов и лапшичных Cyberpunk 2077.
 */
public enum NightCityFoodType {
    // Напитки (быстрое употребление, стак до 16)
    NICOLA("nicola", true, 2, 0.30F, ChatFormatting.LIGHT_PURPLE),
    BROSEPH("broseph", true, 3, 0.40F, ChatFormatting.GOLD),
    REAL_WATER("real_water", true, 2, 0.30F, ChatFormatting.AQUA),

    // Синтетическая еда
    EEZYBEEF("eezybeef", false, 6, 0.90F, ChatFormatting.YELLOW),
    SCOP_BURGER("scop_burger", false, 8, 0.75F, ChatFormatting.GOLD),
    NIGHT_CITY_RAMEN("night_city_ramen", false, 10, 0.85F, ChatFormatting.RED);

    public final String itemId;
    public final boolean drink;
    public final int nutrition;
    public final float saturationModifier;
    public final ChatFormatting color;

    NightCityFoodType(String itemId, boolean drink, int nutrition, float saturationModifier, ChatFormatting color) {
        this.itemId = itemId;
        this.drink = drink;
        this.nutrition = nutrition;
        this.saturationModifier = saturationModifier;
        this.color = color;
    }
}
