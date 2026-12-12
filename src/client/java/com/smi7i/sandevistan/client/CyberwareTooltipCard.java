package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CyberdeckTier;
import com.smi7i.sandevistan.CyberwareAttunement;
import com.smi7i.sandevistan.CyberwareCapacity;
import com.smi7i.sandevistan.CyberwareTier;
import com.smi7i.sandevistan.CyberwareUpgradeData;
import com.smi7i.sandevistan.CyberwareUpgradeHelper;
import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.ImplantSlot;
import com.smi7i.sandevistan.KiroshiType;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.MonowireVariant;
import com.smi7i.sandevistan.PerkBranch;
import com.smi7i.sandevistan.PlsVariant;
import com.smi7i.sandevistan.SkeletonImplantType;
import com.smi7i.sandevistan.SkinImplantType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Кастомный рендер карточки тултипа киберимплантов в точном визуальном стиле Cyberpunk 2077 2.0:
 * - Верхняя плашка «ИСПОЛЬЗУЕТСЯ» (если имплант надет в слот);
 * - Тёмный полупрозрачный обсидиановый корпус со скошенным нижним правым углом, яркой неоново-голубой рамкой
 *   и утолщённым диагональным бирюзовым акцентом на скосе;
 * - Крупный бирюзовый заголовок, оранжево-золотой ранг («УРОВЕНЬ 5++ / КУЛЬТОВОЕ») и красная категория слота;
 * - Крупная цифра нагрузки киберпсихоза с жёлтой шестиугольной иконкой кибервместимости;
 * - Описание с подсветкой цифр (оранжевым) и клавиш (бирюзовым);
 * - Блок «Ориентация на характеристику» с шестиугольной иконкой ветки и текущим бонусом;
 * - Бирюзовый список бонусных характеристик;
 * - Красная рамка «Посетите рипера, чтобы улучшить импланты.» (только для улучшаемых некультовых имплантов);
 * - Декоративный футер с золотыми дорожками микросхемы и угловым свечением + авто-позиционирование в границах экрана.
 */
public final class CyberwareTooltipCard {
    private static final int CARD_W = 198;
    private static final int PAD_X = 9;
    private static final int INNER_W = CARD_W - PAD_X * 2;
    private static final int CUT = 10;
    private static final int EQUIPPED_BAR_H = 13;
    private static final int FOOTER_PCB_H = 15;

    // Палитра карточки из референса Cyberpunk 2077
    private static final int CYAN_BORDER = 0x2CE8F5;
    private static final int CYAN_TITLE = 0x4CEBFF;
    private static final int CYAN_STAT = 0x45E6F5;
    private static final int CYAN_KEY = 0x38ECFF;
    private static final int AMBER_TIER = 0xED8E24;
    private static final int AMBER_CAP = 0xF5B428;
    private static final int AMBER_NUM = 0xF2992E;
    private static final int RED_CATEGORY = 0xF04848;
    private static final int RED_RIPPER_BORDER = 0xDF4838;
    private static final int ORANGE_RIPPER_TEXT = 0xF26644;
    private static final int WHITE_BODY = 0xECF2F6;
    private static final int RED_WARNING = 0xFF5E66;
    private static final int DIVIDER_ARGB = 0x344E6A7A;

    // Регулярное выражение для подсветки [клавиш] бирюзовым и чисел/процентов/секунд оранжевым
    private static final Pattern TOKEN_PATTERN = Pattern.compile(
            "(\\[[^\\]]+\\])|([+\\-×<≤≥]?\\d+(?:[.,–\\-/]\\d+)*(?:%|с|s|м|m|x|f|\\s*HP|\\s*RAM|\\s*ед\\.)?)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
    );

    private CyberwareTooltipCard() {}

    public static void schedule(GuiGraphicsExtractor g, ItemStack stack, boolean equipped, int mouseX, int mouseY) {
        if (g instanceof CyberwareDeferredTooltip holder) {
            holder.sandevistan$setCyberwareTooltip(stack, equipped, mouseX, mouseY);
        } else {
            render(g, Minecraft.getInstance().font, stack, equipped, mouseX, mouseY);
        }
    }

