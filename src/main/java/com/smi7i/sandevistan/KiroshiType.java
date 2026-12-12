package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 4 модели глазных имплантов оптики «Кироси» (слот Голова / Оптика):
 * - BASIC («Оптика «Кироси»», 3%): базовый сканер, подсветка и зум 2x–4x;
 * - SENTRY («Кироси «Часовой»», 5% — Нетраннер): скан/взлом до 36м, редстоун/TNT сквозь стены, +25% реген RAM в сканере;
 * - ORACLE («Кироси «Оракул»», 6% — Ближник): скан мобов в радиусе 20м на 15с после выхода + приоритетная цель (+10% ближний урон);
 * - BASILISK («Кироси «Василиск»», 6% — Клинки): мощный зум до 8x, +20% шанс крита в ближнем бою, -20% КД Lunge Клинков Богомола.
 */
public enum KiroshiType {
    BASIC(
            "kiroshi_optics",
            3,
            18.5,
            24.0,
            new float[]{1.0F, 2.0F, 4.0F},
            0x2AE0C0,
            0xE63442,
            ChatFormatting.AQUA,
            "hud.sandevistan.kiroshi.tag.basic"
    ),
    SENTRY(
            "kiroshi_sentry",
            5,
            36.0,
            36.0,
            new float[]{1.0F, 2.0F, 4.0F},
            0xFF2E54,
            0xFF2E54,
            ChatFormatting.RED,
            "hud.sandevistan.kiroshi.tag.sentry"
    ),
    ORACLE(
            "kiroshi_oracle",
            6,
            18.5,
            24.0,
            new float[]{1.0F, 2.0F, 4.0F},
            0xD8E858,
            0xE8C84A,
            ChatFormatting.GOLD,
            "hud.sandevistan.kiroshi.tag.oracle"
    ),
    BASILISK(
            "kiroshi_basilisk",
            6,
            18.5,
            24.0,
            new float[]{1.0F, 2.0F, 4.0F, 8.0F},
            0xFFD028,
            0xFFD028,
            ChatFormatting.YELLOW,
            "hud.sandevistan.kiroshi.tag.basilisk"
    );

    public final String itemId;
    public final int capacityWeight;
    public final double quickhackRange;
    public final double dataScanRange;
    public final float[] zoomLevels;
    public final int visorRgb;
    public final int scannerFrameRgb;
    public final ChatFormatting tooltipColor;
    public final String hudTagKey;

    KiroshiType(
            String itemId,
            int capacityWeight,
            double quickhackRange,
            double dataScanRange,
            float[] zoomLevels,
            int visorRgb,
            int scannerFrameRgb,
            ChatFormatting tooltipColor,
            String hudTagKey
    ) {
        this.itemId = itemId;
        this.capacityWeight = capacityWeight;
        this.quickhackRange = quickhackRange;
        this.dataScanRange = dataScanRange;
        this.zoomLevels = zoomLevels;
        this.visorRgb = visorRgb;
        this.scannerFrameRgb = scannerFrameRgb;
        this.tooltipColor = tooltipColor;
        this.hudTagKey = hudTagKey;
    }

    public String localizedHudTag() {
        return Component.translatable(hudTagKey).getString();
    }

    public float maxZoom() {
        return zoomLevels[zoomLevels.length - 1];
    }

    @Nullable
    public static KiroshiType fromStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof KiroshiItem item) {
            return item.getType();
        }
        return null;
    }
}
