package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Три вариации Моноструны (Monowire) для слота рук (Arms):
 * - PHYSICAL: классическая оранжево-красная лазерная нить, высокий режущий урон и увеличенный крит при высоком заряде;
 * - THERMAL: раскалённая огненная нить, поджиг всех задетых целей и огненные искры по дуге взмаха;
 * - ELECTRIC: неоново-голубая энергонить, оглушение (Slowness + Mining Fatigue) и искры разряда по дуге.
 */
public enum MonowireVariant {
    PHYSICAL(
            "monowire",
            10.0F,
            1.45F,
            0xFFD0A8,
            0xFF3E18,
            0xFF5228,
            0xFFF2C8,
            ChatFormatting.RED,
            Identifier.fromNamespaceAndPath("sandevistan", "monowire_emitter"),
            Identifier.fromNamespaceAndPath("sandevistan", "monowire_emitter_glow")
    ),
    THERMAL(
            "monowire_thermal",
            8.5F,
            1.20F,
            0xFFF8B8,
            0xFF6A00,
            0xFF7A14,
            0xFFF5A8,
            ChatFormatting.GOLD,
            Identifier.fromNamespaceAndPath("sandevistan", "monowire_emitter_thermal"),
            Identifier.fromNamespaceAndPath("sandevistan", "monowire_emitter_thermal_glow")
    ),
    ELECTRIC(
            "monowire_electric",
            8.5F,
            1.20F,
            0xE8FFFF,
            0x1CD4FF,
            0x28D8FF,
            0xCCFFFF,
            ChatFormatting.AQUA,
            Identifier.fromNamespaceAndPath("sandevistan", "monowire_emitter_electric"),
            Identifier.fromNamespaceAndPath("sandevistan", "monowire_emitter_electric_glow")
    );

    public final String itemId;
    public final float baseDamage;
    public final float highChargeCritMult;
    public final int wireCoreColor;
    public final int wireGlowColor;
    public final int hudColor;
    public final int hudPeakColor;
    public final ChatFormatting tooltipColor;
    public final Identifier emitterModel;
    public final Identifier emitterGlowModel;

    MonowireVariant(String itemId, float baseDamage, float highChargeCritMult,
                    int wireCoreColor, int wireGlowColor, int hudColor, int hudPeakColor,
                    ChatFormatting tooltipColor, Identifier emitterModel, Identifier emitterGlowModel) {
        this.itemId = itemId;
        this.baseDamage = baseDamage;
        this.highChargeCritMult = highChargeCritMult;
        this.wireCoreColor = wireCoreColor;
        this.wireGlowColor = wireGlowColor;
        this.hudColor = hudColor;
        this.hudPeakColor = hudPeakColor;
        this.tooltipColor = tooltipColor;
        this.emitterModel = emitterModel;
        this.emitterGlowModel = emitterGlowModel;
    }

    @Nullable
    public static MonowireVariant fromStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof MonowireItem item) {
            return item.getVariant();
        }
        return null;
    }

    public static MonowireVariant byOrdinal(int ord) {
        MonowireVariant[] vals = values();
        return (ord >= 0 && ord < vals.length) ? vals[ord] : PHYSICAL;
    }
}