    public static void render(GuiGraphicsExtractor g, Font font, ItemStack stack,
                              boolean equipped, int mouseX, int mouseY) {
        if (stack == null || stack.isEmpty() || !ImplantSlot.isAnyImplant(stack)) return;

        Player player = Minecraft.getInstance().player;
        boolean capri = CyberwareUpgradeHelper.isCapri(stack);
        boolean iconic = CyberwareUpgradeHelper.isIconic(stack);
        CyberwareTier tier = CyberwareUpgradeHelper.getTier(stack);
        CyberwareUpgradeData upgradeData = CyberwareUpgradeHelper.getData(stack);
        CyberwareAttunement attunement = CyberwareAttunement.of(stack);
        boolean showRipperNotice = CyberwareUpgradeHelper.canUpgrade(stack);

        // ===== 1. Подготовка текстовых секций и точный расчёт высоты карточки =====
        float titleScale = 0.82F;
        String rawTitle = stack.getHoverName().getString().toUpperCase(Locale.ROOT);
        List<FormattedCharSequence> titleLines = font.split(
                Component.literal(rawTitle).setStyle(Style.EMPTY.withColor(CYAN_TITLE)),
                Math.round(INNER_W / titleScale)
        );

        String tierLine = capri
                ? Component.translatable("tooltip.sandevistan.tier_iconic", CyberwareTier.TIER_5_PLUS_PLUS.displayName()).getString()
                : (iconic ? Component.translatable("tooltip.sandevistan.tier_iconic", tier.displayName()).getString() : tier.localizedLabel());
        String categoryLine = slotCategoryLabel(stack);

        int rawCap = CyberwareCapacity.weightOf(stack);
        int effCap = player != null ? CyberwareCapacity.weightOf(player, stack) : rawCap;
        String capStr = String.valueOf(effCap);

        // Основные строки описания с цветовой подсветкой цифр и клавиш
        float descScale = 0.66F;
        int descWrapW = Math.round(INNER_W / descScale);
        List<FormattedCharSequence> descWrapped = new ArrayList<>();
        for (DescParagraph p : collectDescriptionParagraphs(stack)) {
            MutableComponent highlighted = highlightCyberText(p.text(), p.warning() ? RED_WARNING : WHITE_BODY);
            descWrapped.addAll(font.split(highlighted, descWrapW));
        }

        // Блок «Ориентация на характеристику»
        float attDescScale = 0.64F;
        List<FormattedCharSequence> attDescLines = attunement != null
                ? font.split(highlightCyberText(attunement.localizedDesc(), WHITE_BODY), Math.round(INNER_W / attDescScale))
                : List.of();

        // Блок бонусных характеристик (бирюзовый список)
        float statScale = 0.68F;
        int statWrapW = Math.round((INNER_W - 8) / statScale);
        List<StatBlock> bonusStats = collectBonusStats(font, upgradeData, statWrapW);

        // Считаем высоту тела карточки (без верхней плашки «ИСПОЛЬЗУЕТСЯ»)
        int bodyH = 8; // верхний отступ
        bodyH += titleLines.size() * 9 + 3; // заголовок
        bodyH += 8; // строка УРОВЕНЬ ...
        bodyH += 9; // строка Киберимпланты — ...
        bodyH += 5; // разделитель

        bodyH += 19; // блок нагрузки (крупная цифра + жёлтый шестиугольник)
        bodyH += 5;  // разделитель

        if (!descWrapped.isEmpty()) {
            bodyH += descWrapped.size() * 8 + 2;
            if (attunement != null || !bonusStats.isEmpty() || showRipperNotice) {
                bodyH += 5; // разделитель
            }
        }

        if (attunement != null) {
            bodyH += 13; // иконка + заголовок «Ориентация на ...»
            bodyH += attDescLines.size() * 8 + 1;
            bodyH += 9;  // «Текущий показатель: +...»
            if (!bonusStats.isEmpty() || showRipperNotice) {
                bodyH += 5; // разделитель
            }
        }

        if (!bonusStats.isEmpty()) {
            for (StatBlock sb : bonusStats) {
                bodyH += sb.lines().size() * 8 + 2;
            }
            bodyH += 2;
        }

        if (showRipperNotice) {
            bodyH += 3 + 25; // красная рамка рипердока
        }

        bodyH += FOOTER_PCB_H; // декоративный футер с дорожками микросхемы

        int topBarH = equipped ? EQUIPPED_BAR_H : 0;
        int totalH = topBarH + bodyH;

        // ===== 2. Умное позиционирование на экране (без вылезания за правый/левый/верхний/нижний край) =====
        int guiW = g.guiWidth();
        int guiH = g.guiHeight();
        float fitScale = totalH > (guiH - 8) ? Math.max(0.62F, (guiH - 8) / (float) totalH) : 1.0F;
        int scaledW = Math.round(CARD_W * fitScale);
        int scaledH = Math.round(totalH * fitScale);

        int drawX = mouseX + 12;
        if (drawX + scaledW > guiW - 4) {
            drawX = mouseX - scaledW - 12;
        }
        drawX = Mth.clamp(drawX, 4, Math.max(4, guiW - scaledW - 4));

        int drawY = mouseY - 10;
        drawY = Mth.clamp(drawY, 4, Math.max(4, guiH - scaledH - 4));

        g.pose().pushMatrix();
        g.pose().translate(drawX, drawY);
        if (fitScale < 0.999F) {
            g.pose().scale(fitScale, fitScale);
        }

        int x0 = 0;
        int y0 = 0;
        int x1 = CARD_W;
        int bodyY0 = y0 + topBarH;
        int bodyY1 = y0 + totalH;

        // ===== 3. Верхняя плашка «ИСПОЛЬЗУЕТСЯ» (только если имплант экипирован) =====
        if (equipped) {
            drawEquippedHeader(g, font, x0, y0, x1, bodyY0);
        }

        // ===== 4. Корпус карточки со скошенным правым нижним углом, PCB-дорожками и неоново-голубой рамкой =====
        drawCardFrameAndPcbFooter(g, x0, bodyY0, x1, bodyY1);

        // ===== 5. Контент карточки сверху вниз =====
        int cy = bodyY0 + 8;
        int lx = x0 + PAD_X;

        // 5.1 Название импланта крупным/жирным бирюзовым шрифтом
        for (FormattedCharSequence line : titleLines) {
            drawScaledSeqBold(g, font, line, lx, cy, titleScale);
            cy += 9;
        }
        cy += 3;

        // 5.2 Подзаголовок тира (оранжево-золотой) и категория слота (красный)
        drawScaledText(g, font, tierLine, lx, cy, AMBER_TIER, 0.70F, true);
        cy += 8;
        drawScaledText(g, font, categoryLine, lx, cy, RED_CATEGORY, 0.70F, false);
        cy += 9;

        drawDivider(g, lx, x1 - PAD_X, cy + 2);
        cy += 5;

        // 5.3 Крупный показатель нагрузки киберпсихоза + жёлтая шестиугольная иконка кибервместимости
        float capScale = 1.44F;
        drawScaledText(g, font, capStr, lx, cy + 2, AMBER_CAP, capScale, true);
        int capTextW = Math.round(font.width(capStr) * capScale);
        drawHexBodyIcon(g, lx + capTextW + 5, cy + 1, 0xFFFFB828, 0x26FFB828);

        // Справа от иконки — компактная метка эффективности хрома / скидки перка
        if (!capri) {
            int powerPct = Math.round(CyberwareUpgradeHelper.statMultiplier(stack) * 100.0F);
            String meta = effCap != rawCap
                    ? Component.translatable("tooltip.sandevistan.card.chrome_base", powerPct, rawCap).getString()
                    : Component.translatable("tooltip.sandevistan.card.efficiency", powerPct).getString();
            int mw = Math.round(font.width(meta) * 0.56F);
            drawScaledText(g, font, meta, x1 - PAD_X - mw, cy + 6, 0x8CAAB8, 0.56F, false);
        }

        cy += 19;
        drawDivider(g, lx, x1 - PAD_X, cy + 2);
        cy += 5;

        // 5.4 Основное описание с выделением цифр и клавиш
        if (!descWrapped.isEmpty()) {
            for (FormattedCharSequence line : descWrapped) {
                drawScaledSeq(g, font, line, lx, cy, descScale);
                cy += 8;
            }
            cy += 2;
            if (attunement != null || !bonusStats.isEmpty() || showRipperNotice) {
                drawDivider(g, lx, x1 - PAD_X, cy + 2);
                cy += 5;
            }
        }

        // 5.5 Блок «Ориентация на характеристику» (иконка ветки + бирюзовый заголовок + бонус)
        if (attunement != null) {
            drawAttributeHexIcon(g, lx, cy, attunement.branch, CYAN_TITLE);
            drawScaledText(g, font, attunement.localizedTitle(), lx + 15, cy + 2, CYAN_TITLE, 0.72F, false);
            cy += 13;

            for (FormattedCharSequence line : attDescLines) {
                drawScaledSeq(g, font, line, lx, cy, attDescScale);
                cy += 8;
            }
            cy += 1;

            String curPrefix = Component.translatable("tooltip.sandevistan.card.current_bonus").getString();
            drawScaledText(g, font, curPrefix, lx, cy, WHITE_BODY, 0.66F, false);
            int prefW = Math.round(font.width(curPrefix) * 0.66F);
            drawScaledText(g, font, attunement.formattedCurrentBonus(player), lx + prefW, cy, AMBER_NUM, 0.66F, true);
            cy += 9;

            if (!bonusStats.isEmpty() || showRipperNotice) {
                drawDivider(g, lx, x1 - PAD_X, cy + 2);
                cy += 5;
            }
        }

        // 5.6 Блок бонусных характеристик (бирюзовый список)
        if (!bonusStats.isEmpty()) {
            for (StatBlock sb : bonusStats) {
                List<FormattedCharSequence> lines = sb.lines();
                for (int i = 0; i < lines.size(); i++) {
                    int indent = i == 0 ? 0 : 12;
                    drawScaledSeq(g, font, lines.get(i), lx + indent, cy, statScale);
                    cy += 8;
                }
                cy += 2;
            }
            cy += 2;
        }

        // 5.7 Плашка рипердока внизу (ТОЛЬКО для улучшаемых некультовых имплантов)
        if (showRipperNotice) {
            cy += 3;
            drawRipperdocNoticeBox(g, font, lx, cy, INNER_W, 24);
        }

        g.pose().popMatrix();
    }

