package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.smi7i.sandevistan.ModCreativeCategory;
import com.smi7i.sandevistan.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Оформление отдельной творческой вкладки мода в стиле Cyberpunk 2077 2.0 + боковая панель 3 подвкладок:
 * - Тёмно-обсидиановая голографическая панель (195x136) с неоновой сеткой, сканлайнами и угловыми скобками;
 * - Слева от окна — 3 переключаемые боковые кнопки-подвкладки («Киберимпланты», «Edgerunners», «Другое»);
 * - Фирменные утопленные слоты с бирюзовой/янтарной подсветкой при наведении и неоновый скроллбар.
 */
public final class CyberpunkCreativeUi {
    private static final int CYAN = 0x2CE8F5;
    private static final int CRIMSON = 0xD82B3E;
    private static final int AMBER = 0xF0B020;

    private static final int WIN_W = 195;
    private static final int WIN_H = 136;

    // Геометрия боковых кнопок-подвкладок слева от окна креатива
    public static final int SUBTAB_W = 26;
    public static final int SUBTAB_H = 24;
    public static final int SUBTAB_GAP = 4;
    public static final int SUBTAB_TOP_OFFSET = 18;

    private static ModCreativeCategory activeCategory = ModCreativeCategory.CYBERWARE;

    private CyberpunkCreativeUi() {}

    public static boolean isCyberwareTab(CreativeModeTab tab) {
        return tab == ModItems.CYBERWARE_TAB;
    }

    public static ModCreativeCategory getActiveCategory() {
        return activeCategory;
    }

    public static void setActiveCategory(ModCreativeCategory category) {
        if (category != null) {
            activeCategory = category;
        }
    }

    public static boolean matchesActiveCategory(ItemStack stack) {
        return ModCreativeCategory.categoryOf(stack) == activeCategory;
    }

    /** Проверяет попадание курсора в одну из 3 боковых кнопок-подвкладок слева от окна. */
    @Nullable
    public static ModCreativeCategory hitTestSubTab(int leftPos, int topPos, double mouseX, double mouseY) {
        ModCreativeCategory[] cats = ModCreativeCategory.values();
        int bx = leftPos - SUBTAB_W;
        for (int i = 0; i < cats.length; i++) {
            int by = topPos + SUBTAB_TOP_OFFSET + i * (SUBTAB_H + SUBTAB_GAP);
            if (mouseX >= bx && mouseX < bx + SUBTAB_W + 2 && mouseY >= by && mouseY < by + SUBTAB_H) {
                return cats[i];
            }
        }
        return null;
    }

