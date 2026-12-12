package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smi7i.sandevistan.GorillaArmsServer;
import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.ModAttachments;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Кастомные 3D-эффекты Рук гориллы через GlowRender.type() (совместимы с фильтром Сандевистана и Iris):
 * - Расходящаяся ударная волна Power Slam (двойное кольцо + вспышка) в цвете вариации;
 * - Стихийные ударные искры и осколки;
 * - Цепные электрические молнии между целями при Power Slam Электрических рук гориллы.
 */
public final class GorillaArmsFx {
    private static final float SLOW_AGE = 0.35F;
    private static final int RING_SEGMENTS = 36;

    private static final class Shockwave {
        Vec3 pos;
        float age, prevAge, life, maxRadius;
        int outerColor, innerColor;
    }

    private static final class ChainBolt {
        Vec3[] pts;
        float age, prevAge, life, width;
        int color;
    }

    private static final class ImpactSpark {
        Vec3 pos, prevPos, vel;
        float age, prevAge, life, size;
        int color;
    }

    private static final List<Shockwave> WAVES = new ArrayList<>();
    private static final List<ChainBolt> BOLTS = new ArrayList<>();
    private static final List<ImpactSpark> SPARKS = new ArrayList<>();
    private static final Random R = new Random();

    private GorillaArmsFx() {}