    private static void drawEquippedHeader(GuiGraphicsExtractor g, Font font, int x0, int y0, int x1, int y1) {
        g.fillGradient(x0, y0, x1, y1, 0xF018505A, 0xEC113A42);
        // Неоново-голубая рамка плашки «ИСПОЛЬЗУЕТСЯ»
        int border = 0xFF2CE8F5;
        g.fill(x0, y0, x1, y0 + 1, border);
        g.fill(x0, y0, x0 + 1, y1, border);
        g.fill(x1 - 1, y0, x1, y1, border);
        g.fill(x0, y1 - 1, x1, y1, border);

        String label = Component.translatable("tooltip.sandevistan.card.equipped").getString();
        float sc = 0.68F;
        int tw = Math.round(font.width(label) * sc);
        drawScaledText(g, font, label, x0 + (x1 - x0 - tw) / 2, y0 + 3, 0x8CF6FF, sc, false);
    }

    private static void drawCardFrameAndPcbFooter(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
        // Лёгкое внешнее бирюзовое свечение вокруг верхней части карточки
        HoloUi.glow(g, x0, y0, x1, y1 - CUT, CYAN_BORDER, 0.14F, 3);

        // Тёмный полупрозрачный обсидиановый фон со скошенным нижним правым углом (CUT = 10px)
        g.fillGradient(x0, y0, x1, y1 - CUT, 0xF5070B12, 0xF6090F17);
        for (int i = 0; i < CUT; i++) {
            int ry = y1 - CUT + i;
            int rx1 = x1 - i;
            g.fill(x0, ry, rx1, ry + 1, 0xF70A1019);
        }

        // Декоративный футер внизу карточки: золотистые дорожки микросхемы + лаймово-золотое угловое свечение
        drawPcbFooter(g, x0 + 1, y1 - FOOTER_PCB_H - 2, x1 - 1, y1 - 1);

        // Тонкие горизонтальные голографические сканлайны
        for (int sy = y0 + 6; sy < y1 - CUT; sy += 6) {
            g.fill(x0 + 2, sy, x1 - 2, sy + 1, 0x062CE8F5);
        }

        // Яркая неоново-голубая внешняя рамка (1px) со скошенным правым нижним углом
        int border = 0xFF2CE8F5;
        g.fill(x0, y0, x1, y0 + 1, border);                 // верх
        g.fill(x0, y0, x0 + 1, y1, border);                 // лево
        g.fill(x1 - 1, y0, x1, y1 - CUT, border);           // право до скоса
        g.fill(x0, y1 - 1, x1 - CUT, y1, border);           // низ до скоса

        // Диагональная линия скоса + фирменная утолщённая бирюзовая плашка на самом скосе (как на референсе!)
        int tabCyan = 0xFF3BF0FF;
        for (int i = 0; i < CUT; i++) {
            int px = x1 - 1 - i;
            int py = y1 - CUT + i;
            g.fill(px - 2, py, px + 1, py + 1, tabCyan);
        }
    }

