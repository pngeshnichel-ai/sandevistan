package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.PerkActionPayload;
import com.smi7i.sandevistan.PerkBranch;
import com.smi7i.sandevistan.PerkData;
import com.smi7i.sandevistan.PerkManager;
import com.smi7i.sandevistan.PerkNode;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Вкладка «НАВЫКИ» (Древо навыков / Perks) внутри CyberwareScreen, оформленная в стиле Cyberpunk 2077 2.0:
 * - Шапка: слева УРОВЕНЬ + бирюзовая шкала РЕПУТАЦИЯ, по центру переключатель ветки [A] < ВЕТКА > [D],
 *   справа счётчик ОЧКИ НАВЫКОВ + кнопки [+1 ОЧКО (5 LVL)] и [СБРОС];
 * - Прокручиваемый холст (колёсико мыши + перетаскивание мышью + скроллбар справа) с scissor-обрезкой;
 * - Древо снизу вверх (НОВИЧОК -> ПРОФИ -> ФЕНОМЕН -> ЛЕГЕНДА) с красной линией-замком перед ромб-ультами;
 * - Прокачанные узлы/линии — золотисто-жёлтые с подсветкой; доступные — бирюзовые; закрытые — тёмно-красные;
 * - При наведении на любой узел рисуется голографическая карточка с названием, тегом категории, рангом, описанием и требованиями.
 */
public final class PerkTreeView {
    private static final int GOLD = 0xF5C838;
    private static final int GOLD_DARK = 0x7A5A12;
    private static final int CYAN = 0x2CE8F5;
    private static final int CRIMSON = 0xD82B3E;
    private static final int LOCKED_RED = 0x7E222E;
    private static final int LOCKED_BG = 0xCC1E0B10;
    private static final int AVAIL_BG = 0xD80A1822;
    private static final int OWNED_BG = 0xDC241A08;

    // Геометрия прокручиваемой области древа относительно (x0, y0)
    private static final int VIEW_TOP_OFFSET = 45;
    private static final int VIEW_BOTTOM_MARGIN = 13;
    private static final int CANVAS_HEIGHT = 240;

    private PerkBranch activeBranch = PerkBranch.TECH;
    private float scrollY = 72.0F; // По умолчанию показываем нижнюю часть (Новичок..Феномен), вверх -> Легенда
    private boolean draggingCanvas = false;
    private boolean didDrag = false;
    private double lastDragY = 0.0;

    public PerkBranch getActiveBranch() {
        return activeBranch;
    }

    private static int viewportHeight(int screenH) {
        return Math.max(80, screenH - VIEW_TOP_OFFSET - VIEW_BOTTOM_MARGIN);
    }

    private static float maxScroll(int screenH) {
        return Math.max(0.0F, CANVAS_HEIGHT - viewportHeight(screenH));
    }

    private void resetScrollForBranch(int screenH) {
        this.scrollY = maxScroll(screenH);
    }

    private boolean isInsideViewport(double mx, double my, int x0, int y0, int w, int h) {
        return mx >= x0 + 4 && mx <= x0 + w - 4
                && my >= y0 + VIEW_TOP_OFFSET && my <= y0 + h - VIEW_BOTTOM_MARGIN;
    }

