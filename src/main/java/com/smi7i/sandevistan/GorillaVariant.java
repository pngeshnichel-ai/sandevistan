package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Три вариации Рук гориллы (Gorilla Arms) для слота рук (Arms):
 * - PHYSICAL: максимальный базовый урон (+10.5), сильное отбрасывание (+1.6) и пробитие брони;
 * - THERMAL: раскалённые костяшки с оранжевым emissive-свечением, +8.5 урона, поджиг и огненная ударная волна;
 * - ELECTRIC: неоново-голубые энергоузлы с синим emissive-свечением, +8.5 урона, оглушение и цепной разряд при Power Slam.
 */
public enum GorillaVariant {
    PHYSICAL(
            "gorilla_arms",
            10.5,
            1.6,
            15.0F,
            false,
            0xD6E0EB,
            0xFF5252,
            ChatFormatting.WHITE,
            Identifier.fromNamespaceAndPath("sandevistan", "gorilla_arm_gauntlet"),
            null
    ),
    THERMAL(
            "gorilla_arms_thermal",
            8.5,
            1.1,
            13.0F,
            true,
            0xFF6A1A,
            0xFFF2A0,
            ChatFormatting.GOLD,
            Identifier.fromNamespaceAndPath("sandevistan", "gorilla_arm_gauntlet_thermal"),
            Identifier.fromNamespaceAndPath("sandevistan", "gorilla_arm_gauntlet_thermal_glow")
    ),
    ELECTRIC(
            "gorilla_arms_electric",
            8.5,
            1.1,
            13.0F,
            true,
            0x28D8FF,
            0xB8F8FF,
            ChatFormatting.AQUA,
            Identifier.fromNamespaceAndPath("sandevistan", "gorilla_arm_gauntlet_electric"),
            Identifier.fromNamespaceAndPath("sandevistan", "gorilla_arm_gauntlet_electric_glow")
    );

    public final String itemId;
    public final double damageBonus;
    public final double knockbackBonus;
    public final float slamDamage;
    public final boolean hasGlow;
    public final int hudColor;
    public final int hudPeakColor;
    public final ChatFormatting tooltipColor;
    public final Identifier gauntletModel;
    @Nullable
    public final Identifier gauntletGlowModel;

    GorillaVariant(String itemId, double damageBonus, double knockbackBonus, float slamDamage,
                   boolean hasGlow, int hudColor, int hudPeakColor, ChatFormatting tooltipColor,
                   Identifier gauntletModel, @Nullable Identifier gauntletGlowModel) {
        this.itemId = itemId;
        this.damageBonus = damageBonus;
        this.knockbackBonus = knockbackBonus;
        this.slamDamage = slamDamage;
        this.hasGlow = hasGlow;
        this.hudColor = hudColor;
        this.hudPeakColor = hudPeakColor;
        this.tooltipColor = tooltipColor;
        this.gauntletModel = gauntletModel;
        this.gauntletGlowModel = gauntletGlowModel;
    }

    @Nullable
    public static GorillaVariant fromStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof GorillaArmsItem item) {
            return item.getVariant();
        }
        return null;
    }

    public static GorillaVariant byOrdinal(int ord) {
        GorillaVariant[] vals = values();
        return (ord >= 0 && ord < vals.length) ? vals[ord] : PHYSICAL;
    }
}
