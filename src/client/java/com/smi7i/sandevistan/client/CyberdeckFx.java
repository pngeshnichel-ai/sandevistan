package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smi7i.sandevistan.QuickhackFxPayload;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 3D-эффекты нетраннерства и синергии Кибердеки + Моноструны:
 * - Неоновые кольца загрузки быстрого скрипта и луч передачи данных к цели;
 * - Зелёные вирусные дуги распространения «Заражения»;
 * - Огненная ударная сфера/кольцо критического термического взрыва (Перегрев + Термическая моноструна);
 * - Ломаные высоковольтные цепные молнии (Замыкание + Электрическая моноструна).
 */
public final class CyberdeckFx {
    private static final float SLOW_AGE = 0.35F;
    private static final int MAX_RINGS = 32;
    private static final int MAX_BEAMS = 40;

    private static final class RingFx {
        Vec3 center;
        float startRadius, endRadius, height;
        float age, prevAge, life;
        int color;
        boolean explosion;
    }

    private static final class BeamFx {
        Vec3[] pts;
        float width;
        float age, prevAge, life;
        int color;
    }

    private static final List<RingFx> RINGS = new ArrayList<>();
    private static final List<BeamFx> BEAMS = new ArrayList<>();
    private static final Random R = new Random();

    private CyberdeckFx() {}