    public boolean keyPressed(KeyEvent event, int screenH) {
        int key = event.key();
        if (key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_LEFT) {
            activeBranch = activeBranch.prev();
            resetScrollForBranch(screenH);
            playClick(1.20F);
            return true;
        }
        if (key == GLFW.GLFW_KEY_D || key == GLFW.GLFW_KEY_RIGHT) {
            activeBranch = activeBranch.next();
            resetScrollForBranch(screenH);
            playClick(1.30F);
            return true;
        }
        if (key == GLFW.GLFW_KEY_W || key == GLFW.GLFW_KEY_UP) {
            scrollY = Mth.clamp(scrollY - 28.0F, 0.0F, maxScroll(screenH));
            return true;
        }
        if (key == GLFW.GLFW_KEY_S || key == GLFW.GLFW_KEY_DOWN) {
            scrollY = Mth.clamp(scrollY + 28.0F, 0.0F, maxScroll(screenH));
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(double mx, double my, double scrollDeltaY, int x0, int y0, int w, int h) {
        if (!isInsideViewport(mx, my, x0, y0, w, h)) return false;
        float max = maxScroll(h);
        if (max <= 0.0F) return false;
        scrollY = Mth.clamp(scrollY - (float) (scrollDeltaY * 22.0), 0.0F, max);
        return true;
    }

    public boolean mouseClicked(MouseButtonEvent event, int x0, int y0, int imageWidth, int imageHeight) {
        if (event.button() != 0) return false;
        double mx = event.x();
        double my = event.y();

        // Стрелки переключения ветки < ВЕТКА > (строго синхронизированы с drawSubHeader, без наложений)
        int centerX = x0 + 164;
        int arrowY = y0 + 22;
        if (mx >= centerX - 56 && mx <= centerX - 41 && my >= arrowY && my <= arrowY + 11) {
            activeBranch = activeBranch.prev();
            resetScrollForBranch(imageHeight);
            playClick(1.20F);
            return true;
        }
        if (mx >= centerX + 41 && mx <= centerX + 56 && my >= arrowY && my <= arrowY + 11) {
            activeBranch = activeBranch.next();
            resetScrollForBranch(imageHeight);
            playClick(1.30F);
            return true;
        }

        // Кнопка конвертации опыта: [+1 ОЧКО (5 LVL)] (отступ 16px от правой стрелки D ►)
        int convX = x0 + imageWidth - 108; // x0 + 236..300 (64px)
        int convY = y0 + 21;
        if (mx >= convX && mx < convX + 64 && my >= convY && my < convY + 11) {
            ClientPlayNetworking.send(new PerkActionPayload(PerkActionPayload.ACTION_CONVERT_XP, ""));
            playClick(1.40F);
            return true;
        }

        // Кнопка сброса перков: [СБРОС] (отступ 4px от кнопки конвертации)
        int respecX = x0 + imageWidth - 40; // x0 + 304..338 (34px)
        int respecY = y0 + 21;
        if (mx >= respecX && mx < respecX + 34 && my >= respecY && my < respecY + 11) {
            ClientPlayNetworking.send(new PerkActionPayload(PerkActionPayload.ACTION_RESPEC, ""));
            playClick(0.90F);
            return true;
        }

        // Внутри прокручиваемой области: либо клик по узлу, либо начало перетаскивания холста
        if (isInsideViewport(mx, my, x0, y0, imageWidth, imageHeight)) {
            Minecraft mc = Minecraft.getInstance();
            PerkData data = PerkManager.get(mc.player);
            PerkNode hit = findHoveredNode(x0, y0, imageWidth, imageHeight, mx, my);
            if (hit != null) {
                if (data.canUpgrade(hit)) {
                    ClientPlayNetworking.send(new PerkActionPayload(PerkActionPayload.ACTION_UPGRADE, hit.id));
                    playClick(1.50F);
                } else if (mc.player != null) {
                    mc.player.playSound(com.smi7i.sandevistan.ModSounds.QUICKHACK_FAIL, 0.55F, 0.85F);
                }
                return true;
            }
            draggingCanvas = true;
            didDrag = false;
            lastDragY = my;
            return true;
        }
        return false;
    }

    public boolean mouseDragged(MouseButtonEvent event, int imageHeight) {
        if (!draggingCanvas || event.button() != 0) return false;
        double dy = event.y() - lastDragY;
        lastDragY = event.y();
        if (Math.abs(dy) > 0.25) {
            didDrag = true;
            scrollY = Mth.clamp(scrollY - (float) dy, 0.0F, maxScroll(imageHeight));
        }
        return true;
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingCanvas && event.button() == 0) {
            draggingCanvas = false;
            return didDrag;
        }
        return false;
    }

    public void render(GuiGraphicsExtractor g, Font font, int x0, int y0, int w, int h,
                       int mouseX, int mouseY, long now, float flick) {
        Minecraft mc = Minecraft.getInstance();
        PerkData data = PerkManager.get(mc.player);
        float maxScr = maxScroll(h);
        scrollY = Mth.clamp(scrollY, 0.0F, maxScr);
        int scrollPx = Math.round(scrollY);

        // ===== 1. Верхняя шапка вкладки НАВЫКИ =====
        drawSubHeader(g, font, x0, y0, w, data, mouseX, mouseY, flick);

        int viewX0 = x0 + 4;
        int viewY0 = y0 + VIEW_TOP_OFFSET;
        int viewX1 = x0 + w - 4;
        int viewY1 = y0 + h - VIEW_BOTTOM_MARGIN;
        int canvasTop = viewY0 - scrollPx;

        PerkNode hovered = findHoveredNode(x0, y0, w, h, mouseX, mouseY);
        List<PerkNode> nodes = PerkNode.forBranch(activeBranch);

        // ===== 2. Прокручиваемый холст древа с scissor-обрезкой =====
        g.enableScissor(viewX0, viewY0, viewX1, viewY1);

        // Сетка тиров справа (ЛЕГЕНДА / ФЕНОМЕН / ПРОФИ / НОВИЧОК) и линия-замок перед ультами
        drawTierLabelsAndLockLine(g, font, x0, canvasTop, w, data, flick);

        // Соединительные провода между узлами (рисуются под узлами)
        for (PerkNode node : nodes) {
            PerkNode parent = node.parent();
            if (parent == null) continue;
            int rank = data.rankOf(node);
            boolean avail = data.meetsRequirements(node);
            int wireCol = rank > 0 ? GOLD : (avail ? CYAN : LOCKED_RED);
            float wireAlpha = rank > 0 ? 0.92F : (avail ? 0.72F : 0.42F);
            drawCircuitWire(g, x0 + parent.relX, canvasTop + parent.relY,
                    x0 + node.relX, canvasTop + node.relY, wireCol, wireAlpha * flick);
        }

        // Узлы древа (основные квадраты, мини-перки и ромбы-ульты)
        for (PerkNode node : nodes) {
            drawNode(g, font, x0 + node.relX, canvasTop + node.relY, node, data, node == hovered, now, flick);
        }

        g.disableScissor();

        // ===== 3. Тонкий скроллбар справа и индикаторы прокрутки =====
        if (maxScr > 0.5F) {
            int trackX = x0 + w - 6;
            int trackY0 = viewY0 + 3;
            int trackY1 = viewY1 - 3;
            int trackH = trackY1 - trackY0;
            g.fill(trackX, trackY0, trackX + 2, trackY1, 0x552CE8F5);
            int thumbH = Math.max(22, Math.round(trackH * (viewportHeight(h) / (float) CANVAS_HEIGHT)));
            int thumbY = trackY0 + Math.round((trackH - thumbH) * (scrollY / maxScr));
            g.fill(trackX - 1, thumbY, trackX + 3, thumbY + thumbH, HoloUi.argb(0.88F * flick, CYAN));

            if (scrollY > 4.0F) {
                drawSmall(g, font, "▲ " + Component.translatable(PerkBranch.Tier.LEGEND.translationKey()).getString().toUpperCase(java.util.Locale.ROOT), x0 + 8, viewY0 + 2, CRIMSON, 0.85F * flick, 0.52F);
            }
            if (scrollY < maxScr - 4.0F) {
                drawSmall(g, font, "▼ " + Component.translatable(PerkBranch.Tier.ROOKIE.translationKey()).getString().toUpperCase(java.util.Locale.ROOT), x0 + 8, viewY1 - 8, CYAN, 0.80F * flick, 0.52F);
            }
        }

        // ===== 4. Подсказка в самом низу =====
        String footer = Component.translatable("ui.sandevistan.perks.footer", data.pointsInBranch(activeBranch)).getString();
        int fw = Math.round(font.width(footer) * 0.54F);
        drawSmall(g, font, footer, x0 + (w - fw) / 2, y0 + h - 10, 0x8CA4B2, 0.85F, 0.54F);

        // ===== 5. Голографическая карточка описания при наведении (поверх scissor) =====
        if (hovered != null) {
            drawTooltipCard(g, font, x0, y0, w, h, hovered, data, mouseX, mouseY, flick);
        }
    }

    private void drawSubHeader(GuiGraphicsExtractor g, Font font, int x0, int y0, int w,
                               PerkData data, int mouseX, int mouseY, float flick) {
        int hy0 = y0 + 19;
        int hy1 = y0 + 44;
        g.fill(x0 + 2, hy0, x0 + w - 2, hy1, 0x9010070E);
        g.fill(x0 + 2, hy1 - 1, x0 + w - 2, hy1, HoloUi.argb(0.42F, CRIMSON));

        // --- 1. Левый блок (x0 + 6 .. x0 + 93): компактный УР. + шкала РЕПУТАЦИЯ (0..100) ---
        int lvl = data.streetCredLevel();
        String lvlText = Component.translatable("ui.sandevistan.perks.lvl", lvl).getString();
        float lvlScale = 0.62F;
        int lw = Math.round(font.width(lvlText) * lvlScale) + 5;
        g.fill(x0 + 6, hy0 + 4, x0 + 6 + lw, hy0 + 15, HoloUi.argb(0.90F, CYAN));
        drawSmall(g, font, lvlText, x0 + 8, hy0 + 6, 0x0A0810, 1.0F, lvlScale);

        int credX = x0 + 9 + lw;
        String credLabel = Component.translatable("ui.sandevistan.perks.reputation", data.reputation(), PerkData.MAX_REPUTATION).getString();
        drawSmall(g, font, credLabel, credX, hy0 + 3, CYAN, 0.92F, 0.50F);
        int barW = Math.min(58, Math.max(40, (x0 + 93) - credX));
        int barY = hy0 + 12;
        g.fill(credX, barY, credX + barW, barY + 4, 0xA00A1620);
        int fill = Math.round(barW * data.reputationProgress());
        if (fill > 0) {
            g.fill(credX, barY, credX + fill, barY + 4, HoloUi.argb(0.95F * flick, CYAN));
        }
        g.fill(credX, barY, credX + barW, barY + 1, HoloUi.argb(0.50F, CYAN));

        // --- 2. Центральный блок (x0 + 108 .. x0 + 220, центр = x0 + 164): чёткий отступ 15px слева и 16px справа ---
        int centerX = x0 + 164;
        String branchName = Component.translatable(activeBranch.translationKey()).getString().toUpperCase(java.util.Locale.ROOT);
        int bPts = data.pointsInBranch(activeBranch);
        String centerLabel = branchName + " " + bPts;
        float bScale = branchName.length() > 10 ? 0.58F : 0.68F;
        int bw = Math.round(font.width(centerLabel) * bScale);

        int arrowY = hy0 + 3;
        int leftBtnX = centerX - 56;  // x0 + 108..123
        int rightBtnX = centerX + 41; // x0 + 205..220
        boolean hoverL = mouseX >= leftBtnX && mouseX <= leftBtnX + 15 && mouseY >= arrowY && mouseY <= arrowY + 11;
        boolean hoverR = mouseX >= rightBtnX && mouseX <= rightBtnX + 15 && mouseY >= arrowY && mouseY <= arrowY + 11;
        drawArrowBadge(g, font, leftBtnX, arrowY, "◄ A", hoverL);
        drawArrowBadge(g, font, rightBtnX, arrowY, "D ►", hoverR);

        drawSmall(g, font, centerLabel, centerX - bw / 2, hy0 + 6, activeBranch.accentRgb, 0.98F * flick, bScale);
        PerkBranch[] allBranches = PerkBranch.values();
        int dotsW = allBranches.length * 10 - 4;
        int dotStartX = centerX - dotsW / 2;
        for (int i = 0; i < allBranches.length; i++) {
            PerkBranch b = allBranches[i];
            boolean cur = b == activeBranch;
            int dx = dotStartX + i * 10;
            g.fill(dx, hy0 + 18, dx + 6, hy0 + 20, HoloUi.argb(cur ? 0.98F : 0.35F, cur ? b.accentRgb : 0x708898));
        }

        // --- 3. Правый блок (x0 + 236 .. x0 + 338): аккуратно разнесённые кнопки и счётчики без касания рамок ---
        int convX = x0 + w - 108; // x0 + 236..300 (64px)
        int convY = hy0 + 2;
        boolean hConv = mouseX >= convX && mouseX < convX + 64 && mouseY >= convY && mouseY < convY + 11;
        Minecraft mc = Minecraft.getInstance();
        boolean canConv = mc.player != null && (mc.player.getAbilities().instabuild || mc.player.experienceLevel >= PerkManager.XP_LEVELS_PER_POINT);
        int convCol = canConv ? (hConv ? CYAN : GOLD) : LOCKED_RED;
        g.fill(convX, convY, convX + 64, convY + 11, hConv ? 0xD814242E : 0xB8140E12);
        drawRectBorder(g, convX, convY, convX + 64, convY + 11, HoloUi.argb(0.85F, convCol));
        String convTxt = Component.translatable("ui.sandevistan.perks.convert_xp", PerkManager.XP_LEVELS_PER_POINT).getString();
        float convSc = 0.50F;
        int convTw = Math.round(font.width(convTxt) * convSc);
        drawSmall(g, font, convTxt, convX + (64 - convTw) / 2, convY + 3, convCol, 0.96F, convSc);

        int respecX = x0 + w - 40; // x0 + 304..338 (34px, зазор 4px от convX)
        int respecY = hy0 + 2;
        boolean hRespec = mouseX >= respecX && mouseX < respecX + 34 && mouseY >= respecY && mouseY < respecY + 11;
        int resCol = data.totalSpentPoints() > 0 ? (hRespec ? CYAN : CRIMSON) : LOCKED_RED;
        g.fill(respecX, respecY, respecX + 34, respecY + 11, hRespec ? 0xD8261018 : 0xB8140A10);
        drawRectBorder(g, respecX, respecY, respecX + 34, respecY + 11, HoloUi.argb(0.85F, resCol));
        String resTxt = Component.translatable("ui.sandevistan.perks.respec").getString();
        float resSc = 0.54F;
        int resTw = Math.round(font.width(resTxt) * resSc);
        drawSmall(g, font, resTxt, respecX + (34 - resTw) / 2, respecY + 3, resCol, 0.96F, resSc);

        // Нижняя строка правого блока: слева XP, справа ОЧКИ НАВЫКОВ
        int bottomRowY = hy0 + 16;
        if (mc.player != null) {
            int rem = mc.player.experienceLevel % PerkManager.XP_LEVELS_PER_POINT;
            String xpNext = "XP: " + rem + "/" + PerkManager.XP_LEVELS_PER_POINT + " LVL";
            drawSmall(g, font, xpNext, convX, bottomRowY, 0x6AA4B8, 0.88F, 0.52F);
        }
        String ptsStr = Component.translatable("ui.sandevistan.perks.points", data.perkPoints()).getString();
        float ptsSc = 0.56F;
        int pw = Math.round(font.width(ptsStr) * ptsSc);
        drawSmall(g, font, ptsStr, (x0 + w - 6) - pw, bottomRowY, data.perkPoints() > 0 ? GOLD : 0x907860, 0.96F, ptsSc);
    }

    private void drawArrowBadge(GuiGraphicsExtractor g, Font font, int x, int y, String text, boolean hover) {
        int col = hover ? CYAN : 0x72A8B8;
        g.fill(x, y, x + 15, y + 11, hover ? 0xD0122834 : 0x900C121A);
        drawRectBorder(g, x, y, x + 15, y + 11, HoloUi.argb(hover ? 0.95F : 0.55F, col));
        float sc = 0.50F;
        int tw = Math.round(font.width(text) * sc);
        drawSmall(g, font, text, x + (15 - tw) / 2, y + 3, col, 0.96F, sc);
    }

    private void drawTierLabelsAndLockLine(GuiGraphicsExtractor g, Font font, int x0, int canvasTop, int w,
                                           PerkData data, float flick) {
        boolean anyUltOwned = false;
        boolean anyUltUnlocked = false;
        for (PerkNode n : PerkNode.forBranch(activeBranch)) {
            if (n.kind == PerkNode.Kind.ULTIMATE) {
                if (data.rankOf(n) > 0) anyUltOwned = true;
                if (data.rankOf(n) > 0 || data.meetsRequirements(n)) anyUltUnlocked = true;
            }
        }

        // Красная (или золотая/бирюзовая) горизонтальная линия-замок между ФЕНОМЕНОМ и ЛЕГЕНДОЙ
        int lockY = canvasTop + 58;
        int lineCol = anyUltOwned ? GOLD : (anyUltUnlocked ? CYAN : CRIMSON);
        HoloUi.glow(g, x0 + 18, lockY, x0 + w - 62, lockY + 1, lineCol, (anyUltUnlocked ? 0.18F : 0.30F) * flick, 2);
        g.fill(x0 + 18, lockY, x0 + w - 62, lockY + 1, HoloUi.argb(anyUltUnlocked ? 0.55F : 0.88F, lineCol));

        if (!anyUltUnlocked) {
            int lx = x0 + 154;
            g.fill(lx - 4, lockY - 4, lx + 5, lockY + 5, 0xE81C080E);
            drawRectBorder(g, lx - 4, lockY - 4, lx + 5, lockY + 5, HoloUi.argb(0.95F, CRIMSON));
            g.fill(lx - 1, lockY - 2, lx + 2, lockY, HoloUi.argb(0.95F, CRIMSON));
            g.fill(lx - 2, lockY, lx + 3, lockY + 3, HoloUi.argb(0.95F, 0xFF6070));
        }

        // Подписи тиров справа (не пересекаются со скроллбаром и узлами)
        int labelRight = x0 + w - 12;
        drawRightTierLabel(g, font, PerkBranch.Tier.LEGEND, labelRight, canvasTop + 24, anyUltUnlocked ? CYAN : CRIMSON);
        drawRightTierLabel(g, font, PerkBranch.Tier.PHENOM, labelRight, canvasTop + 88, 0x628090);
        drawRightTierLabel(g, font, PerkBranch.Tier.PRO, labelRight, canvasTop + 144, 0x628090);
        drawRightTierLabel(g, font, PerkBranch.Tier.ROOKIE, labelRight, canvasTop + 200, 0x628090);
    }

    private void drawRightTierLabel(GuiGraphicsExtractor g, Font font, PerkBranch.Tier tier, int rightX, int y, int col) {
        String txt = Component.translatable(tier.translationKey()).getString().toUpperCase(java.util.Locale.ROOT);
        float sc = 0.54F;
        int tw = Math.round(font.width(txt) * sc);
        drawSmall(g, font, txt, rightX - tw, y, col, 0.82F, sc);
    }

    private void drawCircuitWire(GuiGraphicsExtractor g, int xA, int yA, int xB, int yB, int rgb, float alpha) {
        int outer = HoloUi.argb(alpha * 0.45F, rgb);
        int inner = HoloUi.argb(alpha, rgb);
        if (xA == xB) {
            int top = Math.min(yA, yB);
            int bot = Math.max(yA, yB);
            g.fill(xA - 2, top, xA + 3, bot, outer);
            g.fill(xA - 1, top, xA + 2, bot, inner);
        } else if (yA == yB) {
            int left = Math.min(xA, xB);
            int right = Math.max(xA, xB);
            g.fill(left, yA - 2, right, yA + 3, outer);
            g.fill(left, yA - 1, right, yA + 2, inner);
        } else {
            int midY = (yA + yB) / 2;
            drawCircuitWire(g, xA, yA, xA, midY, rgb, alpha);
            drawCircuitWire(g, xA, midY, xB, midY, rgb, alpha);
            drawCircuitWire(g, xB, midY, xB, yB, rgb, alpha);
        }
    }

    private void drawNode(GuiGraphicsExtractor g, Font font, int cx, int cy, PerkNode node,
                          PerkData data, boolean hovered, long now, float flick) {
        int rank = data.rankOf(node);
        boolean owned = rank > 0;
        boolean avail = !owned && data.meetsRequirements(node);
        boolean canBuy = data.canUpgrade(node);

        int accent = owned ? GOLD : (avail ? CYAN : LOCKED_RED);
        int bg = owned ? OWNED_BG : (avail ? AVAIL_BG : LOCKED_BG);
        if (hovered && canBuy) {
            accent = 0xFFFFFF;
        }

        if (node.kind == PerkNode.Kind.ULTIMATE) {
            int r = 17;
            if (owned || hovered) {
                HoloUi.glow(g, cx - r + 3, cy - r + 3, cx + r - 3, cy + r - 3, owned ? GOLD : accent, 0.28F * flick, 4);
            }
            drawDiamond(g, cx, cy, r, bg, HoloUi.argb((owned || hovered ? 0.98F : avail ? 0.85F : 0.55F) * flick, accent));
            g.item(node.icon(), cx - 8, cy - 8);
            drawRankPill(g, font, cx, cy + r - 2, rank + "/" + node.maxRank, owned ? GOLD : (avail ? CYAN : CRIMSON));
        } else {
            int half = node.kind == PerkNode.Kind.MAIN ? 13 : 10;
            int x0 = cx - half;
            int y0 = cy - half;
            int x1 = cx + half;
            int y1 = cy + half;
            if (owned || hovered) {
                HoloUi.glow(g, x0, y0, x1, y1, owned ? GOLD : accent, (owned ? 0.22F : 0.16F) * flick, 3);
            }
            drawChamferedBox(g, x0, y0, x1, y1, bg,
                    HoloUi.argb((owned || hovered ? 0.96F : avail ? 0.82F : 0.52F) * flick, accent),
                    owned ? GOLD_DARK : 0);
            g.item(node.icon(), cx - 8, cy - 8);
            drawRankPill(g, font, cx, y1 - 2, rank + "/" + node.maxRank, owned ? GOLD : (avail ? CYAN : CRIMSON));
        }
    }

    private void drawChamferedBox(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1,
                                  int fill, int border, int innerTrim) {
        g.fill(x0 + 3, y0, x1 - 3, y1, fill);
        g.fill(x0, y0 + 3, x1, y1 - 3, fill);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill);

        g.fill(x0 + 3, y0, x1 - 3, y0 + 1, border);
        g.fill(x0 + 3, y1 - 1, x1 - 3, y1, border);
        g.fill(x0, y0 + 3, x0 + 1, y1 - 3, border);
        g.fill(x1 - 1, y0 + 3, x1, y1 - 3, border);
        for (int i = 0; i < 3; i++) {
            g.fill(x0 + i, y0 + 2 - i, x0 + i + 1, y0 + 3 - i, border);
            g.fill(x1 - 3 + i, y0 + i, x1 - 2 + i, y0 + i + 1, border);
            g.fill(x0 + i, y1 - 3 + i, x0 + i + 1, y1 - 2 + i, border);
            g.fill(x1 - 1 - i, y1 - 3 + i, x1 - i, y1 - 2 + i, border);
        }
        if (innerTrim != 0) {
            g.fill(x0 + 3, y0 + 2, x1 - 3, y0 + 3, HoloUi.argb(0.55F, innerTrim));
        }
    }

