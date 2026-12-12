package com.smi7i.sandevistan.client.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smi7i.sandevistan.client.GlowRender;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;

/**
 * Объёмный 3D-визор бандитов «Мальстрём» с 7 светящимися красными оптическими линзами
 * (центральный крупный окуляр + 6 боковых сенсоров по канону Cyberpunk 2077).
 */
public class MaelstromVisorLayer extends RenderLayer<CyberMobRenderState, HumanoidModel<CyberMobRenderState>> {
    public MaelstromVisorLayer(RenderLayerParent<CyberMobRenderState, HumanoidModel<CyberMobRenderState>> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       CyberMobRenderState state, float yRot, float xRot) {
        if (state.isInvisible) return;

        poseStack.pushPose();
        this.getParentModel().head.translateAndRotate(poseStack);

        int metalDark = 0xFF1A1C22;
        int metalMid = 0xFF343844;
        float pulse = 0.86F + 0.14F * Mth.sin(state.ageInTicks * 0.25F);
        int alpha = Math.round(255 * pulse);
        int redBright = (alpha << 24) | 0xFF2028;
        int redCore = 0xFFFF8A70;

        // 1) Объёмный металлический каркас визора на лицевой стороне головы (Z = -0.25 .. -0.305)
        collector.submitCustomGeometry(poseStack, GlowRender.solid(), (pose, buf) -> {
            drawLitBox(buf, pose, -0.22F, -0.35F, -0.295F, 0.22F, -0.17F, -0.248F, metalDark, packedLight);
            drawLitBox(buf, pose, -0.13F, -0.37F, -0.312F, 0.13F, -0.19F, -0.285F, metalMid, packedLight);
            // Боковые крепления-дужки к вискам
            drawLitBox(buf, pose, -0.265F, -0.30F, -0.25F, -0.22F, -0.22F, -0.05F, metalDark, packedLight);
            drawLitBox(buf, pose, 0.22F, -0.30F, -0.25F, 0.265F, -0.22F, -0.05F, metalDark, packedLight);
        });

        // 2) 7 светящихся красных линз (центральная крупная + 3 слева + 3 справа)
        collector.submitCustomGeometry(poseStack, GlowRender.eyes(), (pose, buf) -> {
            // Центральная крупная линза
            drawGlowBox(buf, pose, -0.042F, -0.308F, -0.326F, 0.042F, -0.224F, -0.308F, redCore);
            // Верхние боковые линзы (левая и правая)
            drawGlowBox(buf, pose, -0.165F, -0.340F, -0.312F, -0.095F, -0.292F, -0.294F, redBright);
            drawGlowBox(buf, pose, 0.095F, -0.340F, -0.312F, 0.165F, -0.292F, -0.294F, redBright);
            // Нижние внутренние линзы
            drawGlowBox(buf, pose, -0.115F, -0.250F, -0.314F, -0.062F, -0.205F, -0.294F, redBright);
            drawGlowBox(buf, pose, 0.062F, -0.250F, -0.314F, 0.115F, -0.205F, -0.294F, redBright);
            // Крайние наружные микролинзы
            drawGlowBox(buf, pose, -0.205F, -0.282F, -0.308F, -0.160F, -0.236F, -0.292F, redBright);
            drawGlowBox(buf, pose, 0.160F, -0.282F, -0.308F, 0.205F, -0.236F, -0.292F, redBright);
        });

        poseStack.popPose();
    }

    private static void drawLitBox(VertexConsumer b, PoseStack.Pose p,
                                   float x0, float y0, float z0, float x1, float y1, float z1, int col, int light) {
        // -Z (перед)
        GlowRender.litVertex(b, p, x0, y0, z0, col, light, 0, 0, -1);
        GlowRender.litVertex(b, p, x0, y1, z0, col, light, 0, 0, -1);
        GlowRender.litVertex(b, p, x1, y1, z0, col, light, 0, 0, -1);
        GlowRender.litVertex(b, p, x1, y0, z0, col, light, 0, 0, -1);
        // +Z
        GlowRender.litVertex(b, p, x1, y0, z1, col, light, 0, 0, 1);
        GlowRender.litVertex(b, p, x1, y1, z1, col, light, 0, 0, 1);
        GlowRender.litVertex(b, p, x0, y1, z1, col, light, 0, 0, 1);
        GlowRender.litVertex(b, p, x0, y0, z1, col, light, 0, 0, 1);
        // -X
        GlowRender.litVertex(b, p, x0, y0, z1, col, light, -1, 0, 0);
        GlowRender.litVertex(b, p, x0, y1, z1, col, light, -1, 0, 0);
        GlowRender.litVertex(b, p, x0, y1, z0, col, light, -1, 0, 0);
        GlowRender.litVertex(b, p, x0, y0, z0, col, light, -1, 0, 0);
        // +X
        GlowRender.litVertex(b, p, x1, y0, z0, col, light, 1, 0, 0);
        GlowRender.litVertex(b, p, x1, y1, z0, col, light, 1, 0, 0);
        GlowRender.litVertex(b, p, x1, y1, z1, col, light, 1, 0, 0);
        GlowRender.litVertex(b, p, x1, y0, z1, col, light, 1, 0, 0);
        // +Y
        GlowRender.litVertex(b, p, x0, y1, z0, col, light, 0, 1, 0);
        GlowRender.litVertex(b, p, x0, y1, z1, col, light, 0, 1, 0);
        GlowRender.litVertex(b, p, x1, y1, z1, col, light, 0, 1, 0);
        GlowRender.litVertex(b, p, x1, y1, z0, col, light, 0, 1, 0);
        // -Y
        GlowRender.litVertex(b, p, x0, y0, z1, col, light, 0, -1, 0);
        GlowRender.litVertex(b, p, x0, y0, z0, col, light, 0, -1, 0);
        GlowRender.litVertex(b, p, x1, y0, z0, col, light, 0, -1, 0);
        GlowRender.litVertex(b, p, x1, y0, z1, col, light, 0, -1, 0);
    }

    private static void drawGlowBox(VertexConsumer b, PoseStack.Pose p,
                                    float x0, float y0, float z0, float x1, float y1, float z1, int col) {
        // -Z (перед)
        GlowRender.vertex(b, p, x0, y0, z0, col);
        GlowRender.vertex(b, p, x0, y1, z0, col);
        GlowRender.vertex(b, p, x1, y1, z0, col);
        GlowRender.vertex(b, p, x1, y0, z0, col);
        // -X
        GlowRender.vertex(b, p, x0, y0, z1, col);
        GlowRender.vertex(b, p, x0, y1, z1, col);
        GlowRender.vertex(b, p, x0, y1, z0, col);
        GlowRender.vertex(b, p, x0, y0, z0, col);
        // +X
        GlowRender.vertex(b, p, x1, y0, z0, col);
        GlowRender.vertex(b, p, x1, y1, z0, col);
        GlowRender.vertex(b, p, x1, y1, z1, col);
        GlowRender.vertex(b, p, x1, y0, z1, col);
        // +Y
        GlowRender.vertex(b, p, x0, y1, z0, col);
        GlowRender.vertex(b, p, x0, y1, z1, col);
        GlowRender.vertex(b, p, x1, y1, z1, col);
        GlowRender.vertex(b, p, x1, y1, z0, col);
        // -Y
        GlowRender.vertex(b, p, x0, y0, z1, col);
        GlowRender.vertex(b, p, x0, y0, z0, col);
        GlowRender.vertex(b, p, x1, y0, z0, col);
        GlowRender.vertex(b, p, x1, y0, z1, col);
    }
}
