package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CapriEmotion;
import com.smi7i.sandevistan.CapriRedstoneHackPayload;
import com.smi7i.sandevistan.CapriRedstoneServer;
import com.smi7i.sandevistan.CyberdeckServer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

/**
 * Радиальное меню быстрого сканирования и взлома ИИ-чипа «Капри» (клавиша [G]):
 * 8 неоновых секторов вокруг центра экрана для мгновенного поиска руд, сундуков,
 * спавнеров, врагов, редстоуна или удалённого взлома механизма под прицелом.
 */
public final class CapriRadialMenuScreen extends Screen {
    private record Slice(String titleKey, int radius, String query, int colorRgb, boolean isRedstoneHack) {}

    private static final Slice[] SLICES = {
            new Slice("capri.sandevistan.radial.diamonds", 32, "diamond", 0x2CE8F5, false),
            new Slice("capri.sandevistan.radial.debris", 32, "debris", 0xFF6A28, false),
            new Slice("capri.sandevistan.radial.ores", 28, "ores", 0x18F260, false),
            new Slice("capri.sandevistan.radial.chests", 36, "chest", 0xF0B828, false),
            new Slice("capri.sandevistan.radial.spawners", 40, "spawner", 0xF50E48, false),
            new Slice("capri.sandevistan.radial.hostiles", 40, "hostile", 0xFF2846, false),
            new Slice("capri.sandevistan.radial.redstone", 32, "redstone", 0xD838FF, false),
            new Slice("capri.sandevistan.radial.hack", 0, "__redstone_hack__", 0xFF1C3C, true)
    };

    private static final int RING_RADIUS = 72;
    private static final int CARD_W = 66;
    private static final int CARD_H = 22;

    private int hoveredIndex = -1;

    public CapriRadialMenuScreen() {
        super(Component.translatable("capri.sandevistan.radial.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        updateHover(event.x(), event.y());
        if (hoveredIndex >= 0 && hoveredIndex < SLICES.length) {
            triggerSlice(SLICES[hoveredIndex]);
        }
        this.onClose();
        return true;
    }

    private void updateHover(double mx, double my) {
        double cx = this.width * 0.5;
        double cy = this.height * 0.5;
        double dx = mx - cx;
        double dy = my - cy;
        if (dx * dx + dy * dy < 16.0 * 16.0) {
            hoveredIndex = -1;
            return;
        }
        double angle = Math.atan2(dy, dx) + Math.PI * 0.5; // 0 = вверх (12 часов)
        if (angle < 0.0) angle += Math.PI * 2.0;
        double step = (Math.PI * 2.0) / SLICES.length;
        hoveredIndex = ((int) Math.floor((angle + step * 0.5) / step)) % SLICES.length;
    }

    private void triggerSlice(Slice slice) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !CyberdeckServer.hasCapri(mc.player)) return;

        if (slice.isRedstoneHack) {
            if (!tryHackAimedMechanism(mc, false)) {
                CapriRadarClient.clear();
                CapriDialogueManager.showConfigNotice(
                        Component.translatable("capri.sandevistan.radial.aim_notice").getString(),
                        CapriEmotion.STEALTH);
            }
            return;
        }

        int rad = switch (slice.query) {
            case "ores" -> 28;
            case "chest" -> 36;
            case "spawner", "hostile" -> 40;
            default -> 32;
        };
        CapriRadarClient.requestScan(slice.query, rad);
    }

