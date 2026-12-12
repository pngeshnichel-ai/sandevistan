package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.ImplantSlot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.Mth;

public final class ImplantSlotUi {
    private static final int TEAL = 0x2AE0C0;
    private static final int GREEN = 0x39FF6A;
    private static final int HALO = 6;

    private ImplantSlotUi() {}

    public static void draw(GuiGraphicsExtractor g, int x, int y, boolean filled, long timeMs) {
        draw(g, x, y, ImplantSlot.Kind.BACK, filled, timeMs);
    }

    public static void draw(GuiGraphicsExtractor g, int x, int y, ImplantSlot.Kind kind, boolean filled, long timeMs) {
        float pulse = 0.5F + 0.5F * Mth.sin(timeMs / 380.0F);
        int accent = filled ? GREEN : TEAL;
        int x1 = x + 18, y1 = y + 18;

        for (int i = HALO; i >= 1; i--) {
            float k = 1.0F - (float) (i - 1) / HALO;
            g.fill(x - i, y - i, x1 + i, y1 + i, HoloUi.argb(0.09F * k * k, 0x0A1414));
        }
        float glow = filled ? 0.10F + 0.10F * pulse : 0.06F;
        for (int i = 4; i >= 1; i--) {
            float k = 1.0F - (float) (i - 1) / 4;
            g.fill(RenderPipelines.GUI_TEXT_HIGHLIGHT, x - i, y - i, x1 + i, y1 + i,
                    0xFF000000 | HoloUi.scale(accent, glow * k * k));
        }

        g.fillGradient(x, y, x1, y1, 0xF0142220, 0xF00A1312);
        g.fill(x + 1, y + 1, x1 - 1, y + 2, HoloUi.argb(0.18F, accent));

        if (!filled) {
            int ghost = HoloUi.argb(0.24F, TEAL);
            drawSilhouette(g, x, y, kind, ghost);
        }

        int scanY = y + 1 + (int) ((timeMs / 45) % 16);
        g.fill(RenderPipelines.GUI_TEXT_HIGHLIGHT, x + 1, scanY, x1 - 1, scanY + 1,
                0xFF000000 | HoloUi.scale(accent, filled ? 0.25F : 0.15F));

        int border = HoloUi.argb(filled ? 0.55F + 0.35F * pulse : 0.6F, accent);
        g.fill(x, y, x1, y + 1, border);
        g.fill(x, y1 - 1, x1, y1, border);
        g.fill(x, y, x + 1, y1, border);
        g.fill(x1 - 1, y, x1, y1, border);

        int corner = HoloUi.argb(1.0F, accent);
        int c = 4;
        g.fill(x - 1, y - 1, x + c, y, corner);
        g.fill(x - 1, y - 1, x, y + c, corner);
        g.fill(x1 - c, y1, x1 + 1, y1 + 1, corner);
        g.fill(x1, y1 - c, x1 + 1, y1 + 1, corner);
        g.fill(x1 - c, y - 1, x1 + 1, y, corner);
        g.fill(x1, y - 1, x1 + 1, y + c, corner);
        g.fill(x - 1, y1, x + c, y1 + 1, corner);
        g.fill(x - 1, y1 - c, x, y1 + 1, corner);
    }

    private static void drawSilhouette(GuiGraphicsExtractor g, int x, int y, ImplantSlot.Kind kind, int col) {
        int cx = x + 9;
        switch (kind) {
            case BACK -> {
                for (int v = 0; v < 5; v++) {
                    int vy = y + 3 + v * 3;
                    g.fill(cx - 2, vy, cx + 2, vy + 2, col);
                    g.fill(cx - 4, vy, cx - 3, vy + 1, col);
                    g.fill(cx + 3, vy, cx + 4, vy + 1, col);
                }
            }
            case HEAD -> {
                // Силуэт нейро-визора / модуля головы
                g.fill(cx - 4, y + 4, cx + 4, y + 5, col);
                g.fill(cx - 5, y + 5, cx + 5, y + 11, col);
                g.fill(cx - 3, y + 11, cx + 3, y + 14, col);
            }
            case ARMS -> {
                // Силуэт кибер-руки / клинков
                g.fill(x + 4, y + 4, x + 8, y + 13, col);
                g.fill(x + 10, y + 5, x + 14, y + 14, col);
                g.fill(x + 5, y + 13, x + 7, y + 15, col);
                g.fill(x + 11, y + 3, x + 13, y + 5, col);
            }
            case LEGS -> {
                // Силуэт кибер-ног / поршней
                g.fill(x + 5, y + 3, x + 8, y + 14, col);
                g.fill(x + 10, y + 3, x + 13, y + 14, col);
                g.fill(x + 4, y + 13, x + 8, y + 15, col);
                g.fill(x + 10, y + 13, x + 14, y + 15, col);
            }
            case SKIN -> {
                // Силуэт подкожного бронещита / гексагональной брони
                g.fill(cx - 5, y + 3, cx + 5, y + 5, col);
                g.fill(cx - 4, y + 5, cx + 4, y + 10, col);
                g.fill(cx - 3, y + 10, cx + 3, y + 13, col);
                g.fill(cx - 1, y + 13, cx + 1, y + 15, col);
            }
            case SKELETON -> {
                // Силуэт титановой грудной клетки и позвоночника
                g.fill(cx - 1, y + 3, cx + 1, y + 15, col);
                for (int r = 0; r < 4; r++) {
                    int ry = y + 4 + r * 3;
                    int span = r == 3 ? 3 : 5;
                    g.fill(cx - span, ry, cx - 1, ry + 2, col);
                    g.fill(cx + 1, ry, cx + span, ry + 2, col);
                }
            }
        }
    }
}