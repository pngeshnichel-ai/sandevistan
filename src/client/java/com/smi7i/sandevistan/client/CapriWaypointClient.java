package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CapriEmotion;
import com.smi7i.sandevistan.CapriLocateRequestPayload;
import com.smi7i.sandevistan.CapriWaypointPayload;
import com.smi7i.sandevistan.CyberdeckServer;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;

/**
 * Клиентский AR-навигатор ИИ-чипа «Капри» в стиле оптики Кироси:
 * 1. Принимает CapriWaypointPayload от сервера, рассчитывает горизонтальную дистанцию,
 *    относительное направление от взгляда игрока (прямо по курсу / правее / левее / за спиной)
 *    и сторону света (С, СВ, В, ЮВ, Ю, ЮЗ, З, СЗ), обновляя HUD-плашку Капри;
 * 2. Проецирует 3D-координаты (x + 0.5, player.getY() + 1.5, z + 0.5) в 2D-координаты экрана;
 *    если цель вне угла обзора — прижимает маркер к краю экрана со стрелкой направления;
 * 3. Автоматически снимает метку при приближении < 16 блоков, смене измерения или по команде [[LOCATE:clear]].
 */
public final class CapriWaypointClient {
    private static final int CYAN = 0x2CE8F5;
    private static final int MAGENTA = 0xF50E48;
    private static final int NEON_GREEN = 0x18F260;
    private static final int AMBER = 0xF0B828;
    private static final double ARRIVAL_RADIUS = 16.0;

    private record ActiveWaypoint(String displayName, int x, int y, int z, ResourceKey<Level> dimension) {}

    private static @Nullable ActiveWaypoint active = null;

