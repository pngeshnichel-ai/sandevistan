package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CyberdeckTier;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.QuickhackType;
import com.smi7i.sandevistan.SandevistanManager;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Две шкалы в левом нижнем углу:
 *  - SANDEVISTAN — зелёный заряд: убывает за 10 секунд работы, восстанавливается при остывании;
 *  - КИБЕРПСИХОЗ — красная, из трёх делений (перегревы подряд); во время приступа горит и убывает.
 * При перегреве дёргаются вместе с остальным HUD.
 */
public class SandevistanBars {
    // ===== Настройки =====
    private static final int MARGIN_X = 8;
    private static final int MARGIN_BOTTOM = 10;
    private static final int BAR_WIDTH = 100;
    private static final int BAR_HEIGHT = 5;
    private static final int GREEN = 0x39FF6A;
    private static final int GREEN_DARK = 0x158A35;
    private static final int RED = 0xFF3040;
    private static final int RED_DARK = 0x8A1020;
    /** Цвет голографической панели под шкалами. */
    private static final int PANEL_COLOR = 0x2AE0C0;

    public static void init() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("sandevistan", "bars"), SandevistanBars::render);
    }

    /** X-координата правого края панели ОС (Сандевистан / Кибердека) или левый отступ, если ОС не отображается. */
    public static int getPanelRightEdgeX(Minecraft mc) {
        if (mc.player == null) return MARGIN_X;
        ItemStack back = mc.player.getAttachedOrCreate(ModAttachments.IMPLANT);
        boolean hasSandevistan = SandevistanManager.isAnySandevistan(back);
        CyberdeckTier deck = CyberdeckTier.fromStack(back);
        boolean psychosis = ClientSandevistanState.psychosis();
        if (!hasSandevistan && deck == null && !psychosis && !ClientSandevistanState.active) return MARGIN_X;
        Font font = mc.font;
        String defrag = defragLine();
        int immuno = ModAttachments.immunoblockerTicks(mc.player);
        String psyAlert = Component.translatable("hud.sandevistan.bars.psychosis_alert").getString();
        int contentW = Math.max(BAR_WIDTH, Math.max(font.width("SANDEVISTAN // COOLING"), font.width(psyAlert)));
        if (deck != null) {
            contentW = Math.max(contentW, font.width(deck.localizedHudName()));
            contentW = Math.max(contentW, deck.maxRam * 9 + 6);
        }
        if (defrag != null) contentW = Math.max(contentW, font.width(defrag));
        if (immuno > 0) contentW = Math.max(contentW, font.width(Component.translatable("hud.sandevistan.bars.immunoblocker", 60).getString()));
        return MARGIN_X + contentW + 12;
    }

    /**
     * Возвращает экранные границы [x0, y0, x1, y1] левой нижней панели RAM / Киберпсихоза
     * (или null, если панель сейчас не отображается) — используется Desktop Pet Капри для посадки на виджет.
     */
    public static int[] getPanelBounds(Minecraft mc) {
        if (mc == null || mc.player == null) return null;
        ItemStack back = mc.player.getAttachedOrCreate(ModAttachments.IMPLANT);
        boolean hasSandevistan = SandevistanManager.isAnySandevistan(back);
        CyberdeckTier deck = CyberdeckTier.fromStack(back);
        boolean psychosis = ClientSandevistanState.psychosis();
        if (!hasSandevistan && deck == null && !psychosis && !ClientSandevistanState.active) return null;

        Font font = mc.font;
        int h = mc.getWindow().getGuiScaledHeight();
        boolean showDeck = deck != null && !ClientSandevistanState.active;

        String defrag = defragLine();
        int immunoTicks = ModAttachments.immunoblockerTicks(mc.player);
        String immunoLine = immunoTicks > 0 ? Component.translatable("hud.sandevistan.bars.immunoblocker", (immunoTicks + 19) / 20).getString() : null;
        int extra = (defrag != null ? 11 : 0) + (immunoLine != null ? 10 : 0);
        int psyY = h - MARGIN_BOTTOM - BAR_HEIGHT - extra;
        int topBlockY = showDeck ? (psyY - BAR_HEIGHT - 27) : (psyY - BAR_HEIGHT - 16);

        String psyAlert = Component.translatable("hud.sandevistan.bars.psychosis_alert").getString();
        int contentW = Math.max(BAR_WIDTH, Math.max(font.width("SANDEVISTAN // COOLING"), font.width(psyAlert)));
        if (showDeck) {
            contentW = Math.max(contentW, font.width(deck.localizedHudName()));
            contentW = Math.max(contentW, deck.maxRam * 9 + 6);
        }
        if (defrag != null) contentW = Math.max(contentW, font.width(defrag));
        if (immunoLine != null) contentW = Math.max(contentW, font.width(immunoLine));

        return new int[] {
                MARGIN_X - 6,
                topBlockY - 15,
                MARGIN_X + contentW + 6,
                psyY + BAR_HEIGHT + 6 + extra
        };
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        if (com.smi7i.sandevistan.client.mech.MechShowdownClient.hideHud()) return; // «Последний бой» — интерфейс скрыт
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ItemStack back = mc.player.getAttachedOrCreate(ModAttachments.IMPLANT);
        boolean hasSandevistan = SandevistanManager.isAnySandevistan(back);
        boolean isDavid = SandevistanManager.isDavidSandevistan(back);
        CyberdeckTier deck = CyberdeckTier.fromStack(back);
        boolean psychosis = ClientSandevistanState.psychosis();
        if (!hasSandevistan && deck == null && !psychosis && !ClientSandevistanState.active) return;

        float partial = deltaTracker.getGameTimeDeltaPartialTick(true);
        float glitch = SandevistanGlitchHud.strength(partial);
        graphics.pose().pushMatrix();
        if (glitch > 0.02F) {
            SandevistanHudDistortion.distort(graphics, glitch, 0x5A4D);
        }
        try {
            Font font = mc.font;
            int h = mc.getWindow().getGuiScaledHeight();
            long time = System.currentTimeMillis();
            boolean showDeck = deck != null && !ClientSandevistanState.active;

            String defrag = defragLine();
            int immunoTicks = ModAttachments.immunoblockerTicks(mc.player);
            String immunoLine = immunoTicks > 0 ? Component.translatable("hud.sandevistan.bars.immunoblocker", (immunoTicks + 19) / 20).getString() : null;
            int extra = (defrag != null ? 11 : 0) + (immunoLine != null ? 10 : 0);
            int psyY = h - MARGIN_BOTTOM - BAR_HEIGHT - extra;
            int topBlockY = showDeck ? (psyY - BAR_HEIGHT - 27) : (psyY - BAR_HEIGHT - 16);
            float alpha = HoloUi.flicker(time, 3);
            String psyAlert = Component.translatable("hud.sandevistan.bars.psychosis_alert").getString();
            int contentW = Math.max(BAR_WIDTH, Math.max(font.width("SANDEVISTAN // COOLING"), font.width(psyAlert)));
            if (showDeck) {
                contentW = Math.max(contentW, font.width(deck.localizedHudName()));
                contentW = Math.max(contentW, deck.maxRam * 9 + 6);
            }
            if (defrag != null) contentW = Math.max(contentW, font.width(defrag));
            if (immunoLine != null) contentW = Math.max(contentW, font.width(immunoLine));

            boolean davidOverload = ModAttachments.isDavidOverload(mc.player);
            int panelCol = davidOverload ? RED : (showDeck ? deck.primaryColor : (isDavid ? 0xFFE030 : PANEL_COLOR));

            HoloUi.begin(graphics, MARGIN_X, psyY, HoloUi.TILT);
            try {
                HoloUi.panel(graphics, MARGIN_X - 6, topBlockY - 15, MARGIN_X + contentW + 6, psyY + BAR_HEIGHT + 6 + extra,
                        panelCol, alpha * 0.8F);
                if (showDeck) {
                    drawCyberdeckRam(graphics, font, MARGIN_X, topBlockY, contentW, deck, partial, time, alpha);
                } else {
                    drawSandevistan(graphics, font, MARGIN_X, topBlockY, isDavid, davidOverload, partial, time, alpha);
                }
                drawPsychosis(graphics, font, MARGIN_X, psyY, time, alpha);
                int subY = psyY + BAR_HEIGHT + 3;
                if (immunoLine != null) {
                    HoloUi.text(graphics, font, immunoLine, MARGIN_X, subY, 0x2CE8F5, alpha * 0.92F);
                    subY += 10;
                }
                if (defrag != null) {
                    boolean ready = ClientSandevistanState.defragReady();
                    float blink = ready && (time / 400) % 2 == 0 ? 1.0F : 0.75F;
                    HoloUi.text(graphics, font, defrag, MARGIN_X, subY, ready ? 0x39FF6A : 0x9AB8B0, alpha * blink);
                }
            } finally {
                graphics.pose().popMatrix();
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    /** Панель Кибердеки: ячейки RAM (заполненные / заряжающаяся / пустые), скорость регена и выбранный скрипт. */
    private static void drawCyberdeckRam(GuiGraphicsExtractor g, Font font, int x, int y, int contentW,
                                         CyberdeckTier deck, float partial, long time, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        int max = com.smi7i.sandevistan.CyberdeckServer.maxRam(mc.player, deck);
        float ram = Mth.clamp(CyberdeckClient.getRam(partial), 0.0F, max);
        int fullCells = Mth.floor(ram + 0.001F);
        float frac = Mth.clamp(ram - fullCells, 0.0F, 1.0F);
        boolean flashRed = CyberdeckClient.isRamFlashing() && (time / 75) % 2 == 0;
        int col = flashRed ? RED : deck.primaryColor;
        int acc = flashRed ? 0xFF8088 : deck.accentColor;

        // Верхняя строка: RAM X/Y + скорость регенерации с учётом перков
        float regen = deck.ramRegenPerSec * com.smi7i.sandevistan.PerkManager.ramRegenMultiplier(mc.player);
        String header = Component.translatable("hud.sandevistan.bars.ram", fullCells, max, String.format(Locale.ROOT, "%.2f", regen)).getString();
        HoloUi.text(g, font, header, x, y - 11, acc, alpha);

        // Ряд ячеек RAM (с учётом +1/+2 от «Расширения буфера»)
        int gap = 2;
        int cellW = Math.max(5, (contentW - gap * (max - 1)) / max);
        int cellH = 7;
        for (int i = 0; i < max; i++) {
            int cx = x + i * (cellW + gap);
            g.fill(cx, y, cx + cellW, y + cellH, HoloUi.argb(0.45F * alpha, 0x050A0E));
            int border = HoloUi.argb((i < fullCells ? 0.90F : 0.35F) * alpha, col);
            g.fill(cx, y, cx + cellW, y + 1, border);
            g.fill(cx, y + cellH - 1, cx + cellW, y + cellH, border);
            g.fill(cx, y, cx + 1, y + cellH, border);
            g.fill(cx + cellW - 1, y, cx + cellW, y + cellH, border);

            if (i < fullCells) {
                HoloUi.glow(g, cx + 1, y + 1, cx + cellW - 1, y + cellH - 1, col, 0.14F * alpha, 2);
                g.fillGradient(cx + 1, y + 1, cx + cellW - 1, y + cellH - 1,
                        HoloUi.argb(0.92F * alpha, acc), HoloUi.argb(0.82F * alpha, col));
            } else if (i == fullCells && frac > 0.04F) {
                int fillH = Math.max(1, Math.round((cellH - 2) * frac));
                g.fill(cx + 1, y + cellH - 1 - fillH, cx + cellW - 1, y + cellH - 1,
                        HoloUi.argb(0.60F * alpha, col));
            }
        }

        // Компактная строка выбранного скрипта (для наглядности и синергии с Моноструной)
        QuickhackType sel = CyberdeckClient.getSelectedQuickhack();
        String scriptLine = "▸ " + sel.localizedName() + " [" + sel.ramCost + " RAM]";
        g.pose().pushMatrix();
        g.pose().translate(x, y + cellH + 3);
        g.pose().scale(0.75F, 0.75F);
        HoloUi.text(g, font, scriptLine, 0, 0, sel.color, 0.92F * alpha);
        g.pose().popMatrix();
    }

    /** «ОЧИСТКА ЧЕРЕЗ 2:31» / «[N] ОЧИСТИТЬ ПАМЯТЬ», или null, если ячейки пустые или идёт приступ. */
    private static String defragLine() {
        if (ClientSandevistanState.streak <= 0 || ClientSandevistanState.psychosis()) return null;
        if (ClientSandevistanState.defragReady()) {
            return Component.translatable("hud.sandevistan.bars.defrag_ready", com.smi7i.sandevistan.client.HoloUi.key(SandevistanInputClient.DEFRAG)).getString();
        }
        int s = (ClientSandevistanState.defragTicks + 19) / 20;
        return Component.translatable("hud.sandevistan.bars.defrag_wait", String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)).getString();
    }

    private static void drawSandevistan(GuiGraphicsExtractor g, Font font, int x, int y,
                                        boolean isDavid, boolean davidOverload, float partial, long time, float alpha) {
        float energy = Mth.clamp(ClientSandevistanState.energyForFrame(partial), 0.0F, 1.0F);
        boolean active = ClientSandevistanState.active;
        boolean charging = ClientSandevistanState.holdTicks > 0;
        boolean recharging = ClientSandevistanState.recharging();

        String label;
        int labelCol;
        if (isDavid) {
            if (davidOverload) {
                label = Component.translatable("hud.sandevistan.bars.david_overload").getString();
                labelCol = (time / 140) % 2 == 0 ? RED : 0xFFE030;
            } else if (active) {
                label = "EDGERUNNER // ON [∞]";
                labelCol = 0x39FF88;
            } else {
                label = recharging ? "EDGERUNNER // SYNC" : "EDGERUNNER // READY";
                labelCol = recharging ? GREEN_DARK : 0xFFE030;
            }
        } else {
            label = active ? "SANDEVISTAN " + (int) Math.ceil(energy * 10) + "s"
                    : charging ? "SANDEVISTAN ..." : recharging ? "SANDEVISTAN // COOLING" : "SANDEVISTAN // READY";
            labelCol = recharging ? GREEN_DARK : GREEN;
        }
        HoloUi.text(g, font, label, x, y - 10, labelCol, alpha);

        int barMain = davidOverload ? RED : (isDavid ? 0x39FF88 : GREEN);
        int barDark = davidOverload ? RED_DARK : (isDavid ? 0xE8C820 : GREEN_DARK);
        frame(g, x, y, recharging ? GREEN_DARK : barMain, alpha);
        int fillW = Math.round((BAR_WIDTH - 2) * energy);
        if (fillW > 0) {
            float brightness = 1.0F;
            if (charging) brightness = 0.6F + 0.4F * ClientSandevistanState.chargeProgress();
            if ((active && !isDavid && energy < 0.25F) || davidOverload) {
                brightness = 0.55F + 0.45F * (0.5F + 0.5F * Mth.sin(time / 70.0F));
            }
            int top = scale(recharging ? GREEN_DARK : barMain, brightness);
            int bottom = scale(barDark, brightness);
            HoloUi.glow(g, x + 1, y + 1, x + 1 + fillW, y + BAR_HEIGHT - 1, top, HoloUi.GLOW * alpha, 3);
            g.fillGradient(x + 1, y + 1, x + 1 + fillW, y + BAR_HEIGHT - 1,
                    HoloUi.argb(0.85F * alpha, top), HoloUi.argb(0.85F * alpha, bottom));
            g.fill(x + 1, y + 1, x + 1 + fillW, y + 2, 0x50FFFFFF); // блик сверху
        }
    }

    private static void drawPsychosis(GuiGraphicsExtractor g, Font font, int x, int y, long time, float alpha) {
        boolean psychosis = ClientSandevistanState.psychosis();
        int streak = Math.min(ClientSandevistanState.streak, SandevistanManager.PSYCHOSIS_STREAK);

        String label = psychosis
                ? Component.translatable("hud.sandevistan.bars.psychosis_alert").getString()
                : Component.translatable("hud.sandevistan.bars.psychosis", streak, SandevistanManager.PSYCHOSIS_STREAK).getString();
        int labelColor = psychosis && (time / 150) % 2 == 0 ? 0xFFFFFF : RED;
        HoloUi.text(g, font, label, x, y - 10, labelColor, alpha);

        frame(g, x, y, RED, alpha);
        int inner = BAR_WIDTH - 2;
        if (psychosis) {
            // Во время приступа — сплошная полоса, пульсирует и убывает до конца приступа.
            float left = ClientSandevistanState.psychosisTicks / (float) SandevistanManager.PSYCHOSIS_TICKS;
            float pulse = 0.65F + 0.35F * (0.5F + 0.5F * Mth.sin(time / 90.0F));
            int fillW = Math.round(inner * Mth.clamp(left, 0.0F, 1.0F));
            HoloUi.glow(g, x + 1, y + 1, x + 1 + fillW, y + BAR_HEIGHT - 1, RED, HoloUi.GLOW * alpha * pulse, 3);
            g.fillGradient(x + 1, y + 1, x + 1 + fillW, y + BAR_HEIGHT - 1,
                    HoloUi.argb(0.85F * alpha, scale(RED, pulse)), HoloUi.argb(0.85F * alpha, scale(RED_DARK, pulse)));
        } else {
            // Три деления: каждое — один перегрев подряд.
            int segments = SandevistanManager.PSYCHOSIS_STREAK;
            int gap = 2;
            int segW = (inner - gap * (segments - 1)) / segments;
            for (int i = 0; i < segments; i++) {
                int sx = x + 1 + i * (segW + gap);
                int color = i < streak ? RED : 0x301010;
                int dark = i < streak ? RED_DARK : 0x200808;
                if (i < streak) HoloUi.glow(g, sx, y + 1, sx + segW, y + BAR_HEIGHT - 1, RED, HoloUi.GLOW * alpha, 3);
                g.fillGradient(sx, y + 1, sx + segW, y + BAR_HEIGHT - 1, HoloUi.argb(0.85F * alpha, color), HoloUi.argb(0.85F * alpha, dark));
            }
        }
    }

    /** Полупрозрачный фон и тонкая светящаяся рамка шкалы. */
    private static void frame(GuiGraphicsExtractor g, int x, int y, int rgb, float alpha) {
        g.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, HoloUi.argb(0.45F * alpha, 0x000000));
        int border = HoloUi.argb(0.6F * alpha, rgb);
        g.fill(x - 1, y - 1, x + BAR_WIDTH + 1, y, border);
        g.fill(x - 1, y + BAR_HEIGHT, x + BAR_WIDTH + 1, y + BAR_HEIGHT + 1, border);
        g.fill(x - 1, y, x, y + BAR_HEIGHT, border);
        g.fill(x + BAR_WIDTH, y, x + BAR_WIDTH + 1, y + BAR_HEIGHT, border);
    }

    private static int scale(int rgb, float k) {
        int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * k));
        int gr = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * k));
        int b = Math.min(255, Math.round((rgb & 0xFF) * k));
        return (r << 16) | (gr << 8) | b;
    }
}
