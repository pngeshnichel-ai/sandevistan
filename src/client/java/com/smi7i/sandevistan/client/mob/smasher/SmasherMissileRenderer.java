package com.smi7i.sandevistan.client.mob.smasher;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.smi7i.sandevistan.client.GlowRender;
import com.smi7i.sandevistan.mob.SmasherMissileEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/**
 * 3D-рендерер самонаводящейся микроракеты плечевой установки Адама Смэшера
 * (тёмный корпус боеголовки + пылающее оранжево-красное сопло).
 */
public class SmasherMissileRenderer extends EntityRenderer<SmasherMissileEntity, SmasherMissileRenderer.State> {
    public static class State extends EntityRenderState {
        public float yaw;
        public float pitch;
    }

    public SmasherMissileRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SmasherMissileEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.yaw = entity.getYRot();
        state.pitch = entity.getXRot();
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(state.yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(-state.pitch));

        collector.submitCustomGeometry(poseStack, GlowRender.eyes(), (pose, buf) -> {
            // Корпус ракеты (тёмно-красный / титан)
            drawBox(buf, pose, -0.055F, -0.055F, -0.18F, 0.055F, 0.055F, 0.24F, 0xFF3A1218);
            // Красная боеголовка спереди
            drawBox(buf, pose, -0.045F, -0.045F, 0.20F, 0.045F, 0.045F, 0.32F, 0xFFFF2838);
            // Горячее реактивное сопло сзади
            drawBox(buf, pose, -0.068F, -0.068F, -0.34F, 0.068F, 0.068F, -0.14F, 0xEEFF8C1A);
            drawBox(buf, pose, -0.035F, -0.035F, -0.38F, 0.035F, 0.035F, -0.16F, 0xFFFFF4A8);
        });

        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }

    private static void drawBox(VertexConsumer b, PoseStack.Pose p,
                                float x0, float y0, float z0, float x1, float y1, float z1, int col) {
        GlowRender.vertex(b, p, x0, y0, z0, col);
        GlowRender.vertex(b, p, x0, y1, z0, col);
        GlowRender.vertex(b, p, x1, y1, z0, col);
        GlowRender.vertex(b, p, x1, y0, z0, col);

        GlowRender.vertex(b, p, x1, y0, z1, col);
        GlowRender.vertex(b, p, x1, y1, z1, col);
        GlowRender.vertex(b, p, x0, y1, z1, col);
        GlowRender.vertex(b, p, x0, y0, z1, col);

        GlowRender.vertex(b, p, x0, y0, z1, col);
        GlowRender.vertex(b, p, x0, y1, z1, col);
        GlowRender.vertex(b, p, x0, y1, z0, col);
        GlowRender.vertex(b, p, x0, y0, z0, col);

        GlowRender.vertex(b, p, x1, y0, z0, col);
        GlowRender.vertex(b, p, x1, y1, z0, col);
        GlowRender.vertex(b, p, x1, y1, z1, col);
        GlowRender.vertex(b, p, x1, y0, z1, col);

        GlowRender.vertex(b, p, x0, y1, z0, col);
        GlowRender.vertex(b, p, x0, y1, z1, col);
        GlowRender.vertex(b, p, x1, y1, z1, col);
        GlowRender.vertex(b, p, x1, y1, z0, col);

        GlowRender.vertex(b, p, x0, y0, z1, col);
        GlowRender.vertex(b, p, x0, y0, z0, col);
        GlowRender.vertex(b, p, x1, y0, z0, col);
        GlowRender.vertex(b, p, x1, y0, z1, col);
    }
}
