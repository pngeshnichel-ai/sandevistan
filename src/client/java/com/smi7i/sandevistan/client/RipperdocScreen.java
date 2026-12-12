package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CyberwareCapacity;
import com.smi7i.sandevistan.CyberwareTier;
import com.smi7i.sandevistan.CyberwareUpgradeData;
import com.smi7i.sandevistan.CyberwareUpgradeHelper;
import com.smi7i.sandevistan.CyberwareUpgradeManager;
import com.smi7i.sandevistan.ImplantSlot;
import com.smi7i.sandevistan.ModSounds;
import com.smi7i.sandevistan.PerkManager;
import com.smi7i.sandevistan.RipperdocCraftPayload;
import com.smi7i.sandevistan.RipperdocRecipes;
import com.smi7i.sandevistan.RipperdocUpgradePayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Экран «Станция рипердока» — две вкладки в стилистике Cyberpunk 2077 2.0:
 * 1) «УЛУЧШЕНИЯ»: повышение тира киберимплантов (Ур. 1 -> Ур. 5++) за Компоненты предметов;
 * 2) «КРАФТЫ»: сборка базовых имплантов Уровня 1 из ванильных ресурсов и компонентов
 *    (культовые импланты Edgerunners и ИИ-чип Капри строго исключены из крафта!).
 * Все тултипы отрисовываются в самом конце extractRenderState поверх всех панелей через nextStratum().
 */
public class RipperdocScreen extends Screen {
    private static final int WIN_W = 368;
    private static final int WIN_H = 232;

    private static final int CRIMSON = 0xD82B3E;
    private static final int CYAN = 0x2CE8F5;
    private static final int GREEN = 0x28F278;
    private static final int AMBER = 0xF5C838;
    private static final int RED_ALERT = 0xFF3545;

    private record Entry(boolean equipped, int slotIndex, String slotBadge, ItemStack stack) {}

    private int leftPos;
    private int topPos;
    private boolean craftTab = false;

    // Состояние вкладки «Улучшения»
    private int selectedIdx = 0;
    private int scrollOffset = 0;

    // Состояние вкладки «Крафты»
    private int selectedRecipeIdx = 0;
    private int craftScrollOffset = 0;

    private long flashUntilMs = 0L;