    /** Отрисовка боковой панели 3 подвкладок («Киберимпланты», «Edgerunners», «Другое») с иконками и тултипами. */
    public static void drawSubTabButtons(GuiGraphicsExtractor g, int leftPos, int topPos, int mouseX, int mouseY) {
        ModCreativeCategory[] cats = ModCreativeCategory.values();
        int bx = leftPos - SUBTAB_W;
        ModCreativeCategory hoveredCat = null;

        for (int i = 0; i < cats.length; i++) {
            ModCreativeCategory cat = cats[i];
            int by = topPos + SUBTAB_TOP_OFFSET + i * (SUBTAB_H + SUBTAB_GAP);
            boolean selected = cat == activeCategory;
            boolean hovered = mouseX >= bx && mouseX < bx + SUBTAB_W + 2 && mouseY >= by && mouseY < by + SUBTAB_H;
            if (hovered) {
                hoveredCat = cat;
                if (!selected) {
                    g.requestCursor(CursorTypes.POINTING_HAND);
                }
            }

            int x0 = selected ? bx - 2 : bx;
            int x1 = selected ? leftPos + 1 : leftPos; // активная бесшовно врезается в левую грань окна
            int accent = selected ? cat.accentColor : (hovered ? AMBER : CRIMSON);

            if (selected || hovered) {
                HoloUi.glow(g, x0, by, x1, by + SUBTAB_H, accent, selected ? 0.28F : 0.16F, 2);
            }

            // Тёмно-обсидиановая подложка (у активной совпадает с фоном окна 0xF20A070F)
            int bg = selected ? 0xF20A070F : (hovered ? 0xE816111F : 0xDC0D0912);
            g.fill(x0, by, x1, by + SUBTAB_H, bg);

            // Неоновая рамка (верх, низ, лево + яркая акцентная полоска слева у активной)
            int border = HoloUi.argb(selected ? 0.96F : (hovered ? 0.88F : 0.65F), accent);
            g.fill(x0, by, x1, by + 1, border);
            g.fill(x0, by + SUBTAB_H - 1, x1, by + SUBTAB_H, border);
            g.fill(x0, by, x0 + (selected ? 2 : 1), by + SUBTAB_H, border);
            if (!selected) {
                g.fill(x1 - 1, by, x1, by + SUBTAB_H, HoloUi.argb(0.55F, CRIMSON));
            } else {
                // Перекрываем малиновую границу окна для бесшовного стыка
                g.fill(leftPos, by + 1, leftPos + 2, by + SUBTAB_H - 1, 0xF20A070F);
            }

            // 16x16 иконка категории
            int iconX = x0 + ((x1 - x0) - 16) / 2 + (selected ? 1 : 0);
            int iconY = by + (SUBTAB_H - 16) / 2;
            g.item(cat.icon(), iconX, iconY);
        }

        // Киберпанк-тултип при наведении на подвкладку
        if (hoveredCat != null) {
            Font font = Minecraft.getInstance().font;
            String title = hoveredCat.displayName().getString();
            int count = countItemsInCategory(hoveredCat);
            String label = title + " (" + count + ")";
            int tw = font.width(label) + 10;
            int tx = Math.max(4, mouseX - tw - 8);
            int ty = Math.max(4, mouseY - 10);

            g.nextStratum();
            HoloUi.glow(g, tx, ty, tx + tw, ty + 15, hoveredCat.accentColor, 0.22F, 2);
            g.fill(tx, ty, tx + tw, ty + 15, 0xF20A0810);
            int tb = HoloUi.argb(0.92F, hoveredCat.accentColor);
            g.fill(tx, ty, tx + tw, ty + 1, tb);
            g.fill(tx, ty + 14, tx + tw, ty + 15, tb);
            g.fill(tx, ty, tx + 2, ty + 15, tb);
            g.fill(tx + tw - 1, ty, tx + tw, ty + 15, tb);
            HoloUi.text(g, font, label, tx + 5, ty + 4, hoveredCat.accentColor, 0.98F);
        }
    }

    private static int countItemsInCategory(ModCreativeCategory cat) {
        int n = 0;
        for (ItemStack st : ModItems.CYBERWARE_TAB.getDisplayItems()) {
            if (ModCreativeCategory.categoryOf(st) == cat) n++;
        }
        return n;
    }

    /**
     * Полностью рисует киберпанк-фон окна творческого инвентаря поверх ванильной серой текстуры
     * (до отрисовки активной вкладки, чтобы та бесшовно стыковалась с рамкой).
     */
    public static void drawCreativeWindow(
            GuiGraphicsExtractor g,
            CreativeModeInventoryScreen screen,
            int leftPos,
            int topPos,
            int mouseX,
            int mouseY,
            float scrollOffs,
            boolean canScroll
    ) {
        int x0 = leftPos;
        int y0 = topPos;
        int x1 = x0 + WIN_W;
        int y1 = y0 + WIN_H;
        long now = System.currentTimeMillis();
        float pulse = 0.88F + 0.12F * Mth.sin(now / 420.0F);

        // Внешнее неоновое свечение панели
        HoloUi.glow(g, x0, y0, x1, y1, CRIMSON, 0.24F * pulse, 5);
        HoloUi.glow(g, x0 + 2, y0 + 2, x1 - 2, y1 - 2, CYAN, 0.08F, 2);

        // Основной обсидианово-тёмный фон с красноватым оттенком
        g.fill(x0, y0, x1, y1, 0xF20A070F);
        g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 17, 0xCC180812);

