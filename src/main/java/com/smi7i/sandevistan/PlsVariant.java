package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 4 готовых варианта «Системы запуска снарядов» (Projectile Launch System) для слота рук (Arms):
 * - PHYSICAL (12 ед.): взрыв 2.5f / 3.5f, сильный нокбэк, пробитие 40% брони и кровотечение при усилении;
 * - THERMAL  (14 ед.): взрыв 2.5f / 3.5f с поджогом блоков (createFire=true) и врагов на 5с;
 * - ELECTRIC (16 ед.): взрыв 2.5f / 3.5f, ЭМИ-оглушение и x1.5 урона по големам/механизмам/киборгам;
 * - MAINE    (24 ед., Культовая): «Ручная пушка Мейна» — мощный взрыв 4.5f / 6.0f, почти прямая баллистика,
 *   сильная ударная волна и накопление киберпсихоза при усиленном выстреле.
 */
public enum PlsVariant {
    PHYSICAL(
            "pls_physical", "pls.sandevistan.tag.physical", 12,
            2.5F, 3.5F, 18.0F, 24.0F, 180,
            0xFF9C28, 0xFFE29A, ChatFormatting.GOLD, false,
            Identifier.fromNamespaceAndPath("sandevistan", "pls_arm_physical")
    ),
    THERMAL(
            "pls_thermal", "pls.sandevistan.tag.thermal", 14,
            2.5F, 3.5F, 16.0F, 22.0F, 190,
            0xFF4E14, 0xFFB84C, ChatFormatting.RED, false,
            Identifier.fromNamespaceAndPath("sandevistan", "pls_arm_thermal")
    ),
    ELECTRIC(
            "pls_electric", "pls.sandevistan.tag.electric", 16,
            2.5F, 3.5F, 15.0F, 20.5F, 200,
            0x28E4FF, 0xB8F8FF, ChatFormatting.AQUA, false,
            Identifier.fromNamespaceAndPath("sandevistan", "pls_arm_electric")
    ),
    MAINE(
            "pls_maine", "pls.sandevistan.tag.maine", 24,
            4.5F, 6.0F, 32.0F, 42.0F, 170,
            0xFF1C3C, 0xF5C838, ChatFormatting.RED, true,
            Identifier.fromNamespaceAndPath("sandevistan", "pls_arm_maine")
    );

    public final String itemId;
    public final String tagKey;
    public final int capacityWeight;
    public final float baseExplosionPower;
    public final float chargedExplosionPower;
    public final float baseBonusDamage;
    public final float chargedBonusDamage;
    public final int baseCooldownTicks;
    public final int primaryColor;
    public final int glowColor;
    public final ChatFormatting tooltipColor;
    public final boolean iconic;
    public final Identifier armModel;

    PlsVariant(String itemId, String tagKey, int capacityWeight,
               float baseExplosionPower, float chargedExplosionPower,
               float baseBonusDamage, float chargedBonusDamage, int baseCooldownTicks,
               int primaryColor, int glowColor, ChatFormatting tooltipColor, boolean iconic,
               Identifier armModel) {
        this.itemId = itemId;
        this.tagKey = tagKey;
        this.capacityWeight = capacityWeight;
        this.baseExplosionPower = baseExplosionPower;
        this.chargedExplosionPower = chargedExplosionPower;
        this.baseBonusDamage = baseBonusDamage;
        this.chargedBonusDamage = chargedBonusDamage;
        this.baseCooldownTicks = baseCooldownTicks;
        this.primaryColor = primaryColor;
        this.glowColor = glowColor;
        this.tooltipColor = tooltipColor;
        this.iconic = iconic;
        this.armModel = armModel;
    }

    public String localizedTag() {
        return Component.translatable(this.tagKey).getString();
    }

    public float explosionPower(boolean charged) {
        return charged ? chargedExplosionPower : baseExplosionPower;
    }

    public float bonusDamage(boolean charged) {
        return charged ? chargedBonusDamage : baseBonusDamage;
    }

    @Nullable
    public static PlsVariant fromStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof PlsItem item) {
            return item.getVariant();
        }
        return null;
    }

    public static PlsVariant byOrdinal(int ord) {
        PlsVariant[] vals = values();
        return (ord >= 0 && ord < vals.length) ? vals[ord] : PHYSICAL;
    }
}