    public RipperdocScreen() {
        super(Component.translatable("screen.sandevistan.ripperdoc"));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - WIN_W) / 2;
        this.topPos = (this.height - WIN_H) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<Entry> collectImplants(Player player) {
        List<Entry> list = new ArrayList<>();
        if (player == null) return list;

        for (ImplantSlot.Kind kind : ImplantSlot.Kind.values()) {
            ItemStack st = CyberwareCapacity.getSlotItem(player, kind);
            if (!st.isEmpty() && ImplantSlot.isAnyImplant(st)) {
                list.add(new Entry(true, kind.ordinal(), slotShortName(kind), st));
            }
        }

        Inventory inv = player.getInventory();
        String invBadge = Component.translatable("ui.sandevistan.slot.short.inv").getString();
        String katanaBadge = Component.translatable("ui.sandevistan.slot.short.katana").getString();
        for (int i = 0; i < 36; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && (ImplantSlot.isAnyImplant(st) || CyberwareUpgradeHelper.isKatana(st))) {
                list.add(new Entry(false, i, CyberwareUpgradeHelper.isKatana(st) ? katanaBadge : invBadge, st));
            }
        }
        return list;
    }

    private static String slotShortName(ImplantSlot.Kind kind) {
        return switch (kind) {
            case BACK -> Component.translatable("ui.sandevistan.slot.short.os").getString();
            case HEAD -> Component.translatable("ui.sandevistan.slot.short.eyes").getString();
            case ARMS -> Component.translatable("ui.sandevistan.slot.short.arms").getString();
            case LEGS -> Component.translatable("ui.sandevistan.slot.short.legs").getString();
            case SKIN -> Component.translatable("ui.sandevistan.slot.short.skin").getString();
            case SKELETON -> Component.translatable("ui.sandevistan.slot.short.skeleton").getString();
        };
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xA805040A);

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) return;

        long now = System.currentTimeMillis();
        float flick = HoloUi.flicker(now, 19);

        int x0 = this.leftPos;
        int y0 = this.topPos;
        int x1 = x0 + WIN_W;
        int y1 = y0 + WIN_H;

        // Главный красно-обсидиановый корпус терминала Рипердока
        HoloUi.glow(g, x0, y0, x1, y1, CRIMSON, 0.16F * flick, 4);
        g.fillGradient(x0, y0, x1, y1, 0xEE180810, 0xF20A070F);
        drawBorder(g, x0, y0, x1, y1, HoloUi.argb(0.85F * flick, CRIMSON));

        // Тонкие горизонтальные сканлайны
        for (int sy = y0 + 22; sy < y1 - 4; sy += 4) {
            g.fill(x0 + 2, sy, x1 - 2, sy + 1, 0x0BFFFFFF);
        }

        // ===== Верхняя шапка с двумя переключаемыми вкладками [ УЛУЧШЕНИЯ ] и [ КРАФТЫ ] =====
        g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 20, 0xCC1E0912);
        g.fill(x0 + 1, y0 + 20, x1 - 1, y0 + 21, HoloUi.argb(0.75F, CRIMSON));

        // Вкладки в верхней панели
        int tab1X = x0 + 74;
        int tab1W = 76;
        int tab2X = x0 + 154;
        int tab2W = 62;
        int tabY = y0 + 3;
        int tabH = 15;
        drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.header").getString(),
                x0 + 8, y0 + 6, tab1X - (x0 + 8) - 4, 1.0F, CRIMSON, 0.98F);
        drawHeaderTab(g, tab1X, tabY, tab1W, tabH, Component.translatable("ui.sandevistan.ripperdoc.tab.upgrades").getString(), !craftTab,
                mouseX >= tab1X && mouseX < tab1X + tab1W && mouseY >= tabY && mouseY < tabY + tabH);
        drawHeaderTab(g, tab2X, tabY, tab2W, tabH, Component.translatable("ui.sandevistan.ripperdoc.tab.crafts").getString(), craftTab,
                mouseX >= tab2X && mouseX < tab2X + tab2W && mouseY >= tabY && mouseY < tabY + tabH);

        int load = CyberwareCapacity.totalLoad(player);
        int maxCap = CyberwareCapacity.maxCapacity(player);
        int loadCol = load > maxCap ? RED_ALERT : (load >= CyberwareCapacity.OVERLOAD_THRESHOLD ? AMBER : CYAN);
        String loadStr = Component.translatable("ui.sandevistan.ripperdoc.cap_short", load, maxCap).getString();
        float hdrSc = 0.72F;
        int lw = Math.round(this.font.width(loadStr) * hdrSc);
        g.pose().pushMatrix();
        g.pose().translate(x1 - lw - 22, y0 + 7);
        g.pose().scale(hdrSc, hdrSc);
        HoloUi.text(g, this.font, loadStr, 0, 0, loadCol, 0.96F);
        g.pose().popMatrix();

        int rep = PerkManager.reputation(player);
        String repStr = Component.translatable("ui.sandevistan.ripperdoc.rep_short", rep, 100).getString();
        int rw = Math.round(this.font.width(repStr) * hdrSc);
        g.pose().pushMatrix();
        g.pose().translate(x1 - lw - rw - 30, y0 + 7);
        g.pose().scale(hdrSc, hdrSc);
        HoloUi.text(g, this.font, repStr, 0, 0, rep >= 50 ? GREEN : CYAN, 0.96F);
        g.pose().popMatrix();

        // Кнопка закрытия [X]
        int closeX = x1 - 17;
        int closeY = y0 + 4;
        boolean closeHover = mouseX >= closeX && mouseX < closeX + 13 && mouseY >= closeY && mouseY < closeY + 13;
        g.fill(closeX, closeY, closeX + 13, closeY + 13, closeHover ? 0xAAD82B3E : 0x661C0A10);
        drawBorder(g, closeX, closeY, closeX + 13, closeY + 13, HoloUi.argb(0.85F, CRIMSON));
        HoloUi.text(g, this.font, "X", closeX + 4, closeY + 3, 0xFFFFFF, 0.95F);

        // ===== ЛЕВАЯ ПАНЕЛЬ: КОМПОНЕНТЫ (общая для обеих вкладок; тултип сохраняем и рисуем в самом конце!) =====
        String deferredComponentTip = drawComponentsPanel(g, player, x0 + 8, y0 + 26, mouseX, mouseY);

        if (!craftTab) {
            // ===== ВКЛАДКА 1: УЛУЧШЕНИЯ =====
            List<Entry> entries = collectImplants(player);
            if (selectedIdx >= entries.size()) selectedIdx = Math.max(0, entries.size() - 1);
            int maxVisible = 7;
            int maxScroll = Math.max(0, entries.size() - maxVisible);
            scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);

            drawImplantList(g, player, entries, x0 + 104, y0 + 26, mouseX, mouseY);
            Entry selected = entries.isEmpty() ? null : entries.get(selectedIdx);
            drawUpgradePreview(g, player, selected, x0 + 230, y0 + 26, mouseX, mouseY, now);
        } else {
            // ===== ВКЛАДКА 2: КРАФТЫ (сборка базовых имплантов Ур. 1, без Edgerunners и Капри) =====
            List<RipperdocRecipes.Recipe> recipes = RipperdocRecipes.ALL;
            if (selectedRecipeIdx >= recipes.size()) selectedRecipeIdx = Math.max(0, recipes.size() - 1);
            int maxVisible = 7;
            int maxScroll = Math.max(0, recipes.size() - maxVisible);
            craftScrollOffset = Mth.clamp(craftScrollOffset, 0, maxScroll);

            drawCraftList(g, player, recipes, x0 + 104, y0 + 26, mouseX, mouseY);
            RipperdocRecipes.Recipe selected = recipes.isEmpty() ? null : recipes.get(selectedRecipeIdx);
            drawCraftPreview(g, player, selected, x0 + 230, y0 + 26, mouseX, mouseY, now);
        }

        super.extractRenderState(g, mouseX, mouseY, partialTick);

        // ===== ФИКС ПОРЯДКА ОТРИСОВКИ (Z-INDEX): все тултипы рисуются В САМОМ КОНЦЕ поверх всех колонок и иконок! =====
        if (deferredComponentTip != null) {
            g.nextStratum();
            int tw = this.font.width(deferredComponentTip) + 12;
            int bx = Math.min(mouseX + 10, this.width - tw - 6);
            int by = Math.max(6, mouseY - 18);
            g.fill(bx, by, bx + tw, by + 16, 0xF80B0B14);
            drawBorder(g, bx, by, bx + tw, by + 16, HoloUi.argb(0.96F, CRIMSON));
            HoloUi.text(g, this.font, deferredComponentTip, bx + 6, by + 4, 0xFF6A58, 1.0F);
        }
    }

    private void drawHeaderTab(GuiGraphicsExtractor g, int x, int y, int w, int h,
                               String label, boolean active, boolean hover) {
        int accent = active ? CYAN : (hover ? AMBER : CRIMSON);
        int bg = active ? 0xD8112A34 : (hover ? 0xB826121A : 0x8012080E);
        g.fill(x, y, x + w, y + h, bg);
        drawBorder(g, x, y, x + w, y + h, HoloUi.argb(active ? 0.96F : (hover ? 0.80F : 0.45F), accent));
        if (active) {
            g.fill(x + 1, y + h - 2, x + w - 1, y + h, HoloUi.argb(0.98F, CYAN));
        }
        int rawW = Math.max(1, this.font.width(label));
        float sc = Math.min(0.72F, (w - 6.0F) / rawW);
        int tw = Math.round(rawW * sc);
        g.pose().pushMatrix();
        g.pose().translate(x + (w - tw) * 0.5F, y + (h - 8.0F * sc) * 0.5F);
        g.pose().scale(sc, sc);
        HoloUi.text(g, this.font, label, 0, 0, active ? CYAN : (hover ? 0xFFFFFF : 0xC89AA6), 0.98F);
        g.pose().popMatrix();
    }

    @Nullable
    private String drawComponentsPanel(GuiGraphicsExtractor g, Player player, int px, int py, int mouseX, int mouseY) {
        drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.components").getString(), px, py, 90, 1.0F, CRIMSON, 0.95F);
        int gridY = py + 12;
        int tileW = 42;
        int tileH = 44;
        int gap = 4;

        String hoveredTip = null;
        for (int tier = 1; tier <= 5; tier++) {
            int col = (tier - 1) % 2;
            int row = (tier - 1) / 2;
            int tx = px + col * (tileW + gap);
            int ty = gridY + row * (tileH + gap);

            int count = CyberwareUpgradeHelper.countComponents(player, tier);
            Item item = CyberwareTier.componentItemForTier(tier);
            int tierCol = CyberwareTier.values()[tier - 1].rgbColor;
            boolean hov = mouseX >= tx && mouseX < tx + tileW && mouseY >= ty && mouseY < ty + tileH;

            g.fill(tx, ty, tx + tileW, ty + tileH, hov ? 0xCC24101A : 0xB811080E);
            drawBorder(g, tx, ty, tx + tileW, ty + tileH, HoloUi.argb(hov ? 0.95F : 0.55F, hov ? CYAN : CRIMSON));
            g.fill(tx + 1, ty + 1, tx + 10, ty + 3, HoloUi.argb(0.95F, tierCol));

            if (item != null) {
                g.item(new ItemStack(item), tx + (tileW - 16) / 2, ty + 8);
            }

            String cntStr = player.getAbilities().instabuild ? "∞" : String.valueOf(count);
            HoloUi.text(g, this.font, cntStr, tx + 4, ty + tileH - 11, count > 0 || player.getAbilities().instabuild ? GREEN : 0x6E5A60, 0.98F);

            String tLbl = Component.translatable("ui.sandevistan.tier_letter", tier).getString();
            g.pose().pushMatrix();
            g.pose().translate(tx + tileW - 12, ty + tileH - 9);
            g.pose().scale(0.68F, 0.68F);
            HoloUi.text(g, this.font, tLbl, 0, 0, tierCol, 0.90F);
            g.pose().popMatrix();

            if (hov) {
                hoveredTip = Component.translatable("ui.sandevistan.ripperdoc.component_tooltip", tier).getString();
            }
        }

        int discount = PerkManager.reputationUpgradeDiscount(player);
        drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.rep_full", PerkManager.reputation(player), 100).getString(),
                px, py + 174, 92, 0.58F, CYAN, 0.88F);
        if (discount > 0) {
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.discount_active", discount).getString(),
                    px, py + 180, 92, 0.58F, GREEN, 0.92F);
        } else {
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.discount_hint").getString(),
                    px, py + 180, 92, 0.58F, 0x8A5864, 0.72F);
        }

        return hoveredTip;
    }

    // ==================== ВКЛАДКА 1: УЛУЧШЕНИЯ ====================

    private void drawImplantList(GuiGraphicsExtractor g, Player player, List<Entry> entries,
                                 int px, int py, int mouseX, int mouseY) {
        int panelW = 120;
        HoloUi.text(g, this.font, Component.translatable("ui.sandevistan.ripperdoc.implants_count", entries.size()).getString(), px, py, CYAN, 0.95F);

        int listY = py + 12;
        int rowH = 26;
        int maxVisible = 7;

        g.fill(px, listY, px + panelW, listY + maxVisible * rowH + 2, 0x9008060C);
        drawBorder(g, px, listY, px + panelW, listY + maxVisible * rowH + 2, HoloUi.argb(0.55F, CRIMSON));

        if (entries.isEmpty()) {
            g.pose().pushMatrix();
            g.pose().translate(px + 8, listY + 76);
            g.pose().scale(0.76F, 0.76F);
            HoloUi.text(g, this.font, Component.translatable("ui.sandevistan.ripperdoc.no_implants_1").getString(), 0, 0, 0x8A7880, 0.90F);
            HoloUi.text(g, this.font, Component.translatable("ui.sandevistan.ripperdoc.no_implants_2").getString(), 0, 12, 0x6E5E68, 0.85F);
            HoloUi.text(g, this.font, Component.translatable("ui.sandevistan.ripperdoc.no_implants_3").getString(), 0, 22, 0x6E5E68, 0.85F);
            g.pose().popMatrix();
            return;
        }

        for (int i = 0; i < maxVisible && (i + scrollOffset) < entries.size(); i++) {
            int idx = i + scrollOffset;
            Entry e = entries.get(idx);
            int ry = listY + 1 + i * rowH;
            boolean sel = idx == selectedIdx;
            boolean hov = mouseX >= px + 1 && mouseX < px + panelW - 1 && mouseY >= ry && mouseY < ry + rowH - 1;

            boolean capri = CyberwareUpgradeHelper.isCapri(e.stack());
            boolean iconic = CyberwareUpgradeHelper.isIconic(e.stack());
            CyberwareTier tier = CyberwareUpgradeHelper.getTier(e.stack());
            int accent = capri ? 0xFF2860 : (iconic ? AMBER : tier.rgbColor);

            int bg = sel ? 0xD81B2532 : (hov ? 0xB81A1018 : 0x980D0A12);
            g.fill(px + 1, ry, px + panelW - 1, ry + rowH - 1, bg);
            g.fill(px + 1, ry, px + 3, ry + rowH - 1, HoloUi.argb(0.95F, accent));
            if (sel) {
                drawBorder(g, px + 1, ry, px + panelW - 1, ry + rowH - 1, HoloUi.argb(0.95F, CYAN));
            }

            g.item(e.stack(), px + 6, ry + 4);

            String name = e.stack().getHoverName().getString();
            if (name.length() > 16) name = name.substring(0, 15) + "…";
            g.pose().pushMatrix();
            g.pose().translate(px + 25, ry + 4);
            g.pose().scale(0.68F, 0.68F);
            HoloUi.text(g, this.font, name, 0, 0, sel ? 0xFFFFFF : 0xD8DCE4, 0.96F);
            boolean isKatana = CyberwareUpgradeHelper.isKatana(e.stack());
            String tierShort = capri
                    ? Component.translatable("ui.sandevistan.ripperdoc.capri_fixed_short").getString()
                    : (iconic && !isKatana ? Component.translatable("ui.sandevistan.ripperdoc.tier_iconic_short").getString()
                    : Component.translatable("ui.sandevistan.ripperdoc.tier_short", tier.shortLabel).getString());
            String sub = tierShort + " • " + e.slotBadge();
            HoloUi.text(g, this.font, sub, 0, 12, accent, 0.92F);
            g.pose().popMatrix();

            if (CyberwareUpgradeHelper.hasEnoughComponents(player, e.stack())) {
                g.nextStratum();
                drawSmallChevron(g, px + 16, ry + 3);
            }
            if (hov) {
                CyberwareTooltipCard.schedule(g, e.stack(), e.equipped(), mouseX, mouseY);
            }
        }
    }

    private void drawUpgradePreview(GuiGraphicsExtractor g, Player player, Entry selected,
                                    int px, int py, int mouseX, int mouseY, long now) {
        int panelW = 130;
        int panelH = 196;

        g.fill(px, py, px + panelW, py + panelH, 0xB80A0C14);
        int borderCol = now < flashUntilMs ? GREEN : CRIMSON;
        drawBorder(g, px, py, px + panelW, py + panelH, HoloUi.argb(0.85F, borderCol));

        if (selected == null) {
            drawCenteredWrappedText(g, Component.translatable("ui.sandevistan.ripperdoc.select_implant"),
                    px + panelW / 2, py + panelH / 2, panelW - 16, 0.80F, 0x7A7A86, 0.90F);
            return;
        }

        ItemStack stack = selected.stack();
        boolean capri = CyberwareUpgradeHelper.isCapri(stack);
        boolean iconic = CyberwareUpgradeHelper.isIconic(stack);
        CyberwareTier curTier = CyberwareUpgradeHelper.getTier(stack);
        CyberwareTier nextTier = curTier.next();
        CyberwareUpgradeData curData = CyberwareUpgradeHelper.getData(stack);

        g.fill(px + 1, py + 1, px + panelW - 1, py + 28, 0xCC14101C);
        g.item(stack, px + 5, py + 6);
        String title = stack.getHoverName().getString();
        if (title.length() > 18) title = title.substring(0, 17) + "…";
        drawFittedText(g, title, px + 25, py + 6, panelW - 30, 0.72F, CYAN, 0.98F);
        String tagLine = capri
                ? Component.translatable("ui.sandevistan.ripperdoc.capri_tag").getString()
                : (iconic ? Component.translatable("tooltip.sandevistan.tier_iconic", curTier.displayName()).getString() : curTier.localizedLabel());
        drawFittedText(g, tagLine, px + 25, py + 15, panelW - 30, 0.72F, capri ? 0xFF3560 : (iconic ? AMBER : curTier.rgbColor), 0.98F);

        int cy = py + 34;

        if (capri) {
            drawStatusBanner(g, px + 6, cy, panelW - 12, 46, 0xFF2855,
                    Component.translatable("ui.sandevistan.ripperdoc.not_upgradable").getString(),
                    Component.translatable("ui.sandevistan.ripperdoc.capri_unique").getString(),
                    Component.translatable("ui.sandevistan.ripperdoc.capri_load").getString());
            drawActionButton(g, px + 8, py + panelH - 26, panelW - 16, 20, Component.translatable("ui.sandevistan.ripperdoc.btn.unavailable").getString(), false, false);
            return;
        }

        if (iconic && !CyberwareUpgradeHelper.isKatana(stack)) {
            int curCap = CyberwareCapacity.weightOf(player, stack);
            drawStatusBanner(g, px + 6, cy, panelW - 12, 50, AMBER,
                    Component.translatable("ui.sandevistan.ripperdoc.max_tier").getString(),
                    Component.translatable("ui.sandevistan.ripperdoc.iconic_no_upgrade_1").getString(),
                    Component.translatable("ui.sandevistan.ripperdoc.iconic_no_upgrade_2").getString());
            cy += 56;
            drawStatLine(g, px + 8, cy, Component.translatable("ui.sandevistan.ripperdoc.stat.load").getString(),
                    Component.translatable("ui.sandevistan.ripperdoc.val.load_iconic", curCap).getString(), AMBER);
            cy += 11;
            drawBonusLines(g, px + 8, cy, curData, null);
            drawActionButton(g, px + 8, py + panelH - 26, panelW - 16, 20, Component.translatable("ui.sandevistan.ripperdoc.btn.iconic_max").getString(), false, false);
            return;
        }

        if (nextTier == null || !CyberwareUpgradeHelper.canUpgrade(stack)) {
            int curCap = CyberwareCapacity.weightOf(player, stack);
            drawStatusBanner(g, px + 6, cy, panelW - 12, 40, AMBER,
                    Component.translatable("ui.sandevistan.ripperdoc.max_tier").getString(),
                    Component.translatable("ui.sandevistan.ripperdoc.max_reached").getString(),
                    Component.translatable("ui.sandevistan.ripperdoc.power_pct", Math.round(curTier.statMult * 100)).getString());
            cy += 46;
            drawStatLine(g, px + 8, cy, Component.translatable("ui.sandevistan.ripperdoc.stat.load").getString(),
                    Component.translatable("ui.sandevistan.ripperdoc.val.load_units", curCap).getString(), AMBER);
            cy += 11;
            drawBonusLines(g, px + 8, cy, curData, null);
            drawActionButton(g, px + 8, py + panelH - 26, panelW - 16, 20, Component.translatable("ui.sandevistan.ripperdoc.btn.max").getString(), false, false);
            return;
        }

        CyberwareUpgradeData nextData = CyberwareUpgradeHelper.buildData(stack, nextTier, iconic);

        g.fill(px + 6, cy, px + panelW - 6, cy + 14, 0xCC121622);
        drawBorder(g, px + 6, cy, px + panelW - 6, cy + 14, HoloUi.argb(0.75F, nextTier.rgbColor));
        String trans = curTier.shortLabel + "  »  " + nextTier.localizedLabel();
        drawFittedText(g, trans, px + 10, cy + 4, panelW - 20, 0.74F, nextTier.rgbColor, 0.98F);
        cy += 18;

        int p0 = Math.round(curTier.statMult * 100.0F);
        int p1 = Math.round(nextTier.statMult * 100.0F);
        drawStatLine(g, px + 8, cy, Component.translatable("ui.sandevistan.ripperdoc.stat.power").getString(), p0 + "% -> " + p1 + "%", GREEN);
        cy += 10;

        int curEffCap = CyberwareCapacity.weightOf(player, stack);
        int nextRawCap = CyberwareUpgradeHelper.capacityAtTier(stack, nextTier);
        int nextEffCap = CyberwareCapacity.applyPerkWeightDiscount(player, stack, nextRawCap);
        drawStatLine(g, px + 8, cy, Component.translatable("ui.sandevistan.ripperdoc.stat.load").getString(),
                Component.translatable("ui.sandevistan.ripperdoc.val.load_transition", curEffCap, nextEffCap).getString(), AMBER);
        cy += 10;

        cy = drawBonusLines(g, px + 8, cy, curData, nextData);

        boolean blockedByCap = false;
        boolean warnsOverload = false;
        int projectedTotal = CyberwareCapacity.totalLoad(player);
        int maxCap = CyberwareCapacity.maxCapacity(player);
        if (selected.equipped()) {
            ImplantSlot.Kind kind = ImplantSlot.Kind.values()[selected.slotIndex()];
            projectedTotal = CyberwareUpgradeManager.projectedTotalLoadAfterUpgrade(player, kind, stack, nextTier);
            if (projectedTotal > maxCap) {
                blockedByCap = true;
            } else if (projectedTotal >= CyberwareCapacity.OVERLOAD_THRESHOLD) {
                warnsOverload = true;
            }
        }

        int reqRep = PerkManager.requiredReputationForTier(nextTier);
        int curRep = PerkManager.reputation(player);
        boolean repOk = player.getAbilities().instabuild || curRep >= reqRep;

        if (!repOk) {
            g.fill(px + 6, cy + 1, px + panelW - 6, cy + 25, 0xCC340810);
            drawBorder(g, px + 6, cy + 1, px + panelW - 6, cy + 25, HoloUi.argb(0.95F, RED_ALERT));
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.req_rep", reqRep).getString(),
                    px + 9, cy + 4, panelW - 18, 0.62F, RED_ALERT, 0.98F);
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.your_rep", curRep, reqRep).getString(),
                    px + 9, cy + 13, panelW - 18, 0.58F, 0xFF98A0, 0.95F);
        } else if (blockedByCap) {
            g.fill(px + 6, cy + 1, px + panelW - 6, cy + 25, 0xCC340810);
            drawBorder(g, px + 6, cy + 1, px + panelW - 6, cy + 25, HoloUi.argb(0.95F, RED_ALERT));
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.cap_exceeded", projectedTotal, maxCap).getString(),
                    px + 9, cy + 4, panelW - 18, 0.62F, RED_ALERT, 0.98F);
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.cap_exceeded_hint").getString(),
                    px + 9, cy + 13, panelW - 18, 0.58F, 0xFF98A0, 0.95F);
        } else if (warnsOverload) {
            g.fill(px + 6, cy + 1, px + panelW - 6, cy + 25, 0xCC2C1608);
            drawBorder(g, px + 6, cy + 1, px + panelW - 6, cy + 25, HoloUi.argb(0.92F, AMBER));
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.overload_warn", projectedTotal, maxCap).getString(),
                    px + 9, cy + 4, panelW - 18, 0.62F, AMBER, 0.98F);
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.overload_hint").getString(),
                    px + 9, cy + 13, panelW - 18, 0.58F, 0xFF7868, 0.95F);
        }

        int reqTier = curTier.requiredComponentTier;
        int reqCost = CyberwareUpgradeHelper.effectiveUpgradeCost(player, curTier);
        int discount = PerkManager.reputationUpgradeDiscount(player);
        int have = CyberwareUpgradeHelper.countComponents(player, reqTier);
        boolean enough = player.getAbilities().instabuild || have >= reqCost;
        Item compItem = curTier.requiredComponentItem();

        int costY = py + panelH - 50;
        g.fill(px + 6, costY, px + panelW - 6, costY + 20, 0xC8100A14);
        drawBorder(g, px + 6, costY, px + panelW - 6, costY + 20, HoloUi.argb(0.75F, (enough && repOk) ? GREEN : RED_ALERT));
        if (compItem != null) {
            g.item(new ItemStack(compItem), px + 9, costY + 2);
        }
        g.pose().pushMatrix();
        g.pose().translate(px + 28, costY + 4);
        g.pose().scale(0.64F, 0.64F);
        String compTitle = Component.translatable("ui.sandevistan.ripperdoc.components_tier", reqTier).getString() + (discount > 0 ? (" (-" + discount + ")") : "");
        HoloUi.text(g, this.font, compTitle, 0, 0, CyberwareTier.values()[reqTier - 1].rgbColor, 0.95F);
        String costStr = player.getAbilities().instabuild
                ? Component.translatable("ui.sandevistan.ripperdoc.creative_need", reqCost).getString()
                : (have + " / " + reqCost);
        HoloUi.text(g, this.font, costStr, 0, 11, enough ? GREEN : RED_ALERT, 0.98F);
        g.pose().popMatrix();

        int btnX = px + 8;
        int btnY = py + panelH - 26;
        int btnW = panelW - 16;
        int btnH = 20;
        boolean canClick = repOk && enough && !blockedByCap;
        boolean btnHover = mouseX >= btnX && mouseX < btnX + btnW && mouseY >= btnY && mouseY < btnY + btnH;
        String btnLabel = !repOk ? Component.translatable("ui.sandevistan.ripperdoc.btn.need_rep", reqRep).getString()
                : (blockedByCap ? Component.translatable("ui.sandevistan.ripperdoc.btn.cap_limit").getString()
                : (enough ? Component.translatable("ui.sandevistan.ripperdoc.btn.upgrade").getString()
                : Component.translatable("ui.sandevistan.ripperdoc.btn.low_components").getString()));
        drawActionButton(g, btnX, btnY, btnW, btnH, btnLabel, canClick, btnHover);
    }

    // ==================== ВКЛАДКА 2: КРАФТЫ (Сборка Ур. 1) ====================

    private void drawCraftList(GuiGraphicsExtractor g, Player player, List<RipperdocRecipes.Recipe> recipes,
                               int px, int py, int mouseX, int mouseY) {
        int panelW = 120;
        HoloUi.text(g, this.font, Component.translatable("ui.sandevistan.ripperdoc.blueprints_count", recipes.size()).getString(), px, py, CYAN, 0.95F);

        int listY = py + 12;
        int rowH = 26;
        int maxVisible = 7;

        g.fill(px, listY, px + panelW, listY + maxVisible * rowH + 2, 0x9008060C);
        drawBorder(g, px, listY, px + panelW, listY + maxVisible * rowH + 2, HoloUi.argb(0.55F, CRIMSON));

        for (int i = 0; i < maxVisible && (i + craftScrollOffset) < recipes.size(); i++) {
            int idx = i + craftScrollOffset;
            RipperdocRecipes.Recipe recipe = recipes.get(idx);
            ItemStack preview = recipe.createTier1Result();
            int ry = listY + 1 + i * rowH;
            boolean sel = idx == selectedRecipeIdx;
            boolean hov = mouseX >= px + 1 && mouseX < px + panelW - 1 && mouseY >= ry && mouseY < ry + rowH - 1;
            boolean canCraft = RipperdocRecipes.canCraft(player, recipe);

            int accent = canCraft ? GREEN : 0x7A8490;
            int bg = sel ? 0xD81B2532 : (hov ? 0xB81A1018 : 0x980D0A12);
            g.fill(px + 1, ry, px + panelW - 1, ry + rowH - 1, bg);
            g.fill(px + 1, ry, px + 3, ry + rowH - 1, HoloUi.argb(0.95F, accent));
            if (sel) {
                drawBorder(g, px + 1, ry, px + panelW - 1, ry + rowH - 1, HoloUi.argb(0.95F, CYAN));
            }

            g.item(preview, px + 6, ry + 4);

            String name = preview.getHoverName().getString();
            if (name.length() > 16) name = name.substring(0, 15) + "…";
            g.pose().pushMatrix();
            g.pose().translate(px + 25, ry + 4);
            g.pose().scale(0.68F, 0.68F);
            HoloUi.text(g, this.font, name, 0, 0, sel ? 0xFFFFFF : 0xD8DCE4, 0.96F);
            String prefix = CyberwareUpgradeHelper.hasTierSystem(preview)
                    ? (Component.translatable("ui.sandevistan.ripperdoc.tier_short", "1").getString() + " • ")
                    : (preview.getCount() > 1 ? ("x" + preview.getCount() + " • ") : "");
            String sub = prefix + recipe.localizedBadge()
                    + (canCraft ? (" • " + Component.translatable("ui.sandevistan.ripperdoc.ready").getString()) : "");
            HoloUi.text(g, this.font, sub, 0, 12, canCraft ? GREEN : 0x9AA6B4, 0.92F);
            g.pose().popMatrix();

            if (hov) {
                CyberwareTooltipCard.schedule(g, preview, false, mouseX, mouseY);
            }
        }

        // Тонкий скроллбар для списка чертежей (24 рецепта)
        if (recipes.size() > maxVisible) {
            int trackX = px + panelW - 3;
            int trackY0 = listY + 2;
            int trackH = maxVisible * rowH - 2;
            int thumbH = Math.max(18, Math.round(trackH * (maxVisible / (float) recipes.size())));
            int maxScr = recipes.size() - maxVisible;
            int thumbY = trackY0 + Math.round((trackH - thumbH) * (craftScrollOffset / (float) maxScr));
            g.fill(trackX, trackY0, trackX + 2, trackY0 + trackH, 0x352CE8F5);
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, HoloUi.argb(0.88F, CYAN));
        }
    }

    private void drawCraftPreview(GuiGraphicsExtractor g, Player player, @Nullable RipperdocRecipes.Recipe recipe,
                                  int px, int py, int mouseX, int mouseY, long now) {
        int panelW = 130;
        int panelH = 196;

        g.fill(px, py, px + panelW, py + panelH, 0xB80A0C14);
        int borderCol = now < flashUntilMs ? GREEN : CRIMSON;
        drawBorder(g, px, py, px + panelW, py + panelH, HoloUi.argb(0.85F, borderCol));

        if (recipe == null) {
            drawCenteredWrappedText(g, Component.translatable("ui.sandevistan.ripperdoc.select_blueprint"),
                    px + panelW / 2, py + panelH / 2, panelW - 16, 0.80F, 0x7A7A86, 0.90F);
            return;
        }

        ItemStack preview = recipe.createTier1Result();
        boolean canCraft = RipperdocRecipes.canCraft(player, recipe);

        // Шапка выбранного чертежа
        g.fill(px + 1, py + 1, px + panelW - 1, py + 28, 0xCC14101C);
        g.item(preview, px + 5, py + 6);
        String title = preview.getHoverName().getString();
        if (title.length() > 18) title = title.substring(0, 17) + "…";
        g.pose().pushMatrix();
        g.pose().translate(px + 25, py + 6);
        g.pose().scale(0.72F, 0.72F);
        HoloUi.text(g, this.font, title, 0, 0, CYAN, 0.98F);
        String subHdr = CyberwareUpgradeHelper.hasTierSystem(preview)
                ? (CyberwareTier.TIER_1.localizedLabel() + " • " + recipe.localizedBadge())
                : ((preview.getCount() > 1 ? ("x" + preview.getCount() + " • ") : "") + recipe.localizedBadge());
        HoloUi.text(g, this.font, subHdr, 0, 12, CyberwareTier.TIER_1.rgbColor, 0.96F);
        g.pose().popMatrix();

        // Параметры базового Ур. 1
        int cy = py + 33;
        int cap = CyberwareCapacity.weightOf(player, preview);
        drawStatLine(g, px + 8, cy, Component.translatable("ui.sandevistan.ripperdoc.stat.load").getString(),
                Component.translatable("ui.sandevistan.ripperdoc.val.load_t1", cap).getString(), AMBER);
        cy += 11;
        HoloUi.text(g, this.font, Component.translatable("ui.sandevistan.ripperdoc.craft_resources").getString(), px + 8, cy, 0x98B8C8, 0.92F);
        cy += 12;

        // Список ингредиентов (иконка + название + есть/нужно)
        for (RipperdocRecipes.Ingredient ing : recipe.ingredients()) {
            ItemStack ingStack = new ItemStack(ing.item());
            int have = RipperdocRecipes.countItem(player, ing.item());
            boolean ok = player.getAbilities().instabuild || have >= ing.count();

            g.fill(px + 6, cy, px + panelW - 6, cy + 20, 0xB80E0A14);
            drawBorder(g, px + 6, cy, px + panelW - 6, cy + 20, HoloUi.argb(0.55F, ok ? GREEN : CRIMSON));
            g.item(ingStack, px + 8, cy + 2);

            String iname = ingStack.getHoverName().getString();
            if (iname.length() > 19) iname = iname.substring(0, 18) + "…";
            g.pose().pushMatrix();
            g.pose().translate(px + 27, cy + 3);
            g.pose().scale(0.62F, 0.62F);
            HoloUi.text(g, this.font, iname, 0, 0, 0xDCE6EE, 0.95F);
            String qty = player.getAbilities().instabuild
                    ? Component.translatable("ui.sandevistan.ripperdoc.creative_need", ing.count()).getString()
                    : (have + " / " + ing.count());
            HoloUi.text(g, this.font, qty, 0, 12, ok ? GREEN : RED_ALERT, 0.98F);
            g.pose().popMatrix();

            cy += 23;
        }

        // Требование репутации или примечание об уникальных имплантах
        int reqRep = recipe.requiredReputation();
        boolean repOk = RipperdocRecipes.meetsReputation(player, recipe);
        int noteY = py + panelH - 40;
        int noteMaxW = panelW - 16;
        if (!repOk) {
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.req_rep", reqRep).getString(),
                    px + 8, noteY, noteMaxW, 0.58F, RED_ALERT, 0.98F);
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.your_rep", PerkManager.reputation(player), reqRep).getString(),
                    px + 8, noteY + 7, noteMaxW, 0.56F, 0xFF98A0, 0.92F);
        } else {
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.iconic_note_1").getString(),
                    px + 8, noteY, noteMaxW, 0.58F, 0x907078, 0.85F);
            drawFittedText(g, Component.translatable("ui.sandevistan.ripperdoc.iconic_note_2").getString(),
                    px + 8, noteY + 7, noteMaxW, 0.58F, 0x907078, 0.85F);
        }

        // Кнопка «СОБРАТЬ (УР. 1)»
        int btnX = px + 8;
        int btnY = py + panelH - 26;
        int btnW = panelW - 16;
        int btnH = 20;
        boolean btnHover = mouseX >= btnX && mouseX < btnX + btnW && mouseY >= btnY && mouseY < btnY + btnH;
        String craftBtnLabel = !repOk ? Component.translatable("ui.sandevistan.ripperdoc.btn.need_rep", reqRep).getString()
                : (canCraft ? Component.translatable("ui.sandevistan.ripperdoc.btn.craft").getString()
                : Component.translatable("ui.sandevistan.ripperdoc.btn.missing_resources").getString());
        drawActionButton(g, btnX, btnY, btnW, btnH, craftBtnLabel, canCraft, btnHover);
    }

    private void drawStatusBanner(GuiGraphicsExtractor g, int x, int y, int w, int h, int col,
                                  String l1, String l2, String l3) {
        g.fill(x, y, x + w, y + h, 0xCC180C14);
        drawBorder(g, x, y, x + w, y + h, HoloUi.argb(0.90F, col));
        int innerW = w - 10;
        drawFittedText(g, l1, x + 5, y + 5, innerW, 0.68F, col, 0.98F);

        float bodyScale = 0.62F;
        int wrapPx = Math.max(24, Math.round(innerW / bodyScale));
        int lineStep = 7;
        int curY = y + 15;
        int maxY = y + h - 6;

        for (FormattedCharSequence seq : this.font.split(Component.literal(l2), wrapPx)) {
            if (curY > maxY) break;
            g.pose().pushMatrix();
            g.pose().translate(x + 5, curY);
            g.pose().scale(bodyScale, bodyScale);
            g.text(this.font, seq, 0, 0, HoloUi.argb(0.92F, 0xD8D8E0), false);
            g.pose().popMatrix();
            curY += lineStep;
        }
        for (FormattedCharSequence seq : this.font.split(Component.literal(l3), wrapPx)) {
            if (curY > maxY) break;
            g.pose().pushMatrix();
            g.pose().translate(x + 5, curY);
            g.pose().scale(bodyScale, bodyScale);
            g.text(this.font, seq, 0, 0, HoloUi.argb(0.90F, 0xB8C0CC), false);
            g.pose().popMatrix();
            curY += lineStep;
        }
    }

    private void drawStatLine(GuiGraphicsExtractor g, int x, int y, String k, String v, int vCol) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.68F, 0.68F);
        HoloUi.text(g, this.font, k, 0, 0, 0xB8C2CC, 0.92F);
        int kw = this.font.width(k) + 4;
        HoloUi.text(g, this.font, v, kw, 0, vCol, 0.98F);
        g.pose().popMatrix();
    }

    private int drawBonusLines(GuiGraphicsExtractor g, int x, int y,
                               CyberwareUpgradeData cur, CyberwareUpgradeData next) {
        if (cur == null) return y;
        if (cur.bonusHealth() > 0.05F || (next != null && next.bonusHealth() > 0.05F)) {
            String s = next != null
                    ? String.format(Locale.ROOT, "+%.1f -> +%.1f HP", cur.bonusHealth(), next.bonusHealth())
                    : String.format(Locale.ROOT, "+%.1f HP", cur.bonusHealth());
            drawStatLine(g, x, y, Component.translatable("ui.sandevistan.ripperdoc.stat.health").getString(), s, CYAN);
            y += 9;
        }
        if (cur.bonusBlastRes() > 0.05F || (next != null && next.bonusBlastRes() > 0.05F)) {
            String s = next != null
                    ? String.format(Locale.ROOT, "+%.1f%% -> +%.1f%%", cur.bonusBlastRes(), next.bonusBlastRes())
                    : String.format(Locale.ROOT, "+%.1f%%", cur.bonusBlastRes());
            drawStatLine(g, x, y, Component.translatable("ui.sandevistan.ripperdoc.stat.blast_res").getString(), s, CYAN);
            y += 9;
        }
        if (cur.bonusMeleeDmg() > 0.05F || (next != null && next.bonusMeleeDmg() > 0.05F)) {
            String s = next != null
                    ? String.format(Locale.ROOT, "+%.1f%% -> +%.1f%%", cur.bonusMeleeDmg(), next.bonusMeleeDmg())
                    : String.format(Locale.ROOT, "+%.1f%%", cur.bonusMeleeDmg());
            drawStatLine(g, x, y, Component.translatable("ui.sandevistan.ripperdoc.stat.melee_dmg").getString(), s, CYAN);
            y += 9;
        }
        if (cur.bonusMeleeRes() > 0.05F || (next != null && next.bonusMeleeRes() > 0.05F)) {
            String s = next != null
                    ? String.format(Locale.ROOT, "+%.1f%% -> +%.1f%%", cur.bonusMeleeRes(), next.bonusMeleeRes())
                    : String.format(Locale.ROOT, "+%.1f%%", cur.bonusMeleeRes());
            drawStatLine(g, x, y, Component.translatable("ui.sandevistan.ripperdoc.stat.melee_res").getString(), s, CYAN);
            y += 9;
        }
        return y;
    }

    private void drawActionButton(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                  String label, boolean enabled, boolean hover) {
        int col = enabled ? (hover ? CYAN : AMBER) : 0x524854;
        int bg = enabled ? (hover ? 0xCC12303C : 0xCC2C1E0A) : 0xAA16121A;
        if (enabled && hover) {
            HoloUi.glow(g, x, y, x + w, y + h, CYAN, 0.22F, 2);
        }
        g.fill(x, y, x + w, y + h, bg);
        drawBorder(g, x, y, x + w, y + h, HoloUi.argb(enabled ? 0.95F : 0.45F, col));

        int rawW = Math.max(1, this.font.width(label));
        float scale = Math.min(label.length() > 16 ? 0.66F : 0.78F, (w - 8.0F) / rawW);
        int tw = Math.round(rawW * scale);
        g.pose().pushMatrix();
        g.pose().translate(x + (w - tw) * 0.5F, y + (h - 8.0F * scale) * 0.5F);
        g.pose().scale(scale, scale);
        HoloUi.text(g, this.font, label, 0, 0, enabled ? (hover ? 0xFFFFFF : AMBER) : 0x807484, 0.98F);
        g.pose().popMatrix();
    }

    private void drawFittedText(GuiGraphicsExtractor g, String text, int x, int y, int maxWidth,
                                float maxScale, int rgb, float alpha) {
        int rawW = Math.max(1, this.font.width(text));
        float scale = Math.min(maxScale, (float) maxWidth / rawW);
        float yOff = (maxScale - scale) * 4.0F;
        g.pose().pushMatrix();
        g.pose().translate(x, y + yOff);
        g.pose().scale(scale, scale);
        HoloUi.text(g, this.font, text, 0, 0, rgb, alpha);
        g.pose().popMatrix();
    }

    private void drawCenteredWrappedText(GuiGraphicsExtractor g, Component text, int centerX, int centerY,
                                         int maxWidth, float scale, int rgb, float alpha) {
        int wrapPx = Math.max(24, Math.round(maxWidth / scale));
        List<FormattedCharSequence> lines = this.font.split(text, wrapPx);
        if (lines.isEmpty()) return;
        float lineH = 10.0F * scale;
        float totalH = lines.size() * lineH;
        float startY = centerY - totalH * 0.5F;
        int argb = HoloUi.argb(alpha, rgb);
        for (int i = 0; i < lines.size(); i++) {
            FormattedCharSequence seq = lines.get(i);
            float lw = this.font.width(seq) * scale;
            g.pose().pushMatrix();
            g.pose().translate(centerX - lw * 0.5F, startY + i * lineH);
            g.pose().scale(scale, scale);
            g.text(this.font, seq, 0, 0, argb, false);
            g.pose().popMatrix();
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        double mx = event.x();
        double my = event.y();

        // Кнопка [X]
        int closeX = this.leftPos + WIN_W - 17;
        int closeY = this.topPos + 4;
        if (mx >= closeX && mx < closeX + 13 && my >= closeY && my < closeY + 13) {
            this.onClose();
            return true;
        }

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) return super.mouseClicked(event, doubleClick);

        // Переключение вкладок в верхней панели: [ УЛУЧШЕНИЯ ] / [ КРАФТЫ ]
        int tabY = this.topPos + 3;
        if (my >= tabY && my < tabY + 15) {
            if (mx >= this.leftPos + 74 && mx < this.leftPos + 150) {
                if (craftTab) {
                    craftTab = false;
                    player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.40F, 1.30F);
                }
                return true;
            }
            if (mx >= this.leftPos + 154 && mx < this.leftPos + 216) {
                if (!craftTab) {
                    craftTab = true;
                    player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.40F, 1.42F);
                }
                return true;
            }
        }

        int lx = this.leftPos + 104;
        int ly = this.topPos + 38;
        int rowH = 26;
        int maxVisible = 7;

        int btnX = this.leftPos + 238;
        int btnY = this.topPos + 26 + 196 - 26;
        int btnW = 130 - 16;
        int btnH = 20;

        if (!craftTab) {
            List<Entry> entries = collectImplants(player);
            if (mx >= lx && mx < lx + 120 && my >= ly && my < ly + maxVisible * rowH) {
                int row = (int) ((my - ly) / rowH);
                int idx = row + scrollOffset;
                if (idx >= 0 && idx < entries.size()) {
                    selectedIdx = idx;
                    player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.40F, 1.35F);
                    return true;
                }
            }
            if (mx >= btnX && mx < btnX + btnW && my >= btnY && my < btnY + btnH && !entries.isEmpty()) {
                selectedIdx = Mth.clamp(selectedIdx, 0, entries.size() - 1);
                Entry sel = entries.get(selectedIdx);
                ItemStack stack = sel.stack();
                if (!CyberwareUpgradeHelper.canUpgrade(stack)) {
                    player.playSound(ModSounds.QUICKHACK_FAIL, 0.60F, 0.85F);
                    return true;
                }
                CyberwareTier next = CyberwareUpgradeHelper.getTier(stack).next();
                boolean repBlocked = !player.getAbilities().instabuild && next != null
                        && PerkManager.reputation(player) < PerkManager.requiredReputationForTier(next);
                boolean blockedByCap = false;
                if (sel.equipped() && next != null) {
                    ImplantSlot.Kind kind = ImplantSlot.Kind.values()[sel.slotIndex()];
                    int proj = CyberwareUpgradeManager.projectedTotalLoadAfterUpgrade(player, kind, stack, next);
                    if (proj > CyberwareCapacity.maxCapacity(player)) {
                        blockedByCap = true;
                    }
                }
                if (repBlocked || blockedByCap || !CyberwareUpgradeHelper.hasEnoughComponents(player, stack)) {
                    player.playSound(ModSounds.QUICKHACK_FAIL, 0.60F, 0.85F);
                    return true;
                }
                ClientPlayNetworking.send(new RipperdocUpgradePayload(sel.equipped(), sel.slotIndex()));
                flashUntilMs = System.currentTimeMillis() + 550L;
                return true;
            }
        } else {
            List<RipperdocRecipes.Recipe> recipes = RipperdocRecipes.ALL;
            if (mx >= lx && mx < lx + 120 && my >= ly && my < ly + maxVisible * rowH) {
                int row = (int) ((my - ly) / rowH);
                int idx = row + craftScrollOffset;
                if (idx >= 0 && idx < recipes.size()) {
                    selectedRecipeIdx = idx;
                    player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.40F, 1.35F);
                    return true;
                }
            }
            if (mx >= btnX && mx < btnX + btnW && my >= btnY && my < btnY + btnH && !recipes.isEmpty()) {
                selectedRecipeIdx = Mth.clamp(selectedRecipeIdx, 0, recipes.size() - 1);
                RipperdocRecipes.Recipe sel = recipes.get(selectedRecipeIdx);
                if (!RipperdocRecipes.canCraft(player, sel)) {
                    player.playSound(ModSounds.QUICKHACK_FAIL, 0.60F, 0.85F);
                    return true;
                }
                ClientPlayNetworking.send(new RipperdocCraftPayload(sel.id()));
                flashUntilMs = System.currentTimeMillis() + 550L;
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            if (!craftTab) {
                int maxScroll = Math.max(0, collectImplants(player).size() - 7);
                scrollOffset = Mth.clamp(scrollOffset - (int) Math.signum(scrollY), 0, maxScroll);
            } else {
                int maxScroll = Math.max(0, RipperdocRecipes.ALL.size() - 7);
                craftScrollOffset = Mth.clamp(craftScrollOffset - (int) Math.signum(scrollY), 0, maxScroll);
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private static void drawSmallChevron(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + 6, y + 6, 0xE8161108);
        g.fill(x, y, x + 6, y + 1, 0xFFFFD828);
        g.fill(x, y + 5, x + 6, y + 6, 0xFFFFD828);
        g.fill(x, y, x + 1, y + 6, 0xFFFFD828);
        g.fill(x + 5, y, x + 6, y + 6, 0xFFFFD828);
        g.fill(x + 2, y + 2, x + 4, y + 3, 0xFFFFEE42);
        g.fill(x + 1, y + 3, x + 3, y + 4, 0xFFFFEE42);
        g.fill(x + 3, y + 3, x + 5, y + 4, 0xFFFFEE42);
    }

    private static void drawBorder(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int col) {
        g.fill(x0, y0, x1, y0 + 1, col);
        g.fill(x0, y1 - 1, x1, y1, col);
        g.fill(x0, y0, x0 + 1, y1, col);
        g.fill(x1 - 1, y0, x1, y1, col);
    }
}
