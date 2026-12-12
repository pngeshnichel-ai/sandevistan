package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smi7i.sandevistan.MonowireServer;
import com.smi7i.sandevistan.MonowireVariant;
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
 * 3D-эффекты мировых дуговых и круговых взмахов Моноструны (Monowire):
 * - Длинный светящийся энергетический шлейф-хлыст на 5.0 блоков (ЛКМ) или круговой взмах 270° на 6.2 блока (ПКМ);
 * - Отрисовывается через GlowRender.eyes() (RenderTypes.eyes + FULL_BRIGHT) для сохранения сочного цвета варианта;
 * - Яркость, длина шлейфа и плотность искр масштабируются от заряда струны (0..100%).
 */
public final class MonowireFx {
    private static final float SLOW_AGE = 0.35F;
    private static final int MAX_WHIPS = 20;
    private static final int MAX_SPARKS = 180;
    private static final int MAX_ARCS = 48;

    private static final class WhipTrail {
        Vec3 origin;
        Vec3 forward;
        Vec3 right;
        Vec3 up;
        float radius;
        float ribbonWidth;
        float startAngle;
        float endAngle;
        float chargeRatio;
        float age, prevAge, life;
        int coreColor;
        int glowColor;
        boolean heavy;
    }

    private static final class Spark {
        Vec3 pos, prevPos, vel;
        float age, prevAge, life, size;
        int color;
        float gravity;
    }

    private static final class ElectricArc {
        Vec3[] pts;
        float age, prevAge, life, width;
        int color;
    }

    private static final List<WhipTrail> WHIPS = new ArrayList<>();
    private static final List<Spark> SPARKS = new ArrayList<>();
    private static final List<ElectricArc> ARCS = new ArrayList<>();
    private static final Random R = new Random();

    private MonowireFx() {}