        // Тонкая голографическая сетка (шаг 18px совпадает со слотами)
        for (int gx = x0 + 8; gx < x1 - 2; gx += 18) {
            g.fill(gx, y0 + 17, gx + 1, y1 - 2, 0x16D82B3E);
        }
        for (int gy = y0 + 17; gy < y1 - 2; gy += 18) {
            g.fill(x0 + 2, gy, x1 - 2, gy + 1, 0x16D82B3E);
        }

        // Полосы развёртки
        HoloUi.scanlines(g, x0 + 1, y0 + 1, x1 - 1, y1 - 1, CRIMSON, 0.45F);

        // Внешняя малиновая рамка
        int frame = HoloUi.argb(0.88F, CRIMSON);
        g.fill(x0, y0, x1, y0 + 1, frame);
        g.fill(x0, y1 - 1, x1, y1, frame);
        g.fill(x0, y0, x0 + 1, y1, frame);
        g.fill(x1 - 1, y0, x1, y1, frame);

        // Бирюзовые угловые скобки (как в CyberwareScreen)
        int corner = HoloUi.argb(0.95F, CYAN);
        int c = 7;
        g.fill(x0, y0, x0 + c, y0 + 2, corner);
        g.fill(x0, y0, x0 + 2, y0 + c, corner);
        g.fill(x1 - c, y0, x1, y0 + 2, corner);
        g.fill(x1 - 2, y0, x1, y0 + c, corner);
        g.fill(x0, y1 - 2, x0 + c, y1, corner);
        g.fill(x0, y1 - c, x0 + 2, y1, corner);
        g.fill(x1 - c, y1 - 2, x1, y1, corner);
        g.fill(x1 - 2, y1 - c, x1, y1, corner);

        // Шапка окна: название вкладки слева + тех-тег (оставляем x+169..192 свободным под кнопки страниц Fabric < >)
        g.fill(x0 + 1, y0 + 16, x1 - 1, y0 + 17, HoloUi.argb(0.55F, CYAN));
        g.fill(x0 + 6, y0 + 15, x0 + 78, y0 + 16, HoloUi.argb(0.90F, CYAN));

        Font font = Minecraft.getInstance().font;
        String title = activeCategory.displayName().getString().toUpperCase(java.util.Locale.ROOT);
        int titleCol = activeCategory.accentColor;
        float titleScale = 0.80F;
        int maxTitleW = 108;
        if (Math.round(font.width(title) * titleScale) > maxTitleW) {
            titleScale = Math.max(0.62F, (float) maxTitleW / Math.max(1, font.width(title)));
        }
        g.pose().pushMatrix();
        g.pose().translate(x0 + 8.0F, y0 + 5.0F);
        g.pose().scale(titleScale, titleScale);
        HoloUi.text(g, font, title, 0, 0, titleCol, 0.96F);
        g.pose().popMatrix();

        // Компактная тех-метка правее заголовка, но строго левее кнопок страниц Fabric (x0 + 171)
        String tag = "ARASAKA // 2.6";
        float tagScale = 0.58F;
        int tagW = Math.round(font.width(tag) * tagScale);
        int tagX = x0 + 166 - tagW;
        if (tagX > x0 + 8 + Math.round(font.width(title) * titleScale) + 4) {
            g.pose().pushMatrix();
            g.pose().translate(tagX, y0 + 6.0F);
            g.pose().scale(tagScale, tagScale);
            HoloUi.text(g, font, tag, 0, 0, CRIMSON, 0.82F);
            g.pose().popMatrix();
        }

