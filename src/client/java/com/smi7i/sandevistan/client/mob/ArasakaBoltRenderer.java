package com.smi7i.sandevistan.client.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.smi7i.sandevistan.client.GlowRender;
import com.smi7i.sandevistan.mob.ArasakaBoltEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/**
 * Светящийся красный энергетический импульс/пуля бойцов «Арасаки».
 */
public class ArasakaBoltRenderer extends EntityRenderer<ArasakaBoltEntity, ArasakaBoltRenderer.State> {
    public static class State extends EntityRenderState {
        public float yaw;
        public float pitch;
    }

    public ArasakaBoltRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(ArasakaBoltEntity entity, State state, float partialTicks) {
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
            // Внешнее алое свечение
            drawBox(buf, pose, -0.045F, -0.045F, -0.26F, 0.045F, 0.045F, 0.24F, 0xCCFF1E32);
            // Яркое бело-розовое ядро импульса
            drawBox(buf, pose, -0.022F, -0.022F, -0.20F, 0.022F, 0.022F, 0.20F, 0xFFFFD6DC);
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
