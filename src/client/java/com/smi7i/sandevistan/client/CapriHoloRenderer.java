package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smi7i.sandevistan.CyberdeckServer;
import java.util.Random;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Клиентская 3D-голограмма ИИ-чипа «Капри» в мире (видна ТОЛЬКО носителю cyberdeck_capri):
 * - Использует готовые спрайты CapriCore 1254x1254: 04-landing.png (при «Перехвате» / появлении)
 *   и capri-crouch.png (при цепном убийстве «Вратами Чёрного заслона» / боевом появлении);
 * - Плавное исчезновение с глитч-сдвигом через 3.5 секунды (70 тиков) и клиентские цифровые частицы.
 */
public final class CapriHoloRenderer {
    private static final int FULL_BRIGHT = 15728880;
    private static final int MAGENTA = 0xF50E48;
    private static final int NEON_GREEN = 0x18F260;
    private static final int VIOLET = 0x9220FF;
    private static final float LIFE_TICKS = 70.0F; // ровно 3.5 секунды

    private static final DustParticleOptions PINK_DATA = new DustParticleOptions(MAGENTA, 0.80F);
    private static final DustParticleOptions GREEN_DATA = new DustParticleOptions(NEON_GREEN, 0.56F);
    private static final Random R = new Random();

    private static final class ActiveHolo {
        Identifier texture;
        boolean worldAnchored;
        Vec3 pos;
        Vec3 prevPos;
        float sideSign;
        float age;
        float prevAge;
        float life;
        boolean crimsonBoost;
    }

    private static ActiveHolo current = null;

    private CapriHoloRenderer() {}