    private CapriWaypointClient() {}

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(CapriWaypointPayload.TYPE,
                (payload, context) -> handleWaypoint(payload));

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CROSSHAIR,
                Identifier.fromNamespaceAndPath("sandevistan", "capri_ar_waypoint"),
                CapriWaypointClient::renderArMarker);
    }

    public static void clear() {
        active = null;
    }

    public static void executeLocateCommand(CapriAiBrain.LocateCommand cmd) {
        if (cmd == null) return;
        if ("clear".equalsIgnoreCase(cmd.category())) {
            active = null;
            CapriRadarClient.clear();
            return;
        }
        if ("scan".equalsIgnoreCase(cmd.category())) {
            CapriRadarClient.requestScan(cmd.target(), 32);
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !CyberdeckServer.hasCapri(mc.player)) return;
        ClientPlayNetworking.send(new CapriLocateRequestPayload(cmd.category(), cmd.target()));
    }

    public static void tick(Minecraft mc) {
        if (active == null) return;
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || !CyberdeckServer.hasCapri(player)) {
            active = null;
            return;
        }
        if (!player.level().dimension().equals(active.dimension)) {
            active = null;
            return;
        }
        double dx = (active.x + 0.5) - player.getX();
        double dz = (active.z + 0.5) - player.getZ();
        if (dx * dx + dz * dz < ARRIVAL_RADIUS * ARRIVAL_RADIUS) {
            String reached = active.displayName;
            active = null;
            String msg = Component.translatable("capri.sandevistan.waypoint.reached", reached).getString();
            CapriDialogueManager.showWaypointResult(msg, CapriEmotion.WINK);
        }
    }

    private static void handleWaypoint(CapriWaypointPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) return;

        String name = resolveDisplayName(payload.displayName());

        if (!payload.found()) {
            String msg = Component.translatable("capri.sandevistan.waypoint.not_found", name).getString();
            CapriDialogueManager.showWaypointResult(msg, CapriEmotion.SKEPTICAL);
            return;
        }

        active = new ActiveWaypoint(name, payload.x(), payload.y(), payload.z(), player.level().dimension());

        double dx = (payload.x() + 0.5) - player.getX();
        double dz = (payload.z() + 0.5) - player.getZ();
        int dist = Math.max(1, (int) Math.round(Math.hypot(dx, dz)));

        String relDir = computeRelativeDirection(player.getYRot(), dx, dz);
        String compass = computeCompass(dx, dz);

        String resultLine = Component.translatable("capri.sandevistan.waypoint.found",
                name, dist, relDir, compass, payload.x(), payload.z()).getString();

        CapriDialogueManager.showWaypointResult(resultLine, CapriEmotion.EXCITED);
    }

    private static String resolveDisplayName(String raw) {
        if (raw == null || raw.isBlank()) {
            return Component.translatable("capri.sandevistan.waypoint.default_target").getString();
        }
        if (raw.startsWith("biome.") || raw.startsWith("capri.sandevistan.")) {
            String translated = Component.translatable(raw).getString();
            if (!translated.equals(raw)) return translated;
            int lastDot = raw.lastIndexOf('.');
            String tail = lastDot >= 0 ? raw.substring(lastDot + 1) : raw;
            String clean = tail.replace('_', ' ');
            return clean.isEmpty() ? raw : (Character.toUpperCase(clean.charAt(0)) + clean.substring(1));
        }
        return raw;
    }

    private static String computeCompass(double dx, double dz) {
        // В Minecraft: -Z = Север (0°), +X = Восток (90°), +Z = Юг (180°), -X = Запад (270°)
        double deg = Math.toDegrees(Math.atan2(dx, -dz));
        double norm = ((deg % 360.0) + 360.0) % 360.0;
        int idx = (int) Math.round(norm / 45.0) % 8;
        String key = switch (idx) {
            case 0 -> "capri.sandevistan.compass.n";
            case 1 -> "capri.sandevistan.compass.ne";
            case 2 -> "capri.sandevistan.compass.e";
            case 3 -> "capri.sandevistan.compass.se";
            case 4 -> "capri.sandevistan.compass.s";
            case 5 -> "capri.sandevistan.compass.sw";
            case 6 -> "capri.sandevistan.compass.w";
            default -> "capri.sandevistan.compass.nw";
        };
        return Component.translatable(key).getString();
    }

    private static String computeRelativeDirection(float yawDeg, double dx, double dz) {
        double yawRad = Math.toRadians(yawDeg);
        // Вектор взгляда в Minecraft: (-sin(yaw), cos(yaw)), вектор вправо: (-cos(yaw), -sin(yaw))
        double fx = -Math.sin(yawRad);
        double fz = Math.cos(yawRad);
        double rx = -Math.cos(yawRad);
        double rz = -Math.sin(yawRad);

        double forwardDot = dx * fx + dz * fz;
        double rightDot = dx * rx + dz * rz;
        double relDeg = Math.toDegrees(Math.atan2(rightDot, forwardDot)); // 0=вперёд, +90=вправо, -90=влево

        double abs = Math.abs(relDeg);
        String key;
        if (abs <= 22.5) key = "capri.sandevistan.reldir.ahead";
        else if (abs >= 157.5) key = "capri.sandevistan.reldir.behind";
        else if (relDeg > 0) {
            if (relDeg <= 67.5) key = "capri.sandevistan.reldir.front_right";
            else if (relDeg <= 112.5) key = "capri.sandevistan.reldir.right";
            else key = "capri.sandevistan.reldir.back_right";
        } else {
            if (relDeg >= -67.5) key = "capri.sandevistan.reldir.front_left";
            else if (relDeg >= -112.5) key = "capri.sandevistan.reldir.left";
            else key = "capri.sandevistan.reldir.back_left";
        }
        return Component.translatable(key).getString();
    }

    private static void renderArMarker(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        ActiveWaypoint wp = active;
        if (wp == null) return;
        if (com.smi7i.sandevistan.client.mech.MechShowdownClient.hideHud()) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || !CyberdeckServer.hasCapri(player)) return;
        if (!player.level().dimension().equals(wp.dimension)) return;

        Camera cam = mc.gameRenderer.mainCamera();
        Vec3 camPos = cam.position();
        double targetX = wp.x + 0.5;
        double targetY = player.getY() + 1.5;
        double targetZ = wp.z + 0.5;

        double relX = targetX - camPos.x;
        double relY = targetY - camPos.y;
        double relZ = targetZ - camPos.z;

        Vector3fc fwd = cam.forwardVector();
        Vector3fc up = cam.upVector();
        Vector3fc left = cam.leftVector();

        // Координаты цели в пространстве камеры: camZ > 0 спереди, camX > 0 справа, camY > 0 сверху
        double camZ = relX * fwd.x() + relY * fwd.y() + relZ * fwd.z();
        double camX = -(relX * left.x() + relY * left.y() + relZ * left.z());
        double camY = relX * up.x() + relY * up.y() + relZ * up.z();

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        double cx = sw * 0.5;
        double cy = sh * 0.5;

        float fovDeg = Mth.clamp(cam.getFov(), 25.0F, 140.0F);
        double tanHalfY = Math.tan(Math.toRadians(fovDeg * 0.5));
        double aspect = (double) Math.max(1, sw) / (double) Math.max(1, sh);
        double tanHalfX = tanHalfY * aspect;

        int padX = 34;
        int padY = 26;
        double halfBoundX = Math.max(12.0, cx - padX);
        double halfBoundY = Math.max(12.0, cy - padY);

        boolean offScreen;
        double sx;
        double sy;
        double edgeDirX = 0.0;
        double edgeDirY = 0.0;

        if (camZ > 0.05) {
            double ndcX = camX / (camZ * tanHalfX);
            double ndcY = camY / (camZ * tanHalfY);
            sx = cx + ndcX * cx;
            sy = cy - ndcY * cy;
            offScreen = (sx < padX || sx > sw - padX || sy < padY || sy > sh - padY);
            if (offScreen) {
                edgeDirX = sx - cx;
                edgeDirY = sy - cy;
            }
        } else {
            offScreen = true;
            // Цель за спиной: проецируем направление (camX, -camY) на край экрана без инверсии
            edgeDirX = camX;
            edgeDirY = -camY;
            if (Math.abs(edgeDirX) < 1e-4 && Math.abs(edgeDirY) < 1e-4) {
                edgeDirY = 1.0; // Строго за спиной — прижимаем к нижнему краю
            }
            sx = cx;
            sy = cy;
        }

        if (offScreen) {
            double scaleX = Math.abs(edgeDirX) > 1e-5 ? (halfBoundX / Math.abs(edgeDirX)) : Double.MAX_VALUE;
            double scaleY = Math.abs(edgeDirY) > 1e-5 ? (halfBoundY / Math.abs(edgeDirY)) : Double.MAX_VALUE;
            double t = Math.min(scaleX, scaleY);
            sx = cx + edgeDirX * t;
            sy = cy + edgeDirY * t;
        }

        int mx = Mth.clamp((int) Math.round(sx), padX, sw - padX);
        int my = Mth.clamp((int) Math.round(sy), padY, sh - padY);

        int dist = Math.max(1, (int) Math.round(Math.hypot(targetX - player.getX(), targetZ - player.getZ())));
        long now = System.currentTimeMillis();
        float flick = HoloUi.flicker(now, 47);
        float pulse = 0.78F + 0.22F * Mth.sin(now * 0.006F);

        int primaryCol = offScreen ? AMBER : CYAN;
        int accentCol = offScreen ? MAGENTA : NEON_GREEN;

        // 1. Неоновый ромб Кироши
        drawDiamond(g, mx, my, 6, primaryCol, accentCol, flick * pulse);

        // 2. Стрелка направления у края экрана, если цель вне поля зрения
        if (offScreen) {
            drawEdgeArrow(g, mc.font, mx, my, edgeDirX, edgeDirY, MAGENTA, flick);
        }

        // 3. Компактная голографическая подпись: название цели + дистанция в метрах
        String title = wp.displayName.toUpperCase(Locale.ROOT);
        if (title.length() > 22) title = title.substring(0, 21) + "…";
        String distStr = Component.translatable("capri.sandevistan.unit.meters_short", dist).getString();

        Font font = mc.font;
        float titleScale = 0.58F;
        float distScale = 0.64F;
        int titleW = Math.round(font.width(title) * titleScale);
        int distW = Math.round(font.width(distStr) * distScale);
        int boxW = Math.max(titleW, distW) + 8;
        int boxH = 14;

        int lx = Mth.clamp(mx - boxW / 2, 4, sw - boxW - 4);
        int ly = (my + 10 + boxH <= sh - 4) ? (my + 10) : (my - 10 - boxH);

        g.fill(lx, ly, lx + boxW, ly + boxH, HoloUi.argb(0.72F * flick, 0x0B050F));
        g.fill(lx, ly, lx + boxW, ly + 1, HoloUi.argb(0.85F * flick, primaryCol));
        g.fill(lx, ly + boxH - 1, lx + boxW, ly + boxH, HoloUi.argb(0.45F * flick, MAGENTA));

        drawScaledText(g, font, title, lx + (boxW - titleW) / 2, ly + 2, primaryCol, 0.96F * flick, titleScale);
        drawScaledText(g, font, distStr, lx + (boxW - distW) / 2, ly + 8, accentCol, 0.98F * flick, distScale);
    }

    private static void drawDiamond(GuiGraphicsExtractor g, int cx, int cy, int r, int outerRgb, int coreRgb, float alpha) {
        int glowCol = HoloUi.argb(0.24F * alpha, outerRgb);
        g.fill(cx - r - 1, cy - 1, cx + r + 2, cy + 2, glowCol);
        g.fill(cx - 1, cy - r - 1, cx + 2, cy + r + 2, glowCol);

        int darkCol = HoloUi.argb(0.62F * alpha, 0x0A050E);
        int edgeCol = HoloUi.argb(0.96F * alpha, outerRgb);
        for (int dy = -r; dy <= r; dy++) {
            int span = r - Math.abs(dy);
            if (span > 1) {
                g.fill(cx - span + 1, cy + dy, cx + span, cy + dy + 1, darkCol);
            }
            g.fill(cx - span, cy + dy, cx - span + 1, cy + dy + 1, edgeCol);
            g.fill(cx + span, cy + dy, cx + span + 1, cy + dy + 1, edgeCol);
        }

        // Светящееся ядро внутри ромба
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, HoloUi.argb(0.98F * alpha, coreRgb));
    }

    private static void drawEdgeArrow(GuiGraphicsExtractor g, Font font, int mx, int my,
                                      double dirX, double dirY, int rgb, float alpha) {
        double len = Math.hypot(dirX, dirY);
        if (len < 1e-4) return;
        double nx = dirX / len;
        double ny = dirY / len;

        int ax = mx + (int) Math.round(nx * 12.0);
        int ay = my + (int) Math.round(ny * 12.0);
        String arrow;
        if (Math.abs(nx) > Math.abs(ny)) {
            arrow = nx > 0 ? "►" : "◄";
        } else {
            arrow = ny > 0 ? "▼" : "▲";
        }
        int aw = Math.round(font.width(arrow) * 0.72F);
        drawScaledText(g, font, arrow, ax - aw / 2, ay - 3, rgb, 0.98F * alpha, 0.72F);
    }

    private static void drawScaledText(GuiGraphicsExtractor g, Font font, String text,
                                       int x, int y, int rgb, float alpha, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        HoloUi.text(g, font, text, 0, 0, rgb, alpha);
        g.pose().popMatrix();
    }
}