    public static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> clear());
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (!IrisCompat.shadersActive() || !hasAny()) return;
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            submit(context.submitNodeCollector(), context.levelState().cameraRenderState, partial);
        });
    }

    public static void clear() {
        RINGS.clear();
        BEAMS.clear();
    }

    public static boolean hasAny() {
        return !RINGS.isEmpty() || !BEAMS.isEmpty();
    }

    public static void spawn(QuickhackFxPayload p) {
        Vec3 from = new Vec3(p.x0(), p.y0(), p.z0());
        Vec3 to = new Vec3(p.x1(), p.y1(), p.z1());
        switch (p.kind()) {
            case QuickhackFxPayload.KIND_UPLOAD -> {
                addRing(to, p.radius() * 0.5F, p.radius() * 1.45F, 0.28F, 14.0F, p.color(), false);
                addBeam(from, to, 0.024F, 9.0F, p.color(), 5, 0.14);
            }
            case QuickhackFxPayload.KIND_SPREAD -> {
                addRing(to, 0.35F, 1.15F, 0.22F, 12.0F, p.color(), false);
                addBeam(from, to, 0.030F, 11.0F, p.color(), 6, 0.22);
            }
            case QuickhackFxPayload.KIND_THERMAL_DETONATION -> {
                addRing(to, 0.45F, p.radius(), 0.55F, 14.0F, 0xFF6A10, true);
                addRing(to.add(0.0, 0.35, 0.0), 0.30F, p.radius() * 0.85F, 0.35F, 11.0F, 0xFFF29A, true);
            }
            case QuickhackFxPayload.KIND_CHAIN_SHOCK -> {
                addBeam(from, to, 0.044F, 10.0F, 0x2CE8FF, 8, 0.35);
                addBeam(from, to, 0.020F, 10.0F, 0xE8FFFF, 8, 0.22);
                addRing(to, 0.25F, 1.10F, 0.22F, 9.0F, 0x2CE8FF, false);
            }
            case QuickhackFxPayload.KIND_BLACKWALL_ARC -> {
                addBeam(from, to, 0.052F, 13.0F, 0xFF1C3C, 9, 0.38);
                addBeam(from, to, 0.022F, 13.0F, 0xF5C838, 9, 0.24);
                addRing(to, 0.30F, p.radius() * 1.65F, 0.42F, 15.0F, 0xFF1C3C, true);
                addRing(to.add(0.0, 0.28, 0.0), 0.20F, p.radius() * 1.15F, 0.26F, 12.0F, 0xF5C838, false);
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && com.smi7i.sandevistan.CyberdeckServer.hasCapri(mc.player)
                        && mc.player.position().distanceToSqr(from) < 36.0) {
                    CapriDesktopPet.triggerScanOrHack(65, 0xFF1C3C, "BLACKWALL");
                }
            }
        }
    }

    private static void addRing(Vec3 center, float startR, float endR, float height, float life, int color, boolean explosion) {
        if (RINGS.size() >= MAX_RINGS) RINGS.remove(0);
        RingFx r = new RingFx();
        r.center = center;
        r.startRadius = startR;
        r.endRadius = endR;
        r.height = height;
        r.life = life;
        r.color = color;
        r.explosion = explosion;
        RINGS.add(r);
    }

    private static void addBeam(Vec3 a, Vec3 b, float width, float life, int color, int segs, double jitter) {
        if (BEAMS.size() >= MAX_BEAMS) BEAMS.remove(0);
        BeamFx beam = new BeamFx();
        beam.pts = new Vec3[segs + 1];
        beam.pts[0] = a;
        beam.pts[segs] = b;
        for (int i = 1; i < segs; i++) {
            double u = i / (double) segs;
            Vec3 mid = a.lerp(b, u);
            beam.pts[i] = mid.add(
                    (R.nextDouble() - 0.5) * jitter,
                    (R.nextDouble() - 0.5) * jitter,
                    (R.nextDouble() - 0.5) * jitter
            );
        }
        beam.width = width;
        beam.life = life;
        beam.color = color;
        BEAMS.add(beam);
    }

    public static void tick(Minecraft mc) {
        if (mc.isPaused() || mc.level == null) return;
        float speed = SlowMotionClient.isSlowMotion() ? SLOW_AGE : 1.0F;
        for (Iterator<RingFx> it = RINGS.iterator(); it.hasNext(); ) {
            RingFx r = it.next();
            r.prevAge = r.age;
            r.age += speed;
            if (r.age >= r.life) it.remove();
        }
        for (Iterator<BeamFx> it = BEAMS.iterator(); it.hasNext(); ) {
            BeamFx b = it.next();
            b.prevAge = b.age;
            b.age += speed;
            if (b.age >= b.life) it.remove();
        }
    }

    public static void submit(SubmitNodeCollector collector, CameraRenderState camera, float partial) {
        if (!hasAny()) return;
        Vec3 cam = camera.pos;
        PoseStack pose = new PoseStack();
        pose.translate(-cam.x, -cam.y, -cam.z);

        collector.submitCustomGeometry(pose, GlowRender.eyes(), (pp, buffer) -> {
            for (RingFx r : RINGS) {
                drawRing(pp, buffer, r, partial);
            }
            for (BeamFx b : BEAMS) {
                float age = Mth.lerp(partial, b.prevAge, b.age);
                float t = Mth.clamp(age / b.life, 0.0F, 1.0F);
                float alpha = (1.0F - t) * 0.95F;
                if (alpha <= 0.02F) continue;
                int col = HoloUi.argb(alpha, b.color);
                float w = b.width * (1.0F - 0.35F * t);
                for (int i = 0; i < b.pts.length - 1; i++) {
                    drawBeamSegment(pp, buffer, b.pts[i], b.pts[i + 1], cam, w, col);
                }
            }
        });
    }

    private static void drawRing(PoseStack.Pose pose, VertexConsumer buf, RingFx r, float partial) {
        float age = Mth.lerp(partial, r.prevAge, r.age);
        float t = Mth.clamp(age / r.life, 0.0F, 1.0F);
        float eased = 1.0F - (1.0F - t) * (1.0F - t);
        float rad = Mth.lerp(eased, r.startRadius, r.endRadius);
        float alpha = (1.0F - t) * (1.0F - t * 0.45F) * 0.92F;
        if (alpha <= 0.02F) return;

        float yBase = (float) r.center.y + (r.explosion ? 0.0F : (t - 0.5F) * 0.95F);
        float yTop = yBase + r.height * (1.0F - 0.35F * t);
        int cBot = HoloUi.argb(alpha, r.color);
        int cTop = HoloUi.argb(r.explosion ? alpha * 0.15F : 0.04F, r.color);

        int steps = 28;
        for (int i = 0; i < steps; i++) {
            double a0 = (Math.PI * 2.0 * i) / steps;
            double a1 = (Math.PI * 2.0 * (i + 1)) / steps;
            float x0 = (float) (r.center.x + Math.cos(a0) * rad);
            float z0 = (float) (r.center.z + Math.sin(a0) * rad);
            float x1 = (float) (r.center.x + Math.cos(a1) * rad);
            float z1 = (float) (r.center.z + Math.sin(a1) * rad);

            GlowRender.vertex(buf, pose, x0, yBase, z0, cBot);
            GlowRender.vertex(buf, pose, x0, yTop, z0, cTop);
            GlowRender.vertex(buf, pose, x1, yTop, z1, cTop);
            GlowRender.vertex(buf, pose, x1, yBase, z1, cBot);

            GlowRender.vertex(buf, pose, x1, yBase, z1, cBot);
            GlowRender.vertex(buf, pose, x1, yTop, z1, cTop);
            GlowRender.vertex(buf, pose, x0, yTop, z0, cTop);
            GlowRender.vertex(buf, pose, x0, yBase, z0, cBot);
        }
    }

    private static void drawBeamSegment(PoseStack.Pose pose, VertexConsumer buf, Vec3 a, Vec3 b, Vec3 cam, float halfW, int argb) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0E-6) return;
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 side = dir.cross(cam.subtract(mid));
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(0.0, 1.0, 0.0);
        else side = side.normalize().scale(halfW);

        Vec3 a0 = a.subtract(side), a1 = a.add(side);
        Vec3 b1 = b.add(side), b0 = b.subtract(side);
        GlowRender.vertex(buf, pose, (float) a0.x, (float) a0.y, (float) a0.z, argb);
        GlowRender.vertex(buf, pose, (float) a1.x, (float) a1.y, (float) a1.z, argb);
        GlowRender.vertex(buf, pose, (float) b1.x, (float) b1.y, (float) b1.z, argb);
        GlowRender.vertex(buf, pose, (float) b0.x, (float) b0.y, (float) b0.z, argb);
    }
}