    public static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> clear());
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (!IrisCompat.shadersActive() || !hasAny()) return;
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            submit(context.submitNodeCollector(), context.levelState().cameraRenderState, partial);
        });
    }

    public static void clear() {
        current = null;
    }

    public static boolean hasAny() {
        return current != null;
    }

    /** Спавнит 3D-голограмму сбоку на периферии взгляда игрока на 3.5 секунды (04-landing.png или capri-crouch.png). */
    public static void spawnPeripheral(boolean combatPose, boolean crimsonBoost) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ActiveHolo h = new ActiveHolo();
        h.texture = combatPose ? CapriSprites.CROUCH : CapriSprites.INTRO_04_LANDING;
        h.worldAnchored = false;
        h.sideSign = R.nextBoolean() ? 1.0F : -1.0F;
        h.life = LIFE_TICKS;
        h.crimsonBoost = crimsonBoost;
        Vec3 p = computePeripheralPos(mc, h.sideSign);
        h.pos = p;
        h.prevPos = p;
        current = h;
    }

    /** Спавнит 3D-голограмму над указанной точкой в мире (цепное убийство Чёрным заслоном) на 3.5 секунды. */
    public static void spawnAtWorldPos(boolean combatPose, boolean crimsonBoost, double wx, double wy, double wz) {
        ActiveHolo h = new ActiveHolo();
        h.texture = combatPose ? CapriSprites.CROUCH : CapriSprites.INTRO_04_LANDING;
        h.worldAnchored = true;
        h.pos = new Vec3(wx, wy, wz);
        h.prevPos = h.pos;
        h.life = LIFE_TICKS;
        h.crimsonBoost = crimsonBoost;
        current = h;
    }

    private static Vec3 computePeripheralPos(Minecraft mc, float sideSign) {
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        Quaternionf rot = mc.gameRenderer.mainCamera().rotation();
        Vector3f off = new Vector3f(sideSign * 1.30F, -0.10F, -2.45F).rotate(rot);
        return cam.add(off.x, off.y, off.z);
    }

    public static void tick(Minecraft mc) {
        if (current == null) return;
        if (mc.isPaused() || mc.level == null || mc.player == null || !CyberdeckServer.hasCapri(mc.player)) {
            if (mc.player == null || !CyberdeckServer.hasCapri(mc.player)) {
                current = null;
            }
            return;
        }
        current.prevAge = current.age;
        current.age += 1.0F;
        if (current.age >= current.life) {
            current = null;
            return;
        }
        current.prevPos = current.pos;
        if (!current.worldAnchored) {
            Vec3 desired = computePeripheralPos(mc, current.sideSign);
            current.pos = current.pos.lerp(desired, 0.22);
        }

        if (((int) current.age) % 2 == 0) {
            double px = current.pos.x + (R.nextDouble() - 0.5) * 0.95;
            double py = current.pos.y + (R.nextDouble() - 0.5) * 1.25;
            double pz = current.pos.z + (R.nextDouble() - 0.5) * 0.95;
            mc.level.addParticle(R.nextFloat() < 0.72F ? PINK_DATA : GREEN_DATA,
                    px, py, pz,
                    (R.nextDouble() - 0.5) * 0.02, 0.028 + R.nextDouble() * 0.02, (R.nextDouble() - 0.5) * 0.02);
        }
    }

    public static void submit(SubmitNodeCollector collector, CameraRenderState camera, float partial) {
        ActiveHolo h = current;
        if (h == null) return;

        float age = Mth.lerp(partial, h.prevAge, h.age);
        float progress = Mth.clamp(age / h.life, 0.0F, 1.0F);
        float appear = Mth.clamp(age / 7.0F, 0.0F, 1.0F);
        float dissolve = progress > 0.72F ? Mth.clamp((1.0F - progress) / 0.28F, 0.0F, 1.0F) : 1.0F;

        long now = System.currentTimeMillis();
        float alpha = appear * dissolve * 0.90F * HoloUi.flicker(now, 109);
        if (alpha <= 0.03F) return;

        Vec3 worldPos = h.prevPos.lerp(h.pos, partial);
        float bob = Mth.sin(age * 0.14F) * 0.06F;
        Vec3 rel = worldPos.add(0.0, bob, 0.0).subtract(camera.pos);

        // Пропорции 1:1 (исходные PNG 1254x1254)
        float halfW = 0.78F;
        float halfH = 0.78F * (0.28F + 0.72F * appear);

        boolean glitchOut = progress > 0.72F || age < 6.0F;
        float glitchAmp = glitchOut ? ((progress > 0.72F ? (1.0F - dissolve) : (1.0F - appear)) * 0.30F) : 0.0F;

        PoseStack pose = new PoseStack();
        pose.translate(rel.x, rel.y, rel.z);
        pose.mulPose(camera.orientation);

        // 1. Основная полупрозрачная фигура Капри (RenderTypes.entityTranslucent включает alpha blending)
        int mainTint = HoloUi.argb(alpha, h.crimsonBoost ? 0xFFD2DC : 0xFFFFFF);
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(h.texture), (pp, buf) -> {
            int bands = glitchOut ? 4 : 1;
            for (int b = 0; b < bands; b++) {
                float v0 = b / (float) bands;
                float v1 = (b + 1) / (float) bands;
                float yTop = Mth.lerp(v0, halfH, -halfH);
                float yBot = Mth.lerp(v1, halfH, -halfH);
                float shift = glitchOut
                        ? Mth.sin(now * 0.048F + b * 2.1F) * glitchAmp * ((b % 2 == 0) ? 1.0F : -1.0F)
                        : 0.0F;
                putBillboardQuad(buf, pp, -halfW + shift, yBot, halfW + shift, yTop, 0.0F, 0.0F, v1, 1.0F, v0, mainTint);
            }
        });

        // 2. Красно-розовый голографический ореол и бегущая вертикальная скан-линия
        float vScanT = ((now % 1300L) / 1300.0F);
        float vScanX = Mth.lerp(vScanT, -halfW * 0.85F, halfW * 0.85F);
        int vScanCol = HoloUi.argb(0.50F * alpha, NEON_GREEN);
        int haloCol = HoloUi.argb(0.20F * alpha, VIOLET);

        collector.submitCustomGeometry(pose, GlowRender.eyes(), (pp, buf) -> {
            putGlowRect(buf, pp, -halfW * 0.72F, -halfH * 0.82F, halfW * 0.72F, halfH * 0.82F, -0.02F, haloCol);
            putGlowRect(buf, pp, vScanX - 0.015F, -halfH * 0.85F, vScanX + 0.015F, halfH * 0.85F, 0.015F, vScanCol);
        });
    }

    private static void putBillboardQuad(VertexConsumer buf, PoseStack.Pose pose,
                                         float x0, float y0, float x1, float y1, float z,
                                         float u0, float v0, float u1, float v1, int argb) {
        buf.addVertex(pose, x0, y0, z).setColor(argb).setUv(u0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
        buf.addVertex(pose, x1, y0, z).setColor(argb).setUv(u1, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
        buf.addVertex(pose, x1, y1, z).setColor(argb).setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
        buf.addVertex(pose, x0, y1, z).setColor(argb).setUv(u0, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 0.0F, 1.0F);
    }

    private static void putGlowRect(VertexConsumer buf, PoseStack.Pose pose,
                                    float x0, float y0, float x1, float y1, float z, int argb) {
        GlowRender.vertex(buf, pose, x0, y0, z, argb);
        GlowRender.vertex(buf, pose, x1, y0, z, argb);
        GlowRender.vertex(buf, pose, x1, y1, z, argb);
        GlowRender.vertex(buf, pose, x0, y1, z, argb);
    }
}
