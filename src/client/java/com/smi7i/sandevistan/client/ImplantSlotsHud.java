package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.FortifiedAnklesServer;
import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.LeeroyLigamentServer;
import com.smi7i.sandevistan.MantisBladesServer;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.MonowireServer;
import com.smi7i.sandevistan.MonowireVariant;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Компактные квадратные голографические индикаторы установленных киберимплантов (Руки, Ноги, Глаза)
 * справа от нижней левой панели SANDEVISTAN — в стиле быстрых слотов Cyberpunk 2077:
 * скошенный правый нижний угол, верхний язычок, иконка предмета, счётчик зарядов, шкала кулдауна и клавиша.
 */
public final class ImplantSlotsHud {
    private static final int TILE_SIZE = 24;
    private static final int TILE_GAP = 6;
    private static final int MARGIN_BOTTOM = 18; // место под бейдж клавиши снизу

    private record SlotEntry(
            ItemStack icon,
            int accentColor,
            boolean active,
            boolean onCooldown,
            float barProgress, // 0..1 (готовность / кулдаун / заряд)
            String badgeText,  // число зарядов или статус в углу ("2", "ON", "4X")
            String keyLabel    // горячая клавиша под слотом
    ) {}

    private ImplantSlotsHud() {}

    public static void init() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("sandevistan", "implant_slots"),
                ImplantSlotsHud::render);
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        if (com.smi7i.sandevistan.client.mech.MechShowdownClient.hideHud()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gui.screen() != null || ModAttachments.hasMech(player)) return;

        float partial = deltaTracker.getGameTimeDeltaPartialTick(true);
        List<SlotEntry> entries = collectEntries(player, partial);
        if (entries.isEmpty()) return;

        float glitch = SandevistanGlitchHud.strength(partial);
        long now = System.currentTimeMillis();
        float alpha = HoloUi.flicker(now, 11);

        int startX = SandevistanBars.getPanelRightEdgeX(mc) + 4;
        int baseY = mc.getWindow().getGuiScaledHeight() - MARGIN_BOTTOM - TILE_SIZE;

        g.pose().pushMatrix();
        if (glitch > 0.02F) {
            SandevistanHudDistortion.distort(g, glitch, 0x3C21);
        }
        try {
            HoloUi.begin(g, startX, baseY + TILE_SIZE, HoloUi.TILT);
            try {
                for (int i = 0; i < entries.size(); i++) {
                    int x = startX + i * (TILE_SIZE + TILE_GAP);
                    drawCyberTile(g, mc.font, x, baseY, entries.get(i), alpha, now);
                }
            } finally {
                g.pose().popMatrix();
            }
        } finally {
            g.pose().popMatrix();
        }
    }

    private static List<SlotEntry> collectEntries(LocalPlayer player, float partial) {
        List<SlotEntry> list = new ArrayList<>(3);

        // 1. Слот Рук (Arms) — Клинки Богомола, Руки гориллы или Моноструна
        ItemStack armsStack = player.getAttachedOrCreate(ModAttachments.ARMS_IMPLANT);
        MantisVariant variant = MantisVariant.fromStack(armsStack);
        GorillaVariant gorilla = GorillaVariant.fromStack(armsStack);
        MonowireVariant monowire = MonowireVariant.fromStack(armsStack);
        String rmbKey = Component.translatable("hud.sandevistan.key.rmb").getString();
        if (variant != null) {
            boolean deployed = MantisBladesServer.isDeployed(player);
            boolean cd = MantisBladesClient.isLungeOnCooldown();
            float charge = MantisBladesClient.getLungeCharge(partial);
            float progress = charge > 0.01F ? charge : (cd ? MantisBladesClient.getLungeCooldownProgress() : (deployed ? 1.0F : 0.0F));
            String badge = charge > 0.01F ? (MantisBladesClient.hasLockedTarget() ? "!" : "")
                    : (cd ? String.valueOf((MantisBladesClient.getLungeCooldownTicks() + 19) / 20)
                    : (deployed ? "ON" : ""));
            String key = charge > 0.01F ? rmbKey : HoloUi.key(MantisBladesClient.TOGGLE_KEY);
            int color = charge >= 0.99F ? variant.hudPeakColor : variant.hudColor;
            list.add(new SlotEntry(armsStack, color, deployed || charge > 0.01F, cd, progress, badge, key));
        } else if (gorilla != null) {
            int pct = GorillaArmsClient.getChargePercent();
            float ratio = GorillaArmsClient.getChargeRatio(partial);
            boolean full = pct >= 100;
            boolean charging = GorillaArmsClient.isHoldingCharge();
            String badge = full ? "MAX" : (pct > 0 ? pct + "%" : "");
            int color = full ? gorilla.hudPeakColor : gorilla.hudColor;
            list.add(new SlotEntry(armsStack, color, full || charging || pct > 0, false, ratio, badge, rmbKey));
        } else if (monowire != null) {
            boolean deployed = MonowireServer.isDeployed(player);
            int pct = MonowireClient.getChargePercent();
            float ratio = MonowireClient.getChargeRatio(partial);
            float heavy = MonowireClient.getHeavyCharge(partial);
            float progress = heavy > 0.01F ? heavy : ratio;
            String badge = heavy > 0.01F ? "360" : (pct >= 100 ? "MAX" : pct + "%");
            String key = heavy > 0.01F ? rmbKey : HoloUi.key(MantisBladesClient.TOGGLE_KEY);
            int color = (pct >= 70 || heavy >= 0.99F) ? monowire.hudPeakColor : monowire.hudColor;
            list.add(new SlotEntry(armsStack, color, deployed || heavy > 0.01F, pct < 22, progress, badge, key));
        } else {
            com.smi7i.sandevistan.PlsVariant pls = com.smi7i.sandevistan.PlsVariant.fromStack(armsStack);
            if (pls != null) {
                boolean deployed = com.smi7i.sandevistan.PlsServer.isDeployed(player);
                float chg = PlsClient.getChargeProgress(partial);
                int c = PlsClient.getCharges();
                int mc = PlsClient.getMaxCharges();
                int cd = PlsClient.getCooldownTicks();
                boolean onCd = c == 0 && cd > 0;
                float progress = chg > 0.01F ? chg : PlsClient.getCooldownProgress();
                String badge = chg > 0.01F ? (chg >= 0.99F ? "MAX" : Math.round(chg * 100) + "%")
                        : (onCd ? Component.translatable("hud.sandevistan.unit.sec", (cd + 19) / 20).getString() : (mc > 1 ? String.valueOf(c) : (deployed ? "ON" : "")));
                String key = chg > 0.01F ? HoloUi.key(PlsClient.FIRE_KEY)
                        : (deployed ? rmbKey : HoloUi.key(MantisBladesClient.TOGGLE_KEY));
                int color = chg >= 0.99F ? pls.glowColor : pls.primaryColor;
                list.add(new SlotEntry(armsStack, color, deployed || chg > 0.01F, onCd, progress, badge, key));
            }
        }

        // 2. Слот Ног (Legs) — Связки Лироя или Укреплённые лодыжки
        ItemStack legsStack = player.getAttachedOrCreate(ModAttachments.LEGS_IMPLANT);
        if (LeeroyLigamentServer.hasLeeroyLigament(player)) {
            int charges = LeeroyLigamentClient.getCharges();
            int max = LeeroyLigamentClient.getMaxCharges();
            boolean cd = charges < max;
            float progress = cd ? LeeroyLigamentClient.getRechargeRatio() : 1.0F;
            int col = ClientSandevistanState.active ? 0x39FF6A : 0x2AE0C0;
            list.add(new SlotEntry(legsStack, col, charges > 0, charges == 0, progress,
                    String.valueOf(charges), HoloUi.key(LeeroyLigamentClient.DASH_KEY)));
        } else if (FortifiedAnklesServer.hasFortifiedAnkles(player)) {
            boolean charging = FortifiedAnklesClient.isCharging();
            float progress = charging ? FortifiedAnklesClient.getChargeProgress(partial) : 1.0F;
            int col = charging && progress >= 0.99F ? 0x39FF6A : 0x2AE0C0;
            list.add(new SlotEntry(legsStack, col, charging, false, progress,
                    charging ? Math.round(progress * 100) + "%" : "", "SPC"));
        }

        // 3. Слот Головы/Глаз (Head) — Оптика Кироси
        ItemStack headStack = player.getAttachedOrCreate(ModAttachments.HEAD_IMPLANT);
        if (KiroshiClient.hasKiroshiEquipped(player)) {
            boolean active = KiroshiClient.isScannerActive();
            boolean cd = KiroshiClient.isScannerOnCooldown();
            int zoomIdx = KiroshiClient.getActiveZoomIndex();
            float progress = active ? KiroshiClient.getScannerDurationProgress()
                    : (cd ? KiroshiClient.getScannerCooldownProgress() : 1.0F);
            String badge = zoomIdx > 0 ? (zoomIdx == 1 ? "2X" : zoomIdx == 2 ? "4X" : "8X")
                    : (active ? "SC" : "");
            int col = active ? 0x39FF6E : (cd ? 0xFF4555 : 0x2AE0C0);
            list.add(new SlotEntry(headStack, col, active || zoomIdx > 0, cd, progress,
                    badge, HoloUi.key(KiroshiClient.SCAN_KEY)));
        }

        // 4. Быстрый слот расходников [X] (Ингаляторы Максдок / Отскок или Иммуноблокатор)
        ItemStack consStack = player.getAttachedOrCreate(ModAttachments.CONSUMABLE_SLOT);
        if (!consStack.isEmpty()) {
            int cd = ModAttachments.consumableCooldown(player);
            boolean onCd = cd > 0;
            float prog = onCd ? (1.0F - cd / (float) com.smi7i.sandevistan.ConsumableSlotServer.COOLDOWN_TICKS) : 1.0F;
            com.smi7i.sandevistan.InhalerType inh = com.smi7i.sandevistan.InhalerType.fromStack(consStack);
            int col = onCd ? 0xFF5560 : (inh != null ? inh.hudColor : 0x39FF6A);
            String badge = onCd
                    ? Component.translatable("hud.sandevistan.unit.sec", (cd + 19) / 20).getString()
                    : String.valueOf(consStack.getCount());
            list.add(new SlotEntry(consStack, col, !onCd, onCd, prog,
                    badge, HoloUi.key(SandevistanInputClient.USE_CONSUMABLE)));
        }

        return list;
    }

    /**
     * Отрисовка квадратного голографического тайла Cyberpunk 2077:
     * верхний выступ-вкладка, скошенный правый нижний угол, тёмная подложка, иконка,
     * вертикальная шторка/полоска кулдауна и клавиша снизу.
     */
    private static void drawCyberTile(GuiGraphicsExtractor g, Font font, int x, int y, SlotEntry e, float alpha, long now) {
        int s = TILE_SIZE;
        int x1 = x + s;
        int y1 = y + s;
        int cut = 4; // скос правого нижнего угла
        int accent = e.accentColor();
        float pulse = e.active() ? (0.78F + 0.22F * Mth.sin(now / 220.0F)) : 0.65F;

        // Лёгкое внешнее свечение
        HoloUi.glow(g, x, y, x1, y1, accent, (e.active() ? 0.16F : 0.08F) * alpha * pulse, 2);

        // Верхний язычок-вкладка (как на быстрых слотах Cyberpunk 2077)
        int tabX0 = x + 5;
        int tabX1 = x1 - 5;
        g.fill(tabX0, y - 2, tabX1, y, HoloUi.argb(0.85F * alpha * pulse, accent));

        // Внутренняя заливка со скошенным правым нижним углом
        int bgCol = HoloUi.argb(0.72F * alpha, e.onCooldown() ? 0x1A0B0E : 0x091218);
        g.fill(x + 1, y + 1, x1 - 1, y1 - cut, bgCol);
        for (int row = 0; row < cut; row++) {
            int rowY = y1 - cut + row;
            int rowX1 = x1 - 1 - row;
            if (rowX1 > x + 1) {
                g.fill(x + 1, rowY, rowX1, rowY + 1, bgCol);
            }
        }

        // Вертикальная полупрозрачная шкала заполнения кулдауна/заряда (снизу вверх)
        float prog = Mth.clamp(e.barProgress(), 0.0F, 1.0F);
        if (prog > 0.01F && (e.onCooldown() || (e.active() && prog < 0.99F))) {
            int fillH = Math.round((s - 2) * prog);
            int fy0 = y1 - 1 - fillH;
            int fillCol = HoloUi.argb((e.onCooldown() ? 0.22F : 0.26F) * alpha, accent);
            g.fill(x + 1, Math.max(y + 1, fy0), x1 - 1, y1 - cut, fillCol);
        }

        // Рамка тайла (верх, лево, право до скоса, низ до скоса + диагональ скоса)
        int borderCol = HoloUi.argb((e.active() ? 0.95F : 0.68F) * alpha * pulse, accent);
        g.fill(x, y, x1, y + 1, borderCol);               // верх
        g.fill(x, y, x + 1, y1, borderCol);               // лево
        g.fill(x1 - 1, y, x1, y1 - cut, borderCol);       // право до скоса
        g.fill(x, y1 - 1, x1 - cut, y1, borderCol);       // низ до скоса
        for (int i = 0; i <= cut; i++) {
            g.fill(x1 - 1 - i, y1 - cut - 1 + i, x1 - i, y1 - cut + i, borderCol);
        }

        // Иконка импланта в центре тайла
        g.item(e.icon(), x + (s - 16) / 2, y + (s - 16) / 2);

        // Тонкая полоска прогресса/кулдауна по нижней кромке
        int barW = s - cut - 3;
        if (barW > 2) {
            g.fill(x + 2, y1 - 3, x + 2 + barW, y1 - 2, HoloUi.argb(0.35F * alpha, 0x05080A));
            int bw = Math.round(barW * prog);
            if (bw > 0) {
                g.fill(x + 2, y1 - 3, x + 2 + bw, y1 - 2, HoloUi.argb(0.95F * alpha, accent));
            }
        }

        // Компактный бейдж числа зарядов / статуса в левом нижнем углу (масштаб 0.65)
        if (e.badgeText() != null && !e.badgeText().isEmpty()) {
            g.pose().pushMatrix();
            g.pose().translate(x + 2.0F, y1 - 9.0F);
            g.pose().scale(0.68F, 0.68F);
            HoloUi.text(g, font, e.badgeText(), 0, 0, e.onCooldown() ? 0xFF8890 : 0xFFFFFF, 0.95F * alpha);
            g.pose().popMatrix();
        }

        // Горячая клавиша под слотом (маленький бейдж в стиле Cyberpunk)
        if (e.keyLabel() != null && !e.keyLabel().isEmpty()) {
            String kl = e.keyLabel().length() > 4 ? e.keyLabel().substring(0, 4) : e.keyLabel();
            int kw = font.width(kl);
            float scale = 0.65F;
            float scaledW = kw * scale;
            int kx = Math.round(x + (s - scaledW) * 0.5F);
            int ky = y1 + 3;
            g.fill(kx - 2, ky - 1, Math.round(kx + scaledW + 2), ky + 6, HoloUi.argb(0.55F * alpha, 0x071014));
            g.fill(kx - 2, ky - 1, Math.round(kx + scaledW + 2), ky, HoloUi.argb(0.55F * alpha, accent));
            g.pose().pushMatrix();
            g.pose().translate(kx, ky);
            g.pose().scale(scale, scale);
            HoloUi.text(g, font, kl, 0, 0, accent, 0.90F * alpha);
            g.pose().popMatrix();
        }
    }
}