    public static boolean tryHackAimedMechanism(Minecraft mc, boolean overloadMode) {
        if (mc.player == null || mc.level == null || !CyberdeckServer.hasCapri(mc.player)) return false;
        HitResult hit = mc.player.pick(CapriRedstoneServer.REMOTE_HACK_RANGE, 1.0F, false);
        if (hit instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = bhr.getBlockPos();
            if (CapriRedstoneServer.isHackableMechanism(mc.level.getBlockState(pos).getBlock())) {
                int mode = overloadMode ? CapriRedstoneHackPayload.MODE_OVERLOAD_LOCK : CapriRedstoneHackPayload.MODE_TOGGLE;
                ClientPlayNetworking.send(new CapriRedstoneHackPayload(pos, mode));
                CapriDesktopPet.triggerScanOrHack(50, overloadMode ? 0xFF1C3C : 0x2CE8F5,
                        overloadMode ? "OVERLOAD" : "REMOTE HACK");
                return true;
            }
        }
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Полупрозрачная киберпанк-дымка без жёсткого затемнения мира
        g.fill(0, 0, this.width, this.height, 0x3809040E);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        updateHover(mouseX, mouseY);
        long now = System.currentTimeMillis();
        float flick = HoloUi.flicker(now, 53);
        int cx = this.width / 2;
        int cy = this.height / 2;

        // Центральный хаб радиального меню
        int hubR = 26;
        g.fill(cx - hubR, cy - hubR, cx + hubR, cy + hubR, 0xCC0D0512);
        int hubCol = hoveredIndex >= 0 ? SLICES[hoveredIndex].colorRgb : CapriDialogueManager.MAGENTA;
        g.fill(cx - hubR, cy - hubR, cx + hubR, cy - hubR + 1, HoloUi.argb(0.90F * flick, hubCol));
        g.fill(cx - hubR, cy + hubR - 1, cx + hubR, cy + hubR, HoloUi.argb(0.90F * flick, hubCol));
        g.fill(cx - hubR, cy - hubR, cx - hubR + 1, cy + hubR, HoloUi.argb(0.90F * flick, hubCol));
        g.fill(cx + hubR - 1, cy - hubR, cx + hubR, cy + hubR, HoloUi.argb(0.90F * flick, hubCol));

        drawCenteredScaled(g, "CAPRI", cx, cy - 8, CapriDialogueManager.NEON_GREEN, 0.96F * flick, 0.72F);
        drawCenteredScaled(g, "RADAR", cx, cy + 1, hubCol, 0.92F * flick, 0.60F);

        // 8 радиальных карточек
        for (int i = 0; i < SLICES.length; i++) {
            Slice s = SLICES[i];
            double angle = -Math.PI * 0.5 + (Math.PI * 2.0 * i) / SLICES.length;
            int sx = cx + (int) Math.round(Math.cos(angle) * RING_RADIUS);
            int sy = cy + (int) Math.round(Math.sin(angle) * RING_RADIUS);
            boolean sel = (i == hoveredIndex);

            int x0 = sx - CARD_W / 2;
            int y0 = sy - CARD_H / 2;
            int x1 = x0 + CARD_W;
            int y1 = y0 + CARD_H;

            if (sel) {
                HoloUi.glow(g, x0, y0, x1, y1, s.colorRgb, 0.30F * flick, 4);
            }
            g.fillGradient(x0, y0, x1, y1,
                    sel ? 0xE6220B1C : 0xC4120714,
                    sel ? 0xEA120512 : 0xCC0A040E);

            int border = HoloUi.argb((sel ? 0.98F : 0.62F) * flick, s.colorRgb);
            g.fill(x0, y0, x1, y0 + 1, border);
            g.fill(x0, y1 - 1, x1, y1, border);
            g.fill(x0, y0, x0 + (sel ? 3 : 1), y1, border);
            g.fill(x1 - 1, y0, x1, y1, border);

            String label = Component.translatable(s.titleKey).getString();
            String sub = s.radius > 0
                    ? Component.translatable("capri.sandevistan.unit.meters_short", s.radius).getString()
                    : Component.translatable("capri.sandevistan.radial.aim").getString();
            drawCenteredScaled(g, label, sx, y0 + 4, sel ? 0xFFFFFF : s.colorRgb, 0.96F * flick, 0.58F);
            drawCenteredScaled(g, sub, sx, y0 + 13, sel ? s.colorRgb : 0x9E8EA6, 0.88F * flick, 0.50F);
        }

        // Подсказка внизу
        String hint = Component.translatable("capri.sandevistan.radial.hint").getString();
        drawCenteredScaled(g, hint, cx, Mth.clamp(cy + RING_RADIUS + 26, 20, this.height - 14),
                0xC8F8EE, 0.88F * flick, 0.56F);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void drawCenteredScaled(GuiGraphicsExtractor g, String text, int cx, int y, int rgb, float alpha, float scale) {
        int tw = Math.round(this.font.width(text) * scale);
        g.pose().pushMatrix();
        g.pose().translate(cx - tw * 0.5F, y);
        g.pose().scale(scale, scale);
        HoloUi.text(g, this.font, text, 0, 0, rgb, alpha);
        g.pose().popMatrix();
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(null);
        }
    }
}