    public static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> clear());
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (!IrisCompat.shadersActive() || !hasAny()) return;
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            submit(context.submitNodeCollector(), context.levelState().cameraRenderState, partial);
        });
    }

    public static void clear() {
        WAVES.clear();
        BOLTS.clear();
        SPARKS.clear();
    }

    public static boolean hasAny() {
        return !WAVES.isEmpty() || !BOLTS.isEmpty() || !SPARKS.isEmpty();
    }

    /** Спавн ударной волны Power Slam, стихийных искр и цепных молний по пакету сервера. */
    public static void spawnPowerSlam(Vec3 center, GorillaVariant variant, List<Integer> chainEntityIds) {
        int outer = switch (variant) {
            case PHYSICAL -> 0xDCE8F6;
            case THERMAL -> 0xFF520A;
            case ELECTRIC -> 0x22C8FF;
        };
        int inner = switch (variant) {
            case PHYSICAL -> 0xFFFFFF;
            case THERMAL -> 0xFFF296;
            case ELECTRIC -> 0xDCFFFF;
        };

        // Двойная концентрическая ударная волна
        for (int i = 0; i < 2; i++) {
            Shockwave w = new Shockwave();
            w.pos = center.add(0.0, 0.12 + i * 0.18, 0.0);
            w.maxRadius = 4.6F - i * 1.1F;
            w.life = 13.0F + i * 4.0F;
            w.age = w.prevAge = -i * 1.5F;
            w.outerColor = outer;
            w.innerColor = inner;
            WAVES.add(w);
        }

        // Разлетающиеся искры
        for (int i = 0; i < 22; i++) {
            double ang = R.nextDouble() * Math.PI * 2.0;
            double spd = 0.20 + R.nextDouble() * 0.34;
            ImpactSpark sp = new ImpactSpark();
            sp.pos = sp.prevPos = center.add(0.0, 0.25, 0.0);
            sp.vel = new Vec3(Math.cos(ang) * spd, 0.14 + R.nextDouble() * 0.22, Math.sin(ang) * spd);
            sp.size = 0.055F + R.nextFloat() * 0.035F;
            sp.life = 11.0F + R.nextFloat() * 7.0F;
            sp.color = R.nextBoolean() ? outer : inner;
            SPARKS.add(sp);
        }

        // Цепные молнии к поражённым врагам (Электрические руки гориллы)
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !chainEntityIds.isEmpty()) {
            Vec3 prevPt = center.add(0.0, 0.7, 0.0);
            for (int id : chainEntityIds) {
                Entity target = mc.level.getEntity(id);
                if (target == null) continue;
                Vec3 nextPt = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
                addChainBolt(prevPt, nextPt, 0x4CE8FF, 0.055F, 10.0F);
                addChainBolt(prevPt, nextPt, 0xE8FFFF, 0.024F, 8.0F);
                prevPt = nextPt;
            }
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.isPaused() || mc.level == null) return;
        float speed = SlowMotionClient.isSlowMotion() ? SLOW_AGE : 1.0F;

        for (Iterator<Shockwave> it = WAVES.iterator(); it.hasNext(); ) {
            Shockwave w = it.next();
            w.prevAge = w.age;
            w.age += speed;
            if (w.age >= w.life) it.remove();
        }
        for (Iterator<ChainBolt> it = BOLTS.iterator(); it.hasNext(); ) {
            ChainBolt b = it.next();
            b.prevAge = b.age;
            b.age += speed;
            if (b.age >= b.life) it.remove();
        }
        for (Iterator<ImpactSpark> it = SPARKS.iterator(); it.hasNext(); ) {
            ImpactSpark s = it.next();
            s.prevAge = s.age;
            s.age += speed;
            s.prevPos = s.pos;
            s.pos = s.pos.add(s.vel.scale(speed));
            s.vel = s.vel.scale(Math.pow(0.88, speed)).add(0.0, -0.022 * speed, 0.0);
            if (s.age >= s.life) it.remove();
        }

        // Фоновые искры/микроразряды с заряженных костяшек (>= 50% заряда)
        for (Player p : mc.level.players()) {
            if (!GorillaArmsServer.isCombatReady(p) || p.isInvisible()) continue;
            int charge = ModAttachments.gorillaCharge(p);
            if (charge < 50) continue;
            GorillaVariant v = GorillaArmsServer.getVariant(p);
            if (v == null || v == GorillaVariant.PHYSICAL) continue;
            if (R.nextFloat() < (charge >= 100 ? 0.45F : 0.22F)) {
                Vec3 pt = p.position().add((R.nextDouble() - 0.5) * 0.7, 0.85 + R.nextDouble() * 0.45, (R.nextDouble() - 0.5) * 0.7);
                ImpactSpark sp = new ImpactSpark();
                sp.pos = sp.prevPos = pt;
                sp.vel = new Vec3((R.nextDouble() - 0.5) * 0.03, 0.03 + R.nextDouble() * 0.03, (R.nextDouble() - 0.5) * 0.03);
                sp.size = 0.03F;
                sp.life = 7.0F + R.nextFloat() * 4.0F;
                sp.color = v == GorillaVariant.THERMAL ? 0xFF7014 : 0x48ECFF;
                if (SPARKS.size() < 160) SPARKS.add(sp);
            }
        }
    }

    private static void addChainBolt(Vec3 a, Vec3 b, int color, float width, float life) {
        if (BOLTS.size() >= 48) BOLTS.remove(0);
        ChainBolt bolt = new ChainBolt();
        int segs = 7;
        bolt.pts = new Vec3[segs + 1];
        bolt.pts[0] = a;
        bolt.pts[segs] = b;
        double jitter = Math.min(0.45, a.distanceTo(b) * 0.12);
        for (int i = 1; i < segs; i++) {
            Vec3 mid = a.lerp(b, i / (double) segs);
            bolt.pts[i] = mid.add((R.nextDouble() - 0.5) * jitter, (R.nextDouble() - 0.5) * jitter, (R.nextDouble() - 0.5) * jitter);
        }
        bolt.color = color;
        bolt.width = width;
        bolt.life = life;
        BOLTS.add(bolt);
    }

    public static void submit(SubmitNodeCollector collector, CameraRenderState camera, float partial) {
        if (!hasAny()) return;
        Vec3 cam = camera.pos;
        PoseStack pose = new PoseStack();
        pose.translate(-cam.x, -cam.y, -cam.z);

        collector.submitCustomGeometry(pose, GlowRender.type(), (pp, buffer) -> {
            for (Shockwave w : WAVES) {
                float age = Mth.lerp(partial, w.prevAge, w.age);
                if (age < 0.0F) continue;
                drawShockwaveRing(pp, buffer, w, age);
            }
            for (ChainBolt b : BOLTS) {
                float age = Mth.lerp(partial, b.prevAge, b.age);
                float t = Mth.clamp(age / b.life, 0.0F, 1.0F);
                float alpha = (1.0F - t) * 0.95F;
                if (alpha <= 0.02F) continue;
                int col = HoloUi.argb(alpha, b.color);
                for (int i = 0; i < b.pts.length - 1; i++) {
                    drawBeam(pp, buffer, b.pts[i], b.pts[i + 1], cam, b.width * (1.0F - 0.35F * t), col);
                }
            }
            for (ImpactSpark s : SPARKS) {
                float age = Mth.lerp(partial, s.prevAge, s.age);
                float t = Mth.clamp(age / s.life, 0.0F, 1.0F);
                float alpha = (1.0F - t) * (1.0F - t) * 0.92F;
                if (alpha <= 0.02F) continue;
                Vec3 p = s.prevPos.lerp(s.pos, partial);
                drawQuad(pp, buffer, p, cam, s.size * (1.0F - 0.4F * t), HoloUi.argb(alpha, s.color));
            }
        });
    }

    private static void drawShockwaveRing(PoseStack.Pose pose, VertexConsumer buf, Shockwave w, float age) {
        float t = Mth.clamp(age / w.life, 0.0F, 1.0F);
        float ease = 1.0F - (1.0F - t) * (1.0F - t);
        float outerR = 0.45F + (w.maxRadius - 0.45F) * ease;
        float band = 0.55F * (1.0F - 0.45F * t);
        float innerR = Math.max(0.08F, outerR - band);
        float alpha = (1.0F - t) * (1.0F - t) * 0.88F;

        int outerCol = HoloUi.argb(alpha, w.innerColor);
        int innerCol = HoloUi.argb(0.06F * alpha, w.outerColor);
        float y = (float) w.pos.y;

        for (int i = 0; i < RING_SEGMENTS; i++) {
            double a0 = (Math.PI * 2.0 * i) / RING_SEGMENTS;
            double a1 = (Math.PI * 2.0 * (i + 1)) / RING_SEGMENTS;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);

            float ix0 = (float) w.pos.x + c0 * innerR, iz0 = (float) w.pos.z + s0 * innerR;
            float ox0 = (float) w.pos.x + c0 * outerR, oz0 = (float) w.pos.z + s0 * outerR;
            float ox1 = (float) w.pos.x + c1 * outerR, oz1 = (float) w.pos.z + s1 * outerR;
            float ix1 = (float) w.pos.x + c1 * innerR, iz1 = (float) w.pos.z + s1 * innerR;

            GlowRender.vertex(buf, pose, ix0, y, iz0, innerCol);
            GlowRender.vertex(buf, pose, ox0, y, oz0, outerCol);
            GlowRender.vertex(buf, pose, ox1, y, oz1, outerCol);
            GlowRender.vertex(buf, pose, ix1, y, iz1, innerCol);

            GlowRender.vertex(buf, pose, ix1, y, iz1, innerCol);
            GlowRender.vertex(buf, pose, ox1, y, oz1, outerCol);
            GlowRender.vertex(buf, pose, ox0, y, oz0, outerCol);
            GlowRender.vertex(buf, pose, ix0, y, iz0, innerCol);
        }
    }

    private static void drawBeam(PoseStack.Pose pose, VertexConsumer buf, Vec3 a, Vec3 b, Vec3 cam, float halfW, int argb) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0E-6) return;
        Vec3 side = dir.cross(cam.subtract(a.add(b).scale(0.5)));
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(0.0, 1.0, 0.0);
        else side = side.normalize().scale(halfW);

        Vec3 a0 = a.subtract(side), a1 = a.add(side);
        Vec3 b1 = b.add(side), b0 = b.subtract(side);
        GlowRender.vertex(buf, pose, (float) a0.x, (float) a0.y, (float) a0.z, argb);
        GlowRender.vertex(buf, pose, (float) a1.x, (float) a1.y, (float) a1.z, argb);
        GlowRender.vertex(buf, pose, (float) b1.x, (float) b1.y, (float) b1.z, argb);
        GlowRender.vertex(buf, pose, (float) b0.x, (float) b0.y, (float) b0.z, argb);
    }

    private static void drawQuad(PoseStack.Pose pose, VertexConsumer buf, Vec3 pos, Vec3 cam, float r, int argb) {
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
}
