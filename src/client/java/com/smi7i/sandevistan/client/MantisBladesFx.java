package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smi7i.sandevistan.MantisBladesServer;
import com.smi7i.sandevistan.MantisVariant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Кастомные 3D-частицы и росчерки вдоль режущей кромки и дуги взмахов Клинков Богомола
 * (в стиле HitBurst / LeeroyDashRenderer через GlowRender.type(), с поддержкой слоумо и Iris):
 * - THERMAL: поднимающиеся оранжево-красные искры + лёгкий дымок от горячего лезвия и огненная дуга взмаха;
 * - ELECTRIC: ломаные сине-голубые электрические микродуги вдоль кромки + неоновый росчерк;
 * - PHYSICAL: серебристо-белый воздушный росчерк (slash-trail) при каждом взмахе и рывке Lunge.
 */
public final class MantisBladesFx {
    private static final float SLOW_AGE = 0.35F;
    private static final int MAX_SPARKS = 180;
    private static final int MAX_ARCS = 60;
    private static final int MAX_SLASHES = 24;

    private static final class Spark {
        Vec3 pos, prevPos, vel;
        float age, prevAge, life, size;
        int color;
        float gravity;
    }

    private static final class MicroArc {
        Vec3[] pts;
        float age, prevAge, life, width;
        int color;
    }

    private static final class SlashArc {
        Vec3 origin;
        Vec3 right;   // базис плоскости диагонального взмаха
        Vec3 forward;
        Vec3 up;
        float radius, width;
        float startAngle, endAngle;
        float age, prevAge, life;
        int coreColor, edgeColor;
    }

    private static final List<Spark> SPARKS = new ArrayList<>();
    private static final List<MicroArc> ARCS = new ArrayList<>();
    private static final List<SlashArc> SLASHES = new ArrayList<>();
    private static final Random R = new Random();

    private MantisBladesFx() {}