    /** Золотистые дорожки печатной платы (PCB) и угловое жёлто-зелёное свечение в нижней части карточки. */
    private static void drawPcbFooter(GuiGraphicsExtractor g, int x0, int fy0, int x1, int y1) {
        // Мягкое жёлто-зелёное угловое свечение справа внизу (обрезанное по диагонали скоса)
        for (int dy = 0; dy < (y1 - fy0); dy++) {
            int py = fy0 + dy;
            int maxRx = py >= (y1 - CUT + 1) ? (x1 - (py - (y1 - CUT + 1))) : x1;
            int glowStart = Math.max(x0, x1 - 54 + (y1 - py) * 2);
            if (glowStart < maxRx) {
                float t = (dy + 1) / (float) (y1 - fy0);
                int alpha = Math.round(42 * t);
                g.fill(glowStart, py, maxRx, py + 1, (alpha << 24) | 0xB8EA24);
            }
        }

        int traceDim = 0x44C89A1E;
        int traceBright = 0x76E4B82A;
        int padGold = 0x9AF5CF42;

        // Вертикальные и ступенчатые дорожки микросхемы по всей ширине футера
        int[] xs = {10, 16, 24, 30, 42, 50, 58, 70, 78, 88, 96, 108, 116, 126, 134, 146, 154, 162, 170, 178, 184};
        for (int idx = 0; idx < xs.length; idx++) {
            int tx = x0 + xs[idx];
            int maxY = tx >= (x1 - CUT) ? (y1 - 1 - (tx - (x1 - CUT))) : y1;
            if (maxY <= fy0 + 3) continue;

            int topY = fy0 + 2 + ((idx * 5) % 8);
            if (topY >= maxY) continue;
            int col = (idx % 3 == 0) ? traceBright : traceDim;
            g.fill(tx, topY, tx + 1, maxY, col);

            // Горизонтальный излом и контактная площадка (via pad) на вершине дорожки
            int jog = (idx % 2 == 0) ? 4 : -4;
            int jx0 = Math.max(x0 + 2, Math.min(tx, tx + jog));
            int jx1 = Math.min(x1 - CUT - 2, Math.max(tx + 1, tx + jog + 1));
            if (jx1 > jx0 && topY < y1 - 3) {
                g.fill(jx0, topY, jx1, topY + 1, col);
                int padX = jog > 0 ? jx1 - 1 : jx0;
                g.fill(padX, topY - 1, padX + 2, topY + 1, padGold);
            }
        }

        // Маленький контур чипа слева внизу
        int chipX = x0 + 6;
        int chipY = y1 - 9;
        g.fill(chipX, chipY, chipX + 12, chipY + 1, traceBright);
        g.fill(chipX, chipY + 6, chipX + 12, chipY + 7, traceBright);
        g.fill(chipX, chipY, chipX + 1, chipY + 7, traceBright);
        g.fill(chipX + 11, chipY, chipX + 12, chipY + 7, traceBright);
        g.fill(chipX + 3, chipY + 2, chipX + 9, chipY + 5, traceDim);
    }

