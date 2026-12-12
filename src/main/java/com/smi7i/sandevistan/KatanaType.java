package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 4 катаны SandevCraft (синергия с Сандевистаном и «Высокоплотным костным мозгом»):
 * - REGULAR (Катана): высокая скорость атаки, крафтится и улучшается Tier 1..5++; +25% урона в Сандевистане + неоновый след;
 * - SATORI (Культовая «Сатори»): сниженный базовый урон, но 2.5x крит в падении и 3.0x крит в активном Сандевистане;
 * - BYAKKO (Культовая «Бякко»): рывок к ближайшей цели (5 бл.) при ударе/ПКМ в Сандевистане + ускорение серии атак;
 * - THERMAL (Культовая Термокатана): поджигает врагов на 5с, доп. огненный урон по бронированным целям + пламя при взмахе.
 */
public enum KatanaType {
    REGULAR("katana", false, 3.0F, -1.85F, 0x2CE8F5, ChatFormatting.AQUA),
    SATORI("katana_satori", true, 1.5F, -1.80F, 0xE6F2FF, ChatFormatting.GOLD),
    BYAKKO("katana_byakko", true, 3.0F, -1.75F, 0xFFD43B, ChatFormatting.GOLD),
    THERMAL("katana_thermal", true, 3.0F, -1.85F, 0xFF6B28, ChatFormatting.GOLD);

    public final String itemId;
    public final boolean iconic;
    public final float damageBonus;
    public final float attackSpeedMod;
    public final int neonColor;
    public final ChatFormatting color;

    KatanaType(String itemId, boolean iconic, float damageBonus, float attackSpeedMod,
               int neonColor, ChatFormatting color) {
        this.itemId = itemId;
        this.iconic = iconic;
        this.damageBonus = damageBonus;
        this.attackSpeedMod = attackSpeedMod;
        this.neonColor = neonColor;
        this.color = color;
    }

    @Nullable
    public static KatanaType fromStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof KatanaItem item) {
            return item.getType();
        }
        return null;
    }
}
