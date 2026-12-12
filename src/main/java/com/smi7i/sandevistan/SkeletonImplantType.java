package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Три каноничных импланта категории «Скелет» (Skeleton) под 3 разных билда:
 * - RAM_RECOUP (Нетраннер): при получении урона режет текущие КД способностей/скриптов на 15%..35%
 *   (плюс возврат RAM) и даёт +10%..30% сопротивления электричеству/ЭМИ. Нагрузка: 4..10;
 * - DENSE_MARROW (Клинки / быстрый ближний бой): +15%..35% урона и +10%..25% скорости атаки,
 *   но каждый удар ближнего боя тратит на +15% больше выносливости/голода. Нагрузка: 8..16;
 * - EPIMORPHIC_SKELETON (Тяжёлый мили / Руки гориллы): +4..12 HP, +2..6 брони и +30%..80% сопротивления
 *   отбрасыванию. Нагрузка: 14..26.
 */
public enum SkeletonImplantType {
    RAM_RECOUP("ram_recoup", 4, 10, ChatFormatting.GREEN),
    DENSE_MARROW("dense_marrow", 8, 16, ChatFormatting.RED),
    EPIMORPHIC_SKELETON("epimorphic_skeleton", 14, 26, ChatFormatting.AQUA);

    public final String itemId;
    public final int minCapacity;
    public final int maxCapacity;
    public final ChatFormatting tooltipColor;

    SkeletonImplantType(String itemId, int minCapacity, int maxCapacity, ChatFormatting tooltipColor) {
        this.itemId = itemId;
        this.minCapacity = minCapacity;
        this.maxCapacity = maxCapacity;
        this.tooltipColor = tooltipColor;
    }

    /** Доля прогрессии тира: 0.0 на Уровне 1 -> 1.0 на Уровне 5++. */
    public static float tierProgress(@Nullable CyberwareTier tier) {
        if (tier == null) return 0.0F;
        return Math.max(0.0F, Math.min(1.0F, tier.ordinal() / 6.0F));
    }

    /** Точная нагрузка киберпсихоза на конкретном тире (Ур. 1 .. Ур. 5++). */
    public int capacityAtTier(@Nullable CyberwareTier tier) {
        float t = tierProgress(tier);
        return Math.round(minCapacity + (maxCapacity - minCapacity) * t);
    }

    // ===== Параметры RAM_RECOUP =====
    /** Снижение активных кулдаунов при получении урона: 0.15 .. 0.35 (15%..35%). */
    public static float ramRecoupCooldownTrim(@Nullable CyberwareTier tier) {
        return 0.15F + 0.20F * tierProgress(tier);
    }

    /** Сопротивление электрическому/ЭМИ-урону: 0.10 .. 0.30 (10%..30%). */
    public static float ramRecoupElectricRes(@Nullable CyberwareTier tier) {
        return 0.10F + 0.20F * tierProgress(tier);
    }

    // ===== Параметры DENSE_MARROW =====
    /** Бонус к урону в ближнем бою: 0.15 .. 0.35 (+15%..+35%). */
    public static float denseMarrowMeleeDamageBonus(@Nullable CyberwareTier tier) {
        return 0.15F + 0.20F * tierProgress(tier);
    }

    /** Бонус к скорости атаки: 0.10 .. 0.25 (+10%..+25%). */
    public static double denseMarrowAttackSpeedBonus(@Nullable CyberwareTier tier) {
        return 0.10 + 0.15 * tierProgress(tier);
    }

    /** Дополнительный расход голода/выносливости за удар ближнего боя (+15%). */
    public static final float DENSE_MARROW_EXHAUSTION_EXTRA = 0.15F;

    // ===== Параметры EPIMORPHIC_SKELETON =====
    /** Прибавка к максимальному здоровью: +4 .. +12 HP (+2..+6 сердец). */
    public static double epimorphicHealthBonus(@Nullable CyberwareTier tier) {
        return Math.round((4.0 + 8.0 * tierProgress(tier)) * 2.0) / 2.0;
    }

    /** Прибавка к броне: +2 .. +6 ед. */
    public static double epimorphicArmorBonus(@Nullable CyberwareTier tier) {
        return Math.round((2.0 + 4.0 * tierProgress(tier)) * 2.0) / 2.0;
    }

    /** Сопротивление отбрасыванию: 0.30 .. 0.80 (+30%..+80%). */
    public static double epimorphicKnockbackRes(@Nullable CyberwareTier tier) {
        return 0.30 + 0.50 * tierProgress(tier);
    }

    @Nullable
    public static SkeletonImplantType fromStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof SkeletonImplantItem item) {
            return item.getType();
        }
        return null;
    }
}