    private void drawDiamond(GuiGraphicsExtractor g, int cx, int cy, int r, int fill, int border) {
        for (int dy = -r; dy <= r; dy++) {
            int span = r - Math.abs(dy);
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, fill);
            g.fill(cx - span, cy + dy, cx - span + 2, cy + dy + 1, border);
            g.fill(cx + span - 1, cy + dy, cx + span + 1, cy + dy + 1, border);
        }
    }

    private void drawRankPill(GuiGraphicsExtractor g, Font font, int cx, int y, String txt, int col) {
        float sc = 0.56F;
        int tw = Math.round(font.width(txt) * sc);
        int pw = tw + 6;
        g.fill(cx - pw / 2, y, cx + pw / 2, y + 8, 0xE80A0810);
        drawRectBorder(g, cx - pw / 2, y, cx + pw / 2, y + 8, HoloUi.argb(0.85F, col));
        drawSmall(g, font, txt, cx - tw / 2, y + 2, col, 0.98F, sc);
    }

    private void drawTooltipCard(GuiGraphicsExtractor g, Font font, int x0, int y0, int w, int h,
                                 PerkNode node, PerkData data, int mouseX, int mouseY, float flick) {
        int rank = data.rankOf(node);
        boolean owned = rank > 0;
        boolean avail = data.meetsRequirements(node);
        boolean canBuy = data.canUpgrade(node);

        int cardW = 160;
        String name = Component.translatable(node.nameKey()).getString().toUpperCase(java.util.Locale.ROOT);
        String tierStr = Component.translatable(node.tier.translationKey()).getString().toUpperCase(java.util.Locale.ROOT);
        String catTag = node.category.localizedTag();
        String rankLine = Component.translatable("ui.sandevistan.perks.rank_line", tierStr, rank, node.maxRank).getString();
        List<FormattedCharSequence> descLines = font.split(Component.translatable(node.descKey()), 232);

        String reqLine;
        int reqCol;
        if (rank >= node.maxRank) {
            reqLine = Component.translatable("ui.sandevistan.perks.max_rank").getString();
            reqCol = GOLD;
        } else if (canBuy) {
            reqLine = Component.translatable("ui.sandevistan.perks.upgrade_hint").getString();
            reqCol = CYAN;
        } else if (!avail) {
            PerkNode p = node.parent();
            if (node.minBranchPoints > data.pointsInBranch(node.branch)) {
                reqLine = Component.translatable("ui.sandevistan.perks.need_branch_pts", node.minBranchPoints).getString();
            } else if (p != null) {
                reqLine = Component.translatable("ui.sandevistan.perks.need_parent", Component.translatable(p.nameKey()).getString()).getString();
            } else {
                reqLine = Component.translatable("ui.sandevistan.perks.locked").getString();
            }
            reqCol = CRIMSON;
        } else {
            reqLine = Component.translatable("ui.sandevistan.perks.no_points").getString();
            reqCol = CRIMSON;
        }

        int cardH = 38 + descLines.size() * 7;
        int cx = (mouseX + 12 + cardW <= x0 + w - 4) ? (mouseX + 12) : Math.max(x0 + 4, mouseX - cardW - 10);
        int cy = Math.max(y0 + 46, Math.min(y0 + h - cardH - 6, mouseY - cardH / 2));

        int accent = owned ? GOLD : (avail ? CYAN : CRIMSON);
        HoloUi.glow(g, cx, cy, cx + cardW, cy + cardH, accent, 0.22F * flick, 3);
        g.fill(cx, cy, cx + cardW, cy + cardH, 0xF40B0812);
        drawRectBorder(g, cx, cy, cx + cardW, cy + cardH, HoloUi.argb(0.92F, accent));
        g.fill(cx, cy, cx + 3, cy + cardH, HoloUi.argb(0.98F, accent));

        drawSmall(g, font, name, cx + 6, cy + 5, accent, 0.98F, 0.68F);
        drawSmall(g, font, rankLine, cx + 6, cy + 14, 0x98B6C4, 0.90F, 0.54F);
        int tagW = Math.round(font.width(catTag) * 0.54F);
        drawSmall(g, font, catTag, cx + cardW - tagW - 6, cy + 14, node.category.rgb, 0.95F, 0.54F);
        g.fill(cx + 6, cy + 21, cx + cardW - 6, cy + 22, HoloUi.argb(0.35F, accent));

        int dy = cy + 25;
        for (FormattedCharSequence line : descLines) {
            g.pose().pushMatrix();
            g.pose().translate(cx + 6, dy);
            g.pose().scale(0.62F, 0.62F);
            g.text(font, line, 0, 0, 0xFFE6F0F4, false);
            g.pose().popMatrix();
            dy += 7;
        }

        drawSmall(g, font, reqLine, cx + 6, cy + cardH - 9, reqCol, 0.96F, 0.56F);
    }

    @Nullable
    private PerkNode findHoveredNode(int x0, int y0, int w, int h, double mx, double my) {
        if (!isInsideViewport(mx, my, x0, y0, w, h)) return null;
        int canvasTop = y0 + VIEW_TOP_OFFSET - Math.round(scrollY);
        for (PerkNode node : PerkNode.forBranch(activeBranch)) {
            int cx = x0 + node.relX;
            int cy = canvasTop + node.relY;
            int hitR = node.kind == PerkNode.Kind.ULTIMATE ? 17 : (node.kind == PerkNode.Kind.MAIN ? 14 : 11);
            if (Math.abs(mx - cx) <= hitR && Math.abs(my - cy) <= hitR) {
                return node;
            }
        }
        return null;
    }

    private static void drawRectBorder(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int col) {
        g.fill(x0, y0, x1, y0 + 1, col);
        g.fill(x0, y1 - 1, x1, y1, col);
        g.fill(x0, y0, x0 + 1, y1, col);
        g.fill(x1 - 1, y0, x1, y1, col);
    }

    private static void drawSmall(GuiGraphicsExtractor g, Font font, String text, int x, int y, int rgb, float alpha, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        HoloUi.text(g, font, text, 0, 0, rgb, alpha);
        g.pose().popMatrix();
    }

    private static void playClick(float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.35F, pitch);
        }
    }
}
