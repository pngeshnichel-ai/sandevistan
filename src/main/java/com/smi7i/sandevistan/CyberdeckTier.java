package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Два тира Кибердек (Cyberdeck) для слота спины (Back / ОС):
 * - PARALINE («Милитех Паралайн»): 8 ячеек RAM, базовая скорость восстановления RAM;
 * - RIPPLER («Тетратроник Рипплер»): 12 ячеек RAM, +30% к регену RAM и +25% к урону боевыми скриптами.
 */
public enum CyberdeckTier {
    PARALINE(
            "cyberdeck_paraline",
            "hud.sandevistan.cyberdeck.paraline",
            8,
            0.55F,
            1.00F,
            0x2AE8D0,
            0x39FF9A,
            ChatFormatting.AQUA,
            Identifier.fromNamespaceAndPath("sandevistan", "cyberdeck_paraline_glow")
    ),
    RIPPLER(
            "cyberdeck_rippler",
            "hud.sandevistan.cyberdeck.rippler",
            12,
            0.715F,
            1.25F,
            0xB84CFF,
            0x3CEBFF,
            ChatFormatting.LIGHT_PURPLE,
            Identifier.fromNamespaceAndPath("sandevistan", "cyberdeck_rippler_glow")
    ),
    CAPRI(
            "cyberdeck_capri",
            "hud.sandevistan.cyberdeck.capri",
            14,
            0.85F,
            1.35F,
            0xFF2244,
            0xF5C838,
            ChatFormatting.RED,
            Identifier.fromNamespaceAndPath("sandevistan", "cyberdeck_capri_glow")
    );

    public final String itemId;
    public final String hudNameKey;
    public final int maxRam;
    public final float ramRegenPerSec;
    public final float combatDamageMult;
    public final int primaryColor;
    public final int accentColor;
    public final ChatFormatting tooltipColor;
    public final Identifier glowModel;

    CyberdeckTier(String itemId, String hudNameKey, int maxRam, float ramRegenPerSec,
                  float combatDamageMult, int primaryColor, int accentColor,
                  ChatFormatting tooltipColor, Identifier glowModel) {
        this.itemId = itemId;
        this.hudNameKey = hudNameKey;
        this.maxRam = maxRam;
        this.ramRegenPerSec = ramRegenPerSec;
        this.combatDamageMult = combatDamageMult;
        this.primaryColor = primaryColor;
        this.accentColor = accentColor;
        this.tooltipColor = tooltipColor;
        this.glowModel = glowModel;
    }

    public String localizedHudName() {
        return Component.translatable(this.hudNameKey).getString();
    }

    @Nullable
    public static CyberdeckTier fromStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof CyberdeckItem item) {
            return item.getTier();
        }
        return null;
    }
}