    /** Красная полупрозрачная плашка «Посетите рипера, чтобы улучшить импланты.» со скошенным углом и гекс-иконкой. */
    private static void drawRipperdocNoticeBox(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h) {
        int cut = 4;
        int x1 = x + w;
        int y1 = y + h;

        // Тёмно-красный полупрозрачный фон со скошенным нижним правым углом
        g.fill(x, y, x1, y1 - cut, 0xBA280A0D);
        for (int i = 0; i < cut; i++) {
            g.fill(x, y1 - cut + i, x1 - i, y1 - cut + i + 1, 0xBA280A0D);
        }

        // Тонкая диагональная тех-штриховка внутри рамки
        for (int sx = x + 4; sx < x1 - 6; sx += 8) {
            g.fill(sx, y + h - 3, sx + 3, y + h - 2, 0x1EFF5038);
        }

        int border = 0xE6000000 | RED_RIPPER_BORDER;
        g.fill(x, y, x1, y + 1, border);
        g.fill(x, y, x + 1, y1, border);
        g.fill(x1 - 1, y, x1, y1 - cut, border);
        g.fill(x, y1 - 1, x1 - cut, y1, border);
        for (int i = 0; i < cut; i++) {
            g.fill(x1 - 1 - i, y1 - cut + i, x1 - i, y1 - cut + i + 1, border);
        }

        // Шестиугольная иконка импланта слева + 2 строки оранжевого текста (адаптивный перенос под любой язык)
        drawHexBodyIcon(g, x + 6, y + 5, 0xFFF25442, 0x24F25442);
        float nScale = 0.64F;
        List<FormattedCharSequence> noticeLines = font.split(
                Component.translatable("tooltip.sandevistan.visit_ripper").setStyle(Style.EMPTY.withColor(ORANGE_RIPPER_TEXT)),
                Math.round((w - 28) / nScale)
        );
        int ny = noticeLines.size() <= 1 ? (y + 9) : (y + 4);
        for (int i = 0; i < Math.min(2, noticeLines.size()); i++) {
            drawScaledSeqBold(g, font, noticeLines.get(i), x + 24, ny + i * 9, nScale);
        }
    }

    /**
     * Шестиугольная иконка кибервместимости (13×14) с силуэтом человека внутри —
     * точная пиксельная реплика иконки рядом с цифрой нагрузки из Cyberpunk 2077.
     */
    private static void drawHexBodyIcon(GuiGraphicsExtractor g, int x, int y, int strokeArgb, int fillArgb) {
        // Внутренняя заливка шестиугольника (13x14)
        g.fill(x + 5, y + 1, x + 8, y + 2, fillArgb);
        g.fill(x + 3, y + 2, x + 10, y + 3, fillArgb);
        g.fill(x + 1, y + 3, x + 12, y + 11, fillArgb);
        g.fill(x + 3, y + 11, x + 10, y + 12, fillArgb);
        g.fill(x + 5, y + 12, x + 8, y + 13, fillArgb);

        // Контур шестиугольника с верхней и нижней вершинами
        g.fill(x + 5, y, x + 8, y + 1, strokeArgb);
        g.fill(x + 3, y + 1, x + 5, y + 2, strokeArgb);
        g.fill(x + 8, y + 1, x + 10, y + 2, strokeArgb);
        g.fill(x + 1, y + 2, x + 3, y + 3, strokeArgb);
        g.fill(x + 10, y + 2, x + 12, y + 3, strokeArgb);

        g.fill(x, y + 3, x + 1, y + 11, strokeArgb);
        g.fill(x + 12, y + 3, x + 13, y + 11, strokeArgb);

        g.fill(x + 1, y + 11, x + 3, y + 12, strokeArgb);
        g.fill(x + 10, y + 11, x + 12, y + 12, strokeArgb);
        g.fill(x + 3, y + 12, x + 5, y + 13, strokeArgb);
        g.fill(x + 8, y + 12, x + 10, y + 13, strokeArgb);
        g.fill(x + 5, y + 13, x + 8, y + 14, strokeArgb);

        // Силуэт тела человека внутри шестиугольника
        g.fill(x + 6, y + 2, x + 7, y + 4, strokeArgb);   // голова
        g.fill(x + 4, y + 5, x + 9, y + 6, strokeArgb);   // плечи
        g.fill(x + 3, y + 6, x + 4, y + 9, strokeArgb);   // левая рука
        g.fill(x + 9, y + 6, x + 10, y + 9, strokeArgb);  // правая рука
        g.fill(x + 5, y + 6, x + 8, y + 9, strokeArgb);   // торс
        g.fill(x + 5, y + 9, x + 6, y + 12, strokeArgb);  // левая нога
        g.fill(x + 7, y + 9, x + 8, y + 12, strokeArgb);  // правая нога
    }

