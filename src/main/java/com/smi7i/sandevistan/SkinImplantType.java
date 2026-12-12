package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Три подкожных броневых импланта категории «Кожа» (Integumentary System) под 3 разных билда:
 * - COGNITIVE_MESH (Нетраннер): +3 базовой брони; при Кибердеке и RAM < 50% включает энергощит (+6 брони, +2 твёрдости);
 * - CARAPACE (Ближник / Танк): +6 брони, +2 твёрдости брони, +0.3 сопротивления отбрасыванию;
 * - NANO_PLATING (Клинки / Подвижность): +4 брони, 15% пассивный рикошет снарядов и 100% на 1.5с после рывка/Lunge.
 */
public enum SkinImplantType {
    COGNITIVE_MESH(
            "cognitive_mesh",
            14,
            3.0,
            0.0,
            0.0,
            ChatFormatting.GREEN
    ),
    CARAPACE(
            "carapace",
            22,
            6.0,
            2.0,
            0.3,
            ChatFormatting.GRAY
    ),
    NANO_PLATING(
            "nano_plating",
            16,
            4.0,
            0.0,
            0.0,
            ChatFormatting.RED
    );

    public final String itemId;
    public final int capacityWeight;
    public final double baseArmor;
    public final double baseToughness;
    public final double knockbackResistance;
    public final ChatFormatting tooltipColor;

    SkinImplantType(String itemId, int capacityWeight, double baseArmor, double baseToughness,
                    double knockbackResistance, ChatFormatting tooltipColor) {
        this.itemId = itemId;
        this.capacityWeight = capacityWeight;
        this.baseArmor = baseArmor;
        this.baseToughness = baseToughness;
        this.knockbackResistance = knockbackResistance;
        this.tooltipColor = tooltipColor;
    }

    @Nullable
    public static SkinImplantType fromStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof SkinImplantItem item) {
            return item.getType();
        }
        return null;
    }
}
