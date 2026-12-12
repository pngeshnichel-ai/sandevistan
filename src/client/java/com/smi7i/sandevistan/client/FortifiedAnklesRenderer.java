package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 3D-ударное кольцо под ногами при активации двойного прыжка. */
public final class FortifiedAnklesRenderer {
    private static final int SEGMENTS = 48;

    private static final class Ring {
        double x, y, z;
        int color;
        int age;
        int maxAge;
    }

    private static final List<Ring> RINGS = new ArrayList<>();

    private FortifiedAnklesRenderer() {}

    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (RINGS.isEmpty()) return;
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            submit(context.submitNodeCollector(), context.levelState().cameraRenderState, partial);
        });
    }

    public static void clear() {
        RINGS.clear();
    }

    public static void spawnRing(Vec3 pos, int color) {
        if (RINGS.size() > 24) return;
        Ring r = new Ring();
        r.x = pos.x;
        r.y = pos.y + 0.04;
        r.z = pos.z;
        r.color = color;
        r.age = 0;
        r.maxAge = 12;
        RINGS.add(r);
    }

    public static void tick() {
        Iterator<Ring> it = RINGS.iterator();
        while (it.hasNext()) {
            Ring r = it.next();
            r.age++;
            if (r.age >= r.maxAge) {
                it.remove();
            }
        }
    }

    private static void submit(SubmitNodeCollector collector, CameraRenderState camera, float partial) {
        Vec3 cam = camera.pos;
        PoseStack pose = new PoseStack();
        pose.translate(-cam.x, -cam.y, -cam.z);

        collector.submitCustomGeometry(pose, GlowRender.type(), (pp, buffer) -> {
            for (Ring r : RINGS) {
                drawRing(pp, buffer, r, partial);
            }
        });
    }

    private static void drawRing(PoseStack.Pose pose, VertexConsumer buffer, Ring r, float partial) {
        float t = Mth.clamp((r.age + partial) / r.maxAge, 0.0F, 1.0F);
        float eased = 1.0F - (1.0F - t) * (1.0F - t);
        float outerR = 0.25F + 1.35F * eased;
        float innerR = Math.max(0.05F, outerR - 0.22F * (1.0F - t * 0.5F));
        float alpha = (1.0F - t) * 0.85F;

        int outerCol = HoloUi.argb(alpha, r.color);
        int innerCol = HoloUi.argb(0.0F, r.color);
        float y = (float) (r.y - 0.12 * eased);

        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = (Math.PI * 2.0 * i) / SEGMENTS;
            double a1 = (Math.PI * 2.0 * (i + 1)) / SEGMENTS;

            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);

            float ox0 = (float) r.x + c0 * outerR, oz0 = (float) r.z + s0 * outerR;
            float ox1 = (float) r.x + c1 * outerR, oz1 = (float) r.z + s1 * outerR;
            float ix0 = (float) r.x + c0 * innerR, iz0 = (float) r.z + s0 * innerR;
            float ix1 = (float) r.x + c1 * innerR, iz1 = (float) r.z + s1 * innerR;

            GlowRender.vertex(buffer, pose, ix0, y, iz0, innerCol);
            GlowRender.vertex(buffer, pose, ox0, y, oz0, outerCol);
            GlowRender.vertex(buffer, pose, ox1, y, oz1, outerCol);
            GlowRender.vertex(buffer, pose, ix1, y, iz1, innerCol);
        }
    }
}