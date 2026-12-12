package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Три вариации Клинков Богомола «Арасака» для слота рук (Arms):
 * - PHYSICAL: стальное/хромированное лезвие без свечения, повышенный чистый урон (+10.0) и кровотечение/ослабление;
 * - THERMAL: оранжевое emissive-свечение кромки, +8.0 урона, поджиг цели и огненные партиклы;
 * - ELECTRIC: ярко-голубое emissive-свечение кромки, +8.0 урона, искры разряда и краткое оглушение.
 */
public enum MantisVariant {
    PHYSICAL(
            "mantis_blades",
            10.0,
            14.0F,
            8.5F,
            false,
            0xD6E0EB,
            0xFF424E,
            ChatFormatting.WHITE,
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_base_physical"),
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_arm_physical"),
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_edge_physical"),
            null
    ),
    THERMAL(
            "mantis_blades_thermal",
            8.0,
            12.0F,
            7.0F,
            true,
            0xFF6A1A,
            0xFFF2A0,
            ChatFormatting.GOLD,
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_base"),
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_arm"),
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_edge"),
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_edge_glow")
    ),
    ELECTRIC(
            "mantis_blades_electric",
            8.0,
            12.0F,
            7.0F,
            true,
            0x28D8FF,
            0xB8F8FF,
            ChatFormatting.AQUA,
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_base_electric"),
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_arm_electric"),
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_edge_electric"),
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blade_edge_electric_glow")
    );

    public final String itemId;
    public final double damageBonus;
    public final float lungeDamage;
    public final float lungeCleaveDamage;
    public final boolean hasGlow;
    public final int hudColor;
    public final int hudPeakColor;
    public final ChatFormatting tooltipColor;
    public final Identifier baseModel;
    public final Identifier armModel;
    public final Identifier edgeModel;
    @Nullable
    public final Identifier edgeGlowModel;

    MantisVariant(String itemId, double damageBonus, float lungeDamage, float lungeCleaveDamage,
                  boolean hasGlow, int hudColor, int hudPeakColor, ChatFormatting tooltipColor,
                  Identifier baseModel, Identifier armModel, Identifier edgeModel,
                  @Nullable Identifier edgeGlowModel) {
        this.itemId = itemId;
        this.damageBonus = damageBonus;
        this.lungeDamage = lungeDamage;
        this.lungeCleaveDamage = lungeCleaveDamage;
        this.hasGlow = hasGlow;
        this.hudColor = hudColor;
        this.hudPeakColor = hudPeakColor;
        this.tooltipColor = tooltipColor;
        this.baseModel = baseModel;
        this.armModel = armModel;
        this.edgeModel = edgeModel;
        this.edgeGlowModel = edgeGlowModel;
    }

    @Nullable
    public static MantisVariant fromStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof MantisBladesItem item) {
            return item.getVariant();
        }
        return null;
    }
}