    /** Бирюзовая шестиугольная иконка характеристики (12×12) для блока «Ориентация на ...». */
    private static void drawAttributeHexIcon(GuiGraphicsExtractor g, int x, int y, PerkBranch branch, int rgb) {
        int col = 0xFF000000 | rgb;
        int dim = 0x30000000 | rgb;
        g.fill(x + 2, y + 2, x + 9, y + 10, dim);

        // Скоба-шестиугольник в стиле референса (цельная левая скоба + пунктирные правые грани)
        g.fill(x + 4, y, x + 7, y + 1, col);
        g.fill(x + 2, y + 1, x + 4, y + 2, col);
        g.fill(x, y + 3, x + 1, y + 9, col);
        g.fill(x + 2, y + 10, x + 4, y + 11, col);
        g.fill(x + 4, y + 11, x + 7, y + 12, col);
        // Правые пунктирные сегменты
        g.fill(x + 8, y + 1, x + 10, y + 3, col);
        g.fill(x + 10, y + 5, x + 11, y + 7, col);
        g.fill(x + 8, y + 9, x + 10, y + 11, col);

        // Внутренняя пиктограмма ветки
        switch (branch) {
            case BODY -> { // кулак
                g.fill(x + 3, y + 4, x + 8, y + 7, col);
                g.fill(x + 4, y + 7, x + 7, y + 9, col);
            }
            case REFLEX -> { // молния
                g.fill(x + 6, y + 2, x + 8, y + 4, col);
                g.fill(x + 4, y + 4, x + 8, y + 6, col);
                g.fill(x + 5, y + 6, x + 7, y + 8, col);
                g.fill(x + 4, y + 8, x + 6, y + 10, col);
            }
            case TECH -> { // шестерня / чип
                g.fill(x + 4, y + 4, x + 7, y + 8, col);
                g.fill(x + 5, y + 2, x + 6, y + 10, col);
                g.fill(x + 2, y + 5, x + 9, y + 7, col);
            }
            case INTELLIGENCE -> { // сетевой узел
                g.fill(x + 5, y + 3, x + 7, y + 5, col);
                g.fill(x + 3, y + 7, x + 5, y + 9, col);
                g.fill(x + 7, y + 7, x + 9, y + 9, col);
                g.fill(x + 5, y + 5, x + 6, y + 8, col);
            }
            case COOL -> { // прицел
                g.fill(x + 5, y + 2, x + 6, y + 10, col);
                g.fill(x + 2, y + 5, x + 9, y + 6, col);
                g.fill(x + 4, y + 4, x + 7, y + 7, col);
            }
        }
    }

    private static void drawDivider(GuiGraphicsExtractor g, int x0, int x1, int y) {
        g.fill(x0, y, x1, y + 1, DIVIDER_ARGB);
    }

    private record DescParagraph(String text, boolean warning) {}

    private record StatBlock(List<FormattedCharSequence> lines) {}

    private static String slotCategoryLabel(ItemStack stack) {
        if (stack.is(ImplantSlot.IMPLANTS)) return Component.translatable("tooltip.sandevistan.slot.os").getString();
        if (stack.is(ImplantSlot.HEAD_IMPLANTS)) return Component.translatable("tooltip.sandevistan.slot.optics").getString();
        if (stack.is(ImplantSlot.ARMS_IMPLANTS)) return Component.translatable("tooltip.sandevistan.slot.arms").getString();
        if (stack.is(ImplantSlot.SKIN_IMPLANTS)) return Component.translatable("tooltip.sandevistan.slot.skin").getString();
        if (stack.is(ImplantSlot.SKELETON_IMPLANTS)) return Component.translatable("tooltip.sandevistan.slot.skeleton").getString();
        if (stack.is(ImplantSlot.LEGS_IMPLANTS)) return Component.translatable("tooltip.sandevistan.slot.legs").getString();
        return Component.translatable("tooltip.sandevistan.category").getString();
    }