    public static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> clear());
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (!IrisCompat.shadersActive() || !hasAny()) return;
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            submit(context.submitNodeCollector(), context.levelState().cameraRenderState, partial);
        });
    }

    public static void clear() {
        WHIPS.clear();
        SPARKS.clear();
        ARCS.clear();
    }

    public static boolean hasAny() {
        return !WHIPS.isEmpty() || !SPARKS.isEmpty() || !ARCS.isEmpty();
    }

    /** Спавн длинного светящегося шлейфа хлыста Моноструны по пакету с сервера. */
    public static void spawnWhipArc(MonowireVariant variant, boolean heavy, boolean swingRight,
                                    float chargeRatio, double x, double y, double z, float yawDeg, float pitchDeg) {
        if (WHIPS.size() >= MAX_WHIPS) WHIPS.remove(0);

        float yawRad = yawDeg * Mth.DEG_TO_RAD;
        float pitchRad = Mth.clamp(pitchDeg, -55.0F, 55.0F) * Mth.DEG_TO_RAD;
        // Для кругового ПКМ-взмаха плоскость почти горизонтальная, для ЛКМ — слегка диагональная по направлению взгляда
        Vec3 forward = heavy
                ? new Vec3(-Mth.sin(yawRad), 0.0, Mth.cos(yawRad)).normalize()
                : new Vec3(-Mth.sin(yawRad) * Mth.cos(pitchRad), -Mth.sin(pitchRad), Mth.cos(yawRad) * Mth.cos(pitchRad)).normalize();

        Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
        Vec3 baseRight = forward.cross(worldUp);
        if (baseRight.lengthSqr() < 1.0E-4) baseRight = new Vec3(1.0, 0.0, 0.0);
        else baseRight = baseRight.normalize();
        Vec3 baseUp = baseRight.cross(forward).normalize();

        float tilt = heavy ? 0.06F : ((swingRight ? 0.24F : -0.24F) + (R.nextFloat() - 0.5F) * 0.08F);
        float ct = Mth.cos(tilt);
        float st = Mth.sin(tilt);
        Vec3 right = baseRight.scale(ct).add(baseUp.scale(st)).normalize();
        Vec3 up = baseRight.scale(-st).add(baseUp.scale(ct)).normalize();

        WhipTrail w = new WhipTrail();
        w.origin = new Vec3(x, y, z);
        w.forward = forward;
        w.right = right;
        w.up = up;
        w.chargeRatio = Mth.clamp(chargeRatio, 0.0F, 1.0F);
        w.heavy = heavy;
        w.radius = (float) (heavy ? MonowireServer.HEAVY_RANGE : MonowireServer.NORMAL_RANGE) * (0.86F + 0.14F * w.chargeRatio);
        w.ribbonWidth = (heavy ? 0.42F : 0.26F) * (0.75F + 0.45F * w.chargeRatio);
        if (heavy) {
            w.startAngle = 2.35F;
            w.endAngle = -2.35F;
            w.life = 11.5F + 2.5F * w.chargeRatio;
        } else {
            w.startAngle = swingRight ? 1.18F : -1.18F;
            w.endAngle = swingRight ? -1.18F : 1.18F;
            w.life = 7.5F + 3.0F * w.chargeRatio;
        }
        w.coreColor = variant.wireCoreColor;
        w.glowColor = variant.wireGlowColor;
        WHIPS.add(w);

        // Искры и дуги вдоль всей траектории рассечения Моноструной
        int sparkCount = Math.round((heavy ? 26 : 12) * (0.65F + 0.65F * w.chargeRatio));
        for (int i = 0; i < sparkCount; i++) {
            float u = i / (float) Math.max(1, sparkCount - 1);
            float ang = Mth.lerp(u, w.startAngle, w.endAngle);
            float r = w.radius * (0.72F + 0.28F * R.nextFloat());
            Vec3 radial = w.forward.scale(Mth.cos(ang)).add(w.right.scale(Mth.sin(ang)));
            Vec3 pos = w.origin.add(radial.scale(r)).add(w.up.scale((R.nextDouble() - 0.5) * 0.22));
            Vec3 vel = radial.scale(0.06 + R.nextDouble() * 0.09)
                    .add((R.nextDouble() - 0.5) * 0.07, 0.03 + R.nextDouble() * 0.06, (R.nextDouble() - 0.5) * 0.07);
            int col = R.nextFloat() < 0.42F ? variant.wireCoreColor : variant.wireGlowColor;
            float grav = variant == MonowireVariant.THERMAL ? -0.005F : 0.007F;
            addSpark(pos, vel, col, 0.038F + 0.022F * w.chargeRatio, 9.0F + R.nextFloat() * 7.0F, grav);
        }

        if (variant == MonowireVariant.ELECTRIC) {
            int arcs = heavy ? 6 : 3;
            for (int i = 0; i < arcs; i++) {
                float u0 = i / (float) arcs;
                float u1 = Math.min(1.0F, u0 + 0.24F);
                float a0 = Mth.lerp(u0, w.startAngle, w.endAngle);
                float a1 = Mth.lerp(u1, w.startAngle, w.endAngle);
                Vec3 p0 = w.origin.add(w.forward.scale(Mth.cos(a0) * w.radius)).add(w.right.scale(Mth.sin(a0) * w.radius));
                Vec3 p1 = w.origin.add(w.forward.scale(Mth.cos(a1) * w.radius)).add(w.right.scale(Mth.sin(a1) * w.radius));
                addArc(p0, p1, R.nextBoolean() ? 0x38E4FF : 0xD8FFFF, 0.030F, 6.0F + R.nextFloat() * 3.0F);
            }
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.isPaused() || mc.level == null) return;
        float speed = SlowMotionClient.isSlowMotion() ? SLOW_AGE : 1.0F;

        for (Iterator<WhipTrail> it = WHIPS.iterator(); it.hasNext(); ) {
            WhipTrail w = it.next();
            w.prevAge = w.age;
            w.age += speed;
            if (w.age >= w.life) it.remove();
        }
        for (Iterator<Spark> it = SPARKS.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.prevAge = s.age;
            s.age += speed;
            s.prevPos = s.pos;
            s.pos = s.pos.add(s.vel.scale(speed));
            s.vel = s.vel.scale(Math.pow(0.90, speed)).add(0.0, -s.gravity * speed, 0.0);
            if (s.age >= s.life) it.remove();
        }
        for (Iterator<ElectricArc> it = ARCS.iterator(); it.hasNext(); ) {
            ElectricArc a = it.next();
            a.prevAge = a.age;
            a.age += speed;
            if (a.age >= a.life) it.remove();
        }
    }

    private static void addSpark(Vec3 pos, Vec3 vel, int color, float size, float life, float gravity) {
        if (SPARKS.size() >= MAX_SPARKS) SPARKS.remove(0);
        Spark s = new Spark();
        s.pos = s.prevPos = pos;
        s.vel = vel;
        s.color = color;
        s.size = size;
        s.life = life;
        s.gravity = gravity;
        SPARKS.add(s);
    }

    private static void addArc(Vec3 a, Vec3 b, int color, float width, float life) {
        if (ARCS.size() >= MAX_ARCS) ARCS.remove(0);
        ElectricArc arc = new ElectricArc();
        arc.pts = new Vec3[6];
        arc.pts[0] = a;
        arc.pts[5] = b;
        for (int i = 1; i <= 4; i++) {
            Vec3 mid = a.lerp(b, i / 5.0);
            arc.pts[i] = mid.add((R.nextDouble() - 0.5) * 0.24, (R.nextDouble() - 0.5) * 0.20, (R.nextDouble() - 0.5) * 0.24);
        }
        arc.color = color;
        arc.width = width;
        arc.life = life;
        ARCS.add(arc);
    }

    public static void submit(SubmitNodeCollector collector, CameraRenderState camera, float partial) {
        if (!hasAny()) return;
        Vec3 cam = camera.pos;
        PoseStack pose = new PoseStack();
        pose.translate(-cam.x, -cam.y, -cam.z);

        collector.submitCustomGeometry(pose, GlowRender.eyes(), (pp, buffer) -> {
            for (WhipTrail w : WHIPS) {
                drawWhipRibbon(pp, buffer, w, cam, partial);
            }
            for (Spark s : SPARKS) {
                float age = Mth.lerp(partial, s.prevAge, s.age);
                float t = Mth.clamp(age / s.life, 0.0F, 1.0F);
                float alpha = (1.0F - t) * (1.0F - t) * 0.95F;
                if (alpha <= 0.02F) continue;
                Vec3 p = s.prevPos.lerp(s.pos, partial);
                float sz = s.size * (1.0F - 0.45F * t);
                drawBillboardQuad(pp, buffer, p, cam, sz, HoloUi.argb(alpha, s.color));
            }
            for (ElectricArc arc : ARCS) {
                float age = Mth.lerp(partial, arc.prevAge, arc.age);
                float t = Mth.clamp(age / arc.life, 0.0F, 1.0F);
                float alpha = (1.0F - t) * 0.95F;
                if (alpha <= 0.02F) continue;
                int col = HoloUi.argb(alpha, arc.color);
                for (int i = 0; i < arc.pts.length - 1; i++) {
                    drawBeamSegment(pp, buffer, arc.pts[i], arc.pts[i + 1], cam, arc.width * (1.0F - 0.35F * t), col);
                }
            }
        });
    }

    private static void drawWhipRibbon(PoseStack.Pose pose, VertexConsumer buf, WhipTrail w, Vec3 cam, float partial) {
        float age = Mth.lerp(partial, w.prevAge, w.age);
        float t = Mth.clamp(age / w.life, 0.0F, 1.0F);
        float headT = Mth.clamp(t * (w.heavy ? 2.15F : 2.85F), 0.0F, 1.0F);
        float tailLag = 0.14F + 0.16F * w.chargeRatio; // на высоком заряде шлейф длиннее
        float tailT = Mth.clamp((t - tailLag) * 1.32F, 0.0F, 1.0F);
        if (headT <= tailT + 0.015F) return;

        float fade = (1.0F - t) * (1.0F - t * 0.55F);
        int segs = w.heavy ? 28 : 18;
        float span = Math.max(0.01F, headT - tailT);

        Vec3 prevOuter = null;
        for (int i = 0; i < segs; i++) {
            float u0 = Mth.lerp(i / (float) segs, tailT, headT);
            float u1 = Mth.lerp((i + 1) / (float) segs, tailT, headT);

            float ang0 = Mth.lerp(u0, w.startAngle, w.endAngle);
            float ang1 = Mth.lerp(u1, w.startAngle, w.endAngle);

            // Лёгкая «хлыстовая» волна радиуса: кончик струны хлещет чуть дальше на пике дуги
            float p0 = Mth.sin(Mth.clamp((u0 - tailT) / span, 0.0F, 1.0F) * Mth.PI);
            float p1 = Mth.sin(Mth.clamp((u1 - tailT) / span, 0.0F, 1.0F) * Mth.PI);

            float r0 = w.radius * (0.86F + 0.14F * Mth.sin(u0 * Mth.PI));
            float r1 = w.radius * (0.86F + 0.14F * Mth.sin(u1 * Mth.PI));

            Vec3 rad0 = w.forward.scale(Mth.cos(ang0)).add(w.right.scale(Mth.sin(ang0)));
            Vec3 rad1 = w.forward.scale(Mth.cos(ang1)).add(w.right.scale(Mth.sin(ang1)));

            Vec3 o0 = w.origin.add(rad0.scale(r0));
            Vec3 o1 = w.origin.add(rad1.scale(r1));

            // 1) Широкий полупрозрачный энергетический шлейф (glow-лента)
            float innerR0 = Math.max(0.35F, r0 - w.ribbonWidth * (0.4F + 0.75F * p0));
            float innerR1 = Math.max(0.35F, r1 - w.ribbonWidth * (0.4F + 0.75F * p1));
            Vec3 i0 = w.origin.add(rad0.scale(innerR0));
            Vec3 i1 = w.origin.add(rad1.scale(innerR1));

            int cOuter0 = HoloUi.argb(0.86F * fade * p0, w.glowColor);
            int cOuter1 = HoloUi.argb(0.86F * fade * p1, w.glowColor);
            int cInner0 = HoloUi.argb(0.06F * fade * p0, w.glowColor);
            int cInner1 = HoloUi.argb(0.06F * fade * p1, w.glowColor);

            emitDoubleQuad(buf, pose, i0, o0, o1, i1, cInner0, cOuter0, cOuter1, cInner1);

            // 2) Бритвенно-тонкая раскалённая жила самой Моноструны вдоль внешней кромки дуги
            int coreCol = HoloUi.argb(0.98F * fade * Math.max(p0, p1), w.coreColor);
            drawBeamSegment(pose, buf, o0, o1, cam, 0.022F + 0.014F * w.chargeRatio, coreCol);

            // 3) Струна, натянутая от кисти игрока к бегущему кончику хлыста (на переднем фронте удара)
            if (i == segs - 1 && t < 0.55F) {
                float whipAlpha = (1.0F - t / 0.55F) * 0.92F;
                Vec3 midSag = w.origin.lerp(o1, 0.5).add(w.right.scale(w.heavy ? 0.18 : (w.startAngle > 0 ? 0.28 : -0.28)));
                int wireCol = HoloUi.argb(whipAlpha, w.coreColor);
                int haloCol = HoloUi.argb(whipAlpha * 0.45F, w.glowColor);
                drawBeamSegment(pose, buf, w.origin, midSag, cam, 0.016F, wireCol);
                drawBeamSegment(pose, buf, midSag, o1, cam, 0.016F, wireCol);
                drawBeamSegment(pose, buf, w.origin, midSag, cam, 0.036F, haloCol);
                drawBeamSegment(pose, buf, midSag, o1, cam, 0.036F, haloCol);
            }
            prevOuter = o1;
        }
        if (prevOuter == null) return;
    }

    private static void emitDoubleQuad(VertexConsumer buf, PoseStack.Pose pose,
                                       Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                       int ca, int cb, int cc, int cd) {
        GlowRender.vertex(buf, pose, (float) a.x, (float) a.y, (float) a.z, ca);
        GlowRender.vertex(buf, pose, (float) b.x, (float) b.y, (float) b.z, cb);
        GlowRender.vertex(buf, pose, (float) c.x, (float) c.y, (float) c.z, cc);
        GlowRender.vertex(buf, pose, (float) d.x, (float) d.y, (float) d.z, cd);

        GlowRender.vertex(buf, pose, (float) d.x, (float) d.y, (float) d.z, cd);
        GlowRender.vertex(buf, pose, (float) c.x, (float) c.y, (float) c.z, cc);
        GlowRender.vertex(buf, pose, (float) b.x, (float) b.y, (float) b.z, cb);
        GlowRender.vertex(buf, pose, (float) a.x, (float) a.y, (float) a.z, ca);
    }

    private static void drawBillboardQuad(PoseStack.Pose pose, VertexConsumer buf, Vec3 pos, Vec3 cam, float r, int argb) {
        Vec3 toCam = cam.subtract(pos);
        if (toCam.lengthSqr() < 1.0E-5) return;
        toCam = toCam.normalize();
        Vec3 right = toCam.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0E-4) right = new Vec3(1.0, 0.0, 0.0);
        else right = right.normalize();
        Vec3 up = right.cross(toCam).normalize();

        Vec3 rx = right.scale(r), uy = up.scale(r);
        Vec3 p0 = pos.subtract(rx).subtract(uy);
        Vec3 p1 = pos.add(rx).subtract(uy);
        Vec3 p2 = pos.add(rx).add(uy);
        Vec3 p3 = pos.subtract(rx).add(uy);

        GlowRender.vertex(buf, pose, (float) p0.x, (float) p0.y, (float) p0.z, argb);
        GlowRender.vertex(buf, pose, (float) p1.x, (float) p1.y, (float) p1.z, argb);
        GlowRender.vertex(buf, pose, (float) p2.x, (float) p2.y, (float) p2.z, argb);
        GlowRender.vertex(buf, pose, (float) p3.x, (float) p3.y, (float) p3.z, argb);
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