    public static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> clear());
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (!IrisCompat.shadersActive() || !hasAny()) return;
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            submit(context.submitNodeCollector(), context.levelState().cameraRenderState, partial);
        });
    }

    public static void clear() {
        SPARKS.clear();
        ARCS.clear();
        SLASHES.clear();
    }

    public static boolean hasAny() {
        return !SPARKS.isEmpty() || !ARCS.isEmpty() || !SLASHES.isEmpty();
    }

    /** Спавн диагонального росчерка (slash-trail) при каждом взмахе и рывке Lunge. */
    public static void spawnSlashTrail(Player player, MantisVariant variant, boolean rightHand, boolean lunge) {
        if (SLASHES.size() >= MAX_SLASHES) SLASHES.remove(0);

        Vec3 look = player.getLookAngle().normalize();
        Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
        Vec3 rightVec = look.cross(worldUp);
        if (rightVec.lengthSqr() < 1.0E-4) rightVec = new Vec3(1.0, 0.0, 0.0);
        else rightVec = rightVec.normalize();
        Vec3 upVec = rightVec.cross(look).normalize();

        // Наклоняем плоскость взмаха по диагонали (~34° для правого/левого клинка)
        float tilt = (rightHand ? 0.58F : -0.58F) + (R.nextFloat() - 0.5F) * 0.14F;
        float c = Mth.cos(tilt), s = Mth.sin(tilt);
        Vec3 diagRight = rightVec.scale(c).add(upVec.scale(s)).normalize();
        Vec3 diagUp = rightVec.scale(-s).add(upVec.scale(c)).normalize();

        SlashArc slash = new SlashArc();
        slash.origin = player.getEyePosition().add(look.scale(lunge ? 0.55 : 0.35)).add(0.0, -0.18, 0.0);
        slash.forward = look;
        slash.right = diagRight;
        slash.up = diagUp;
        slash.radius = lunge ? 2.15F : 1.55F;
        slash.width = lunge ? 0.34F : 0.22F;
        slash.startAngle = rightHand ? 1.08F : -1.08F;
        slash.endAngle = rightHand ? -1.08F : 1.08F;
        slash.life = lunge ? 9.0F : 6.5F;

        switch (variant) {
            case PHYSICAL -> {
                slash.coreColor = 0xFFFFFF;
                slash.edgeColor = 0xB6D2EE;
            }
            case THERMAL -> {
                slash.coreColor = 0xFFF2A8;
                slash.edgeColor = 0xFF4C0A;
            }
            case ELECTRIC -> {
                slash.coreColor = 0xE6FFFF;
                slash.edgeColor = 0x18A4FF;
            }
        }
        SLASHES.add(slash);

        // Вспомогательные частицы вдоль дуги взмаха
        int sparkCount = lunge ? 10 : 5;
        for (int i = 0; i < sparkCount; i++) {
            float t = i / (float) Math.max(1, sparkCount - 1);
            float ang = Mth.lerp(t, slash.startAngle, slash.endAngle);
            Vec3 p = slash.origin
                    .add(slash.forward.scale(Mth.cos(ang) * slash.radius))
                    .add(slash.right.scale(Mth.sin(ang) * slash.radius));
            Vec3 vel = slash.forward.scale(0.06 + R.nextDouble() * 0.08)
                    .add((R.nextDouble() - 0.5) * 0.08, 0.02 + R.nextDouble() * 0.05, (R.nextDouble() - 0.5) * 0.08);
            int col = variant == MantisVariant.THERMAL ? (R.nextBoolean() ? 0xFF6A14 : 0xFFE680)
                    : variant == MantisVariant.ELECTRIC ? (R.nextBoolean() ? 0x2AE8FF : 0xC8FFFF)
                    : 0xEBF4FF;
            addSpark(p, vel, col, 0.045F, 8.0F + R.nextFloat() * 5.0F, variant == MantisVariant.THERMAL ? -0.008F : 0.004F);
        }

        if (variant == MantisVariant.ELECTRIC) {
            Vec3 a = slash.origin.add(slash.forward.scale(slash.radius * 0.9)).add(slash.right.scale(slash.radius * 0.65));
            Vec3 b = slash.origin.add(slash.forward.scale(slash.radius * 0.9)).add(slash.right.scale(-slash.radius * 0.65));
            addMicroArc(a, b, 0x60EEFF, 0.032F, 5.5F);
        }
    }

    /** Вспышка искр в точке X-скрещивания клинков перед игроком при активации. */
    public static void spawnCrossSparks(LocalPlayer player, MantisVariant variant) {
        Vec3 look = player.getLookAngle().normalize();
        Vec3 pt = player.getEyePosition().add(look.scale(0.95)).add(0.0, -0.12, 0.0);
        int count = 10;
        for (int i = 0; i < count; i++) {
            Vec3 vel = new Vec3((R.nextDouble() - 0.5) * 0.14, 0.02 + R.nextDouble() * 0.08, (R.nextDouble() - 0.5) * 0.14);
            int col = variant == MantisVariant.THERMAL ? (R.nextBoolean() ? 0xFF7018 : 0xFFF29A)
                    : variant == MantisVariant.ELECTRIC ? (R.nextBoolean() ? 0x28D8FF : 0xE6FFFF)
                    : 0xFFFFFF;
            addSpark(pt, vel, col, 0.040F, 9.0F + R.nextFloat() * 4.0F, 0.008F);
        }
        if (variant == MantisVariant.ELECTRIC) {
            Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
            if (right.lengthSqr() > 1.0E-4) right = right.normalize();
            addMicroArc(pt.add(right.scale(-0.35)), pt.add(right.scale(0.35)), 0x80F4FF, 0.026F, 6.0F);
        }
    }

    /** Обновление всех кастомных частиц и генерация фоновых эффектов вдоль активных лезвий. */
    public static void tick(Minecraft mc) {
        if (mc.isPaused() || mc.level == null) return;
        float speed = SlowMotionClient.isSlowMotion() ? SLOW_AGE : 1.0F;

        for (Iterator<Spark> it = SPARKS.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.prevAge = s.age;
            s.age += speed;
            s.prevPos = s.pos;
            s.pos = s.pos.add(s.vel.scale(speed));
            s.vel = s.vel.scale(Math.pow(0.90, speed)).add(0.0, -s.gravity * speed, 0.0);
            if (s.age >= s.life) it.remove();
        }
        for (Iterator<MicroArc> it = ARCS.iterator(); it.hasNext(); ) {
            MicroArc a = it.next();
            a.prevAge = a.age;
            a.age += speed;
            if (a.age >= a.life) it.remove();
        }
        for (Iterator<SlashArc> it = SLASHES.iterator(); it.hasNext(); ) {
            SlashArc sl = it.next();
            sl.prevAge = sl.age;
            sl.age += speed;
            if (sl.age >= sl.life) it.remove();
        }

        // Спавним фоновые эффекты вдоль развёрнутых лезвий (термические искры/дымок, электрические микродуги)
        for (Player p : mc.level.players()) {
            if (!MantisBladesServer.isDeployed(p) || p.isInvisible()) continue;
            MantisVariant variant = MantisBladesServer.getVariant(p);
            if (variant == null || variant == MantisVariant.PHYSICAL) continue;

            boolean localFp = p == mc.player && mc.options.getCameraType().isFirstPerson();

            spawnAmbientBladeEdge(mc, p, variant, localFp, true);
            spawnAmbientBladeEdge(mc, p, variant, localFp, false);
        }
    }

    private static void spawnAmbientBladeEdge(Minecraft mc, Player p, MantisVariant variant,
                                              boolean firstPerson, boolean rightArm) {
        Vec3 edgeStart;
        Vec3 edgeEnd;
        if (firstPerson) {
            Vec3 look = p.getLookAngle().normalize();
            Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
            if (right.lengthSqr() < 1.0E-4) right = new Vec3(1.0, 0.0, 0.0);
            else right = right.normalize();
            Vec3 up = right.cross(look).normalize();
            double s = rightArm ? 1.0 : -1.0;
            Vec3 eye = p.getEyePosition();
            edgeStart = eye.add(look.scale(0.55)).add(right.scale(s * 0.42)).add(up.scale(-0.26));
            edgeEnd = eye.add(look.scale(1.18)).add(right.scale(s * 0.24)).add(up.scale(-0.10));
        } else {
            float bodyRad = p.yBodyRot * Mth.DEG_TO_RAD;
            Vec3 right = new Vec3(-Math.cos(bodyRad), 0.0, -Math.sin(bodyRad));
            Vec3 fwd = new Vec3(-Math.sin(bodyRad), 0.0, Math.cos(bodyRad));
            double s = rightArm ? 1.0 : -1.0;
            Vec3 base = p.position().add(right.scale(s * 0.44)).add(fwd.scale(0.08));
            edgeStart = base.add(0.0, 0.92, 0.0);
            edgeEnd = base.add(0.0, 0.30, 0.0);
        }

        if (variant == MantisVariant.THERMAL) {
            if (R.nextFloat() < 0.42F) {
                double t = R.nextDouble();
                Vec3 pt = edgeStart.lerp(edgeEnd, t);
                Vec3 vel = new Vec3((R.nextDouble() - 0.5) * 0.018, 0.025 + R.nextDouble() * 0.022, (R.nextDouble() - 0.5) * 0.018);
                int col = R.nextFloat() < 0.35F ? 0xFFF096 : (R.nextBoolean() ? 0xFF6A10 : 0xFF3408);
                addSpark(pt, vel, col, 0.026F + R.nextFloat() * 0.014F, 10.0F + R.nextFloat() * 6.0F, -0.002F);
            }
            if (R.nextFloat() < 0.16F) {
                Vec3 pt = edgeStart.lerp(edgeEnd, R.nextDouble());
                mc.level.addParticle(ParticleTypes.SMOKE, pt.x, pt.y, pt.z, 0.0, 0.018, 0.0);
            }
        } else if (variant == MantisVariant.ELECTRIC) {
            if (R.nextFloat() < 0.36F) {
                double t0 = R.nextDouble() * 0.65;
                double t1 = Math.min(1.0, t0 + 0.25 + R.nextDouble() * 0.25);
                addMicroArc(edgeStart.lerp(edgeEnd, t0), edgeStart.lerp(edgeEnd, t1),
                        R.nextBoolean() ? 0x30E4FF : 0xB8F8FF, 0.018F, 3.0F + R.nextFloat() * 2.0F);
            }
            if (R.nextFloat() < 0.25F) {
                Vec3 pt = edgeStart.lerp(edgeEnd, R.nextDouble());
                Vec3 vel = new Vec3((R.nextDouble() - 0.5) * 0.04, (R.nextDouble() - 0.5) * 0.04, (R.nextDouble() - 0.5) * 0.04);
                addSpark(pt, vel, 0x70F2FF, 0.022F, 5.0F + R.nextFloat() * 3.0F, 0.0F);
            }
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

    private static void addMicroArc(Vec3 a, Vec3 b, int color, float width, float life) {
        if (ARCS.size() >= MAX_ARCS) ARCS.remove(0);
        MicroArc arc = new MicroArc();
        arc.pts = new Vec3[5];
        arc.pts[0] = a;
        arc.pts[4] = b;
        for (int i = 1; i <= 3; i++) {
            Vec3 mid = a.lerp(b, i / 4.0);
            arc.pts[i] = mid.add((R.nextDouble() - 0.5) * 0.09, (R.nextDouble() - 0.5) * 0.09, (R.nextDouble() - 0.5) * 0.09);
        }
        arc.color = color;
        arc.width = width;
        arc.life = life;
        ARCS.add(arc);
    }

    /** Отрисовка всех кастомных эффектов Клинков Богомола (вызывается из SandevistanWorldPass и Iris fallback). */
    public static void submit(SubmitNodeCollector collector, CameraRenderState camera, float partial) {
        if (!hasAny()) return;
        Vec3 cam = camera.pos;
        PoseStack pose = new PoseStack();
        pose.translate(-cam.x, -cam.y, -cam.z);

        collector.submitCustomGeometry(pose, GlowRender.type(), (pp, buffer) -> {
            // 1. Светящиеся искры вдоль лезвий и взмахов (биллборды на камеру)
            for (Spark s : SPARKS) {
                float age = Mth.lerp(partial, s.prevAge, s.age);
                float t = Mth.clamp(age / s.life, 0.0F, 1.0F);
                float alpha = (1.0F - t) * (1.0F - t) * 0.92F;
                if (alpha <= 0.02F) continue;
                Vec3 p = s.prevPos.lerp(s.pos, partial);
                float sz = s.size * (1.0F - 0.45F * t);
                drawBillboardQuad(pp, buffer, p, cam, sz, HoloUi.argb(alpha, s.color));
            }

            // 2. Электрические микродуги вдоль кромки
            for (MicroArc arc : ARCS) {
                float age = Mth.lerp(partial, arc.prevAge, arc.age);
                float t = Mth.clamp(age / arc.life, 0.0F, 1.0F);
                float alpha = (1.0F - t) * 0.95F;
                if (alpha <= 0.02F) continue;
                int col = HoloUi.argb(alpha, arc.color);
                for (int i = 0; i < arc.pts.length - 1; i++) {
                    drawBeamSegment(pp, buffer, arc.pts[i], arc.pts[i + 1], cam, arc.width * (1.0F - 0.3F * t), col);
                }
            }

            // 3. Диагональные дуги взмахов (slash-trails)
            for (SlashArc sl : SLASHES) {
                drawSlashRibbon(pp, buffer, sl, partial);
            }
        });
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

    private static void drawSlashRibbon(PoseStack.Pose pose, VertexConsumer buf, SlashArc sl, float partial) {
        float age = Mth.lerp(partial, sl.prevAge, sl.age);
        float t = Mth.clamp(age / sl.life, 0.0F, 1.0F);
        float headT = Mth.clamp(t * 2.4F, 0.0F, 1.0F);
        float tailT = Mth.clamp((t - 0.18F) * 1.35F, 0.0F, 1.0F);
        if (headT <= tailT + 0.02F) return;

        float fade = (1.0F - t) * (1.0F - t);
        int segs = 14;
        for (int i = 0; i < segs; i++) {
            float u0 = Mth.lerp(i / (float) segs, tailT, headT);
            float u1 = Mth.lerp((i + 1) / (float) segs, tailT, headT);

            float ang0 = Mth.lerp(u0, sl.startAngle, sl.endAngle);
            float ang1 = Mth.lerp(u1, sl.startAngle, sl.endAngle);

            float prof0 = Mth.sin(Mth.clamp((u0 - tailT) / Math.max(0.01F, headT - tailT), 0.0F, 1.0F) * Mth.PI);
            float prof1 = Mth.sin(Mth.clamp((u1 - tailT) / Math.max(0.01F, headT - tailT), 0.0F, 1.0F) * Mth.PI);

            Vec3 radial0 = sl.forward.scale(Mth.cos(ang0)).add(sl.right.scale(Mth.sin(ang0)));
            Vec3 radial1 = sl.forward.scale(Mth.cos(ang1)).add(sl.right.scale(Mth.sin(ang1)));

            float outerR = sl.radius;
            float innerR0 = Math.max(0.25F, outerR - sl.width * (0.35F + 0.65F * prof0));
            float innerR1 = Math.max(0.25F, outerR - sl.width * (0.35F + 0.65F * prof1));

            Vec3 o0 = sl.origin.add(radial0.scale(outerR));
            Vec3 o1 = sl.origin.add(radial1.scale(outerR));
            Vec3 i0 = sl.origin.add(radial0.scale(innerR0));
            Vec3 i1 = sl.origin.add(radial1.scale(innerR1));

            int cOuter0 = HoloUi.argb(0.88F * fade * prof0, sl.coreColor);
            int cOuter1 = HoloUi.argb(0.88F * fade * prof1, sl.coreColor);
            int cInner0 = HoloUi.argb(0.08F * fade * prof0, sl.edgeColor);
            int cInner1 = HoloUi.argb(0.08F * fade * prof1, sl.edgeColor);

            // Двусторонняя лента, чтобы дуга взмаха была видна с любого угла камеры
            GlowRender.vertex(buf, pose, (float) i0.x, (float) i0.y, (float) i0.z, cInner0);
            GlowRender.vertex(buf, pose, (float) o0.x, (float) o0.y, (float) o0.z, cOuter0);
            GlowRender.vertex(buf, pose, (float) o1.x, (float) o1.y, (float) o1.z, cOuter1);
            GlowRender.vertex(buf, pose, (float) i1.x, (float) i1.y, (float) i1.z, cInner1);

            GlowRender.vertex(buf, pose, (float) i1.x, (float) i1.y, (float) i1.z, cInner1);
            GlowRender.vertex(buf, pose, (float) o1.x, (float) o1.y, (float) o1.z, cOuter1);
            GlowRender.vertex(buf, pose, (float) o0.x, (float) o0.y, (float) o0.z, cOuter0);
            GlowRender.vertex(buf, pose, (float) i0.x, (float) i0.y, (float) i0.z, cInner0);
        }
    }
}