    private static List<DescParagraph> collectDescriptionParagraphs(ItemStack stack) {
        List<DescParagraph> out = new ArrayList<>();
        float mult = CyberwareUpgradeHelper.statMultiplier(stack);

        if (stack.is(ModItems.SANDEVISTAN_DAVID)) {
            out.add(new DescParagraph(Component.translatable("item.sandevistan.sandevistan_david.desc").getString(), false));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.sandevistan_david.stats").getString(), false));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.sandevistan_david.warning").getString(), true));
            return out;
        }
        if (stack.is(ModItems.SANDEVISTAN)) {
            int durSec = Math.max(4, Math.round(10.0F * mult));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.sandevistan.desc").getString(), false));
            out.add(new DescParagraph(Component.translatable("tooltip.sandevistan.sandevistan.dynamic_stats", durSec).getString(), false));
            return out;
        }

        CyberdeckTier deck = CyberdeckTier.fromStack(stack);
        if (deck != null) {
            String prefix = "item.sandevistan." + deck.itemId;
            out.add(new DescParagraph(Component.translatable(prefix + ".desc").getString(), false));
            out.add(new DescParagraph(Component.translatable(prefix + ".stats").getString(), false));
            if (deck == CyberdeckTier.CAPRI) {
                out.add(new DescParagraph(Component.translatable("item.sandevistan.cyberdeck_capri.passive").getString(), false));
            }
            out.add(new DescParagraph(Component.translatable("item.sandevistan.cyberdeck.controls").getString(), false));
            return out;
        }

        KiroshiType kiroshi = KiroshiType.fromStack(stack);
        if (kiroshi != null) {
            String prefix = "item.sandevistan." + kiroshi.itemId;
            out.add(new DescParagraph(Component.translatable(prefix + ".desc").getString(), false));
            out.add(new DescParagraph(Component.translatable(prefix + ".stats").getString(), false));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.kiroshi.controls").getString(), false));
            return out;
        }

        MantisVariant mantis = MantisVariant.fromStack(stack);
        if (mantis != null) {
            String prefix = "item.sandevistan." + mantis.itemId;
            out.add(new DescParagraph(Component.translatable(prefix + ".desc").getString(), false));
            out.add(new DescParagraph(Component.translatable(prefix + ".stats").getString(), false));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.mantis_blades.controls").getString(), false));
            return out;
        }

        GorillaVariant gorilla = GorillaVariant.fromStack(stack);
        if (gorilla != null) {
            String prefix = "item.sandevistan." + gorilla.itemId;
            out.add(new DescParagraph(Component.translatable(prefix + ".desc").getString(), false));
            out.add(new DescParagraph(Component.translatable(prefix + ".stats").getString(), false));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.gorilla_arms.controls").getString(), false));
            return out;
        }

        MonowireVariant wire = MonowireVariant.fromStack(stack);
        if (wire != null) {
            String prefix = "item.sandevistan." + wire.itemId;
            out.add(new DescParagraph(Component.translatable(prefix + ".desc").getString(), false));
            out.add(new DescParagraph(Component.translatable(prefix + ".stats").getString(), false));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.monowire.controls").getString(), false));
            return out;
        }

        PlsVariant pls = PlsVariant.fromStack(stack);
        if (pls != null) {
            out.add(new DescParagraph(Component.translatable("tooltip.sandevistan.pls.power_line",
                    String.format(Locale.ROOT, "%.1f", pls.baseExplosionPower * mult),
                    String.format(Locale.ROOT, "%.1f", pls.chargedExplosionPower * mult),
                    String.format(Locale.ROOT, "%.1f", pls.baseCooldownTicks / 20.0F)).getString(), false));
            String effectKey = switch (pls) {
                case PHYSICAL -> "item.sandevistan.pls_physical.desc";
                case THERMAL -> "item.sandevistan.pls_thermal.desc";
                case ELECTRIC -> "item.sandevistan.pls_electric.desc";
                case MAINE -> "item.sandevistan.pls_maine.desc";
            };
            out.add(new DescParagraph(Component.translatable(effectKey).getString(), pls == PlsVariant.MAINE));
            out.add(new DescParagraph(Component.translatable("tooltip.sandevistan.pls.card_controls").getString(), false));
            return out;
        }

        SkinImplantType skin = SkinImplantType.fromStack(stack);
        if (skin != null) {
            String prefix = "item.sandevistan." + skin.itemId;
            out.add(new DescParagraph(Component.translatable(prefix + ".desc").getString(), false));
            out.add(new DescParagraph(Component.translatable(prefix + ".stats").getString(), false));
            return out;
        }

        SkeletonImplantType skel = SkeletonImplantType.fromStack(stack);
        if (skel != null) {
            CyberwareTier tier = CyberwareUpgradeHelper.getTier(stack);
            String prefix = "item.sandevistan." + skel.itemId;
            out.add(new DescParagraph(Component.translatable(prefix + ".desc").getString(), false));
            switch (skel) {
                case RAM_RECOUP -> out.add(new DescParagraph(Component.translatable(
                        "tooltip.sandevistan.ram_recoup.dynamic",
                        Math.round(SkeletonImplantType.ramRecoupCooldownTrim(tier) * 100.0F),
                        Math.round(SkeletonImplantType.ramRecoupElectricRes(tier) * 100.0F)).getString(), false));
                case DENSE_MARROW -> {
                    out.add(new DescParagraph(Component.translatable(
                            "tooltip.sandevistan.dense_marrow.dynamic",
                            Math.round(SkeletonImplantType.denseMarrowMeleeDamageBonus(tier) * 100.0F),
                            Math.round((float) (SkeletonImplantType.denseMarrowAttackSpeedBonus(tier) * 100.0))).getString(), false));
                    out.add(new DescParagraph(Component.translatable("tooltip.sandevistan.dense_marrow.drawback").getString(), true));
                }
                case EPIMORPHIC_SKELETON -> out.add(new DescParagraph(Component.translatable(
                        "tooltip.sandevistan.epimorphic_skeleton.dynamic",
                        String.format(Locale.ROOT, "%.1f", SkeletonImplantType.epimorphicHealthBonus(tier)),
                        String.format(Locale.ROOT, "%.1f", SkeletonImplantType.epimorphicArmorBonus(tier)),
                        Math.round((float) (SkeletonImplantType.epimorphicKnockbackRes(tier) * 100.0))).getString(), false));
            }
            return out;
        }

        if (stack.is(ModItems.FORTIFIED_ANKLES)) {
            int armor = Math.max(1, Math.round(3.0F * mult));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.fortified_ankles.desc").getString(), false));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.fortified_ankles.stats", armor).getString(), false));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.fortified_ankles.controls").getString(), false));
            return out;
        }

        if (stack.is(ModItems.LEEROY_LIGAMENT_SYSTEM)) {
            int spdPct = Math.max(10, Math.round(25.0F * mult));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.leeroy_ligament_system.desc").getString(), false));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.leeroy_ligament_system.stats", spdPct).getString(), false));
            out.add(new DescParagraph(Component.translatable("item.sandevistan.leeroy_ligament_system.controls").getString(), false));
            return out;
        }

        return out;
    }

    private static List<StatBlock> collectBonusStats(Font font, CyberwareUpgradeData data, int wrapW) {
        List<StatBlock> out = new ArrayList<>();
        if (data == null) return out;

        if (data.bonusHealth() > 0.05F) {
            out.add(makeStatBlock(font, Component.translatable("tooltip.sandevistan.bonus.health", String.format(Locale.ROOT, "%.1f", data.bonusHealth())).getString(), wrapW));
        }
        if (data.bonusBlastRes() > 0.05F) {
            out.add(makeStatBlock(font, Component.translatable("tooltip.sandevistan.bonus.blast_res", String.format(Locale.ROOT, "%.1f", data.bonusBlastRes())).getString(), wrapW));
        }
        if (data.bonusMeleeDmg() > 0.05F) {
            out.add(makeStatBlock(font, Component.translatable("tooltip.sandevistan.bonus.melee_dmg", String.format(Locale.ROOT, "%.1f", data.bonusMeleeDmg())).getString(), wrapW));
        }
        if (data.bonusMeleeRes() > 0.05F) {
            out.add(makeStatBlock(font, Component.translatable("tooltip.sandevistan.bonus.melee_res", String.format(Locale.ROOT, "%.1f", data.bonusMeleeRes())).getString(), wrapW));
        }
        return out;
    }

    private static StatBlock makeStatBlock(Font font, String text, int wrapW) {
        Component comp = Component.literal(text).setStyle(Style.EMPTY.withColor(CYAN_STAT));
        return new StatBlock(font.split(comp, wrapW));
    }

    /** Раскрашивает [клавиши] бирюзовым, а числа/проценты/секунды — оранжево-золотым (как в Cyberpunk 2077). */
    private static MutableComponent highlightCyberText(String raw, int baseRgb) {
        MutableComponent root = Component.empty();
        Style baseStyle = Style.EMPTY.withColor(baseRgb);
        Style keyStyle = Style.EMPTY.withColor(CYAN_KEY);
        Style numStyle = Style.EMPTY.withColor(AMBER_NUM);

        Matcher m = TOKEN_PATTERN.matcher(raw);
        int last = 0;
        while (m.find()) {
            if (m.start() > last) {
                root.append(Component.literal(raw.substring(last, m.start())).setStyle(baseStyle));
            }
            if (m.group(1) != null) {
                root.append(Component.literal(m.group(1)).setStyle(keyStyle));
            } else {
                root.append(Component.literal(m.group(2)).setStyle(numStyle));
            }
            last = m.end();
        }
        if (last < raw.length()) {
            root.append(Component.literal(raw.substring(last)).setStyle(baseStyle));
        }
        return root;
    }

    private static void drawScaledText(GuiGraphicsExtractor g, Font font, String text,
                                       int x, int y, int rgb, float scale, boolean fauxBold) {
        int argb = 0xFF000000 | rgb;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, argb, false);
        if (fauxBold) {
            g.pose().translate(0.42F, 0.0F);
            g.text(font, text, 0, 0, argb, false);
        }
        g.pose().popMatrix();
    }

    private static void drawScaledSeq(GuiGraphicsExtractor g, Font font, FormattedCharSequence seq,
                                      int x, int y, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, seq, 0, 0, 0xFFFFFFFF, false);
        g.pose().popMatrix();
    }

    private static void drawScaledSeqBold(GuiGraphicsExtractor g, Font font, FormattedCharSequence seq,
                                          int x, int y, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, seq, 0, 0, 0xFFFFFFFF, false);
        g.pose().translate(0.48F, 0.0F);
        g.text(font, seq, 0, 0, 0xFFFFFFFF, false);
        g.pose().popMatrix();
    }
}