        // 5x9 слотов креатива (x = 9 + col*18, y = 18 + row*18)
        var slots = screen.getMenu().slots;
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 9; col++) {
                int idx = row * 9 + col;
                int sx = x0 + 8 + col * 18;
                int sy = y0 + 17 + row * 18;
                boolean filled = idx < slots.size() && slots.get(idx).hasItem();
                boolean hovered = mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18;
                drawCyberSlot(g, sx, sy, filled, hovered, false);
            }
        }

        // Разделитель между сеткой имплантов и хотбаром игрока
        g.fill(x0 + 8, y0 + 109, x0 + 170, y0 + 110, HoloUi.argb(0.42F, CRIMSON));
        g.fill(x0 + 8, y0 + 109, x0 + 26, y0 + 110, HoloUi.argb(0.85F, CYAN));
        g.fill(x0 + 152, y0 + 109, x0 + 170, y0 + 110, HoloUi.argb(0.85F, CYAN));

        // 9 слотов хотбара игрока (x = 9 + col*18, y = 112)
        for (int col = 0; col < 9; col++) {
            int idx = 45 + col;
            int sx = x0 + 8 + col * 18;
            int sy = y0 + 111;
            boolean filled = idx < slots.size() && slots.get(idx).hasItem();
            boolean hovered = mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18;
            drawCyberSlot(g, sx, sy, filled, hovered, true);
        }

        // Киберпанк-скроллбар справа (x = 175..187, y = 18..128)
        drawCyberScrollbar(g, x0 + 175, y0 + 18, 12, 110, scrollOffs, canScroll);
    }

    private static void drawCyberSlot(GuiGraphicsExtractor g, int sx, int sy, boolean filled, boolean hovered, boolean hotbar) {
        int bg = hovered ? 0xE0132532 : (filled ? 0xD80D1620 : 0xB8090E15);
        g.fill(sx, sy, sx + 18, sy + 18, bg);

        int borderRgb = hovered ? AMBER : (filled ? (hotbar ? CRIMSON : CYAN) : CYAN);
        float borderAlpha = hovered ? 0.95F : (filled ? 0.48F : 0.20F);
        int border = HoloUi.argb(borderAlpha, borderRgb);
        g.fill(sx, sy, sx + 18, sy + 1, border);
        g.fill(sx, sy + 17, sx + 18, sy + 18, border);
        g.fill(sx, sy, sx + 1, sy + 18, border);
        g.fill(sx + 17, sy, sx + 18, sy + 18, border);

        if (hovered) {
            // Прицельные уголки наведения
            int hi = HoloUi.argb(0.95F, CYAN);
            g.fill(sx, sy, sx + 4, sy + 1, hi);
            g.fill(sx, sy, sx + 1, sy + 4, hi);
            g.fill(sx + 14, sy + 17, sx + 18, sy + 18, hi);
            g.fill(sx + 17, sy + 14, sx + 18, sy + 18, hi);
        } else if (filled) {
            // Крошечный неоновый индикатор в левом верхнем углу занятого слота
            g.fill(sx + 1, sy + 1, sx + 3, sy + 2, HoloUi.argb(0.75F, hotbar ? AMBER : CYAN));
        }
    }

    private static void drawCyberScrollbar(
            GuiGraphicsExtractor g, int sx, int sy, int w, int h, float scrollOffs, boolean canScroll
    ) {
        // Трек скроллбара
        g.fill(sx, sy, sx + w, sy + h, 0xCC0A0810);
        int trackBorder = HoloUi.argb(0.45F, CRIMSON);
        g.fill(sx, sy, sx + w, sy + 1, trackBorder);
        g.fill(sx, sy + h - 1, sx + w, sy + h, trackBorder);
        g.fill(sx, sy, sx + 1, sy + h, trackBorder);
        g.fill(sx + w - 1, sy, sx + w, sy + h, trackBorder);

        // Деления шкалы внутри трека
        for (int ty = sy + 6; ty < sy + h - 4; ty += 8) {
            g.fill(sx + 3, ty, sx + w - 3, ty + 1, 0x28D82B3E);
        }

        // Ползунок (12x15, как в ванили)
        int thumbH = 15;
        int thumbY = sy + Math.round((h - thumbH - 2) * Mth.clamp(scrollOffs, 0.0F, 1.0F)) + 1;
        int accent = canScroll ? CYAN : CRIMSON;
        if (canScroll) {
            HoloUi.glow(g, sx + 1, thumbY, sx + w - 1, thumbY + thumbH, CYAN, 0.25F, 2);
        }
        g.fill(sx + 1, thumbY, sx + w - 1, thumbY + thumbH, canScroll ? 0xE8132B38 : 0xB01D0E16);
        int tb = HoloUi.argb(canScroll ? 0.95F : 0.45F, accent);
        g.fill(sx + 1, thumbY, sx + w - 1, thumbY + 1, tb);
        g.fill(sx + 1, thumbY + thumbH - 1, sx + w - 1, thumbY + thumbH, tb);
        g.fill(sx + 1, thumbY, sx + 2, thumbY + thumbH, tb);
        g.fill(sx + w - 2, thumbY, sx + w - 1, thumbY + thumbH, tb);
        // Три горизонтальные насечки на ползунке
        for (int i = -1; i <= 1; i++) {
            g.fill(sx + 3, thumbY + 7 + i * 2, sx + w - 3, thumbY + 8 + i * 2, HoloUi.argb(canScroll ? 0.85F : 0.35F, accent));
        }
    }

    /**
     * Фирменный киберпанк-ярлык вкладки в верхнем или нижнем ряду вкладок креатива.
     * Сразу выделяется неоновой рамкой и бесшовно сливается с окном, когда вкладка активна.
     */
    public static void drawCyberTabButton(
            GuiGraphicsExtractor g,
            CreativeModeTab tab,
            boolean selected,
            int x,
            int y,
            boolean isTop,
            int mouseX,
            int mouseY
    ) {
        int w = 26;
        int h = 32;
        boolean hovered = mouseX > x && mouseY > y && mouseX < x + w && mouseY < y + h;
        if (!selected && hovered) {
            g.requestCursor(CursorTypes.POINTING_HAND);
        }

        // Высота видимой части вкладки (активная выступает на 4px внутрь окна и перекрывает его границу)
        int top = isTop ? y + (selected ? 0 : 2) : y + (selected ? 0 : 4);
        int bottom = isTop ? y + (selected ? 31 : 28) : y + (selected ? 32 : 30);

        int accent = selected ? CYAN : (hovered ? AMBER : CRIMSON);
        if (selected || hovered) {
            HoloUi.glow(g, x + 1, top + 1, x + w - 1, bottom - 1, accent, selected ? 0.24F : 0.16F, 2);
        }

        // Фон вкладки (при selected совпадает с фоном окна 0xF20A070F для бесшовного стыка)
        g.fill(x + 1, top + 1, x + w - 1, bottom - (selected && isTop ? 0 : 1), selected ? 0xF20A070F : (hovered ? 0xE816111F : 0xDC0E0913));

        int border = HoloUi.argb(selected ? 0.95F : (hovered ? 0.90F : 0.72F), accent);
        int side = HoloUi.argb(selected ? 0.90F : 0.65F, selected ? CRIMSON : accent);

        // Левая и правая границы
        g.fill(x, top + 1, x + 1, bottom - 1, side);
        g.fill(x + w - 1, top + 1, x + w, bottom - 1, side);

        if (isTop) {
            // Верхняя неоновая полоса + уголки
            g.fill(x + 1, top, x + w - 1, top + 1, border);
            g.fill(x + 2, top + 1, x + w - 2, top + 2, HoloUi.argb(selected ? 0.75F : 0.35F, accent));
            if (selected) {
                // Перекрываем малиновую границу окна, чтобы вкладка визуально сливалась с шапкой
                g.fill(x + 1, bottom - 3, x + w - 1, bottom + 1, 0xF20A070F);
                g.fill(x, bottom - 3, x + 1, bottom, side);
                g.fill(x + w - 1, bottom - 3, x + w, bottom, side);
            }
        } else {
            // Нижняя неоновая полоса + уголки
            g.fill(x + 1, bottom - 1, x + w - 1, bottom, border);
            g.fill(x + 2, bottom - 2, x + w - 2, bottom - 1, HoloUi.argb(selected ? 0.75F : 0.35F, accent));
            if (selected) {
                g.fill(x + 1, top, x + w - 1, top + 4, 0xF20A070F);
                g.fill(x, top, x + 1, top + 4, side);
                g.fill(x + w - 1, top, x + w, top + 4, side);
            }
        }

        // Иконка вкладки (Сандевистан)
        int iconX = x + 13 - 8;
        int iconY = y + 16 - 8 + (isTop ? 1 : -1);
        g.item(tab.getIconItem(), iconX, iconY);
    }
}
