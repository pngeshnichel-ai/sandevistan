package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.MonowireVariant;
import com.smi7i.sandevistan.mixin.client.ItemStackRenderStateAccessor;
import com.smi7i.sandevistan.mixin.client.LayerRenderStateInvoker;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Рендерер компактных запястных катушек-эмиттеров и тонкой светящейся нити Моноструны
 * (RenderTypes.eyes + FULL_BRIGHT) в 1-м и 3-м лице.
 */
public final class MonowireRenderer {
    private static final int FULL_BRIGHT = 15728880;
    private static final Map<Identifier, ItemStack> TEMPLATE_STACKS = new HashMap<>();

    private static final ItemStackRenderState FP_EMITTER = new ItemStackRenderState();
    private static final ItemStackRenderState FP_GLOW = new ItemStackRenderState();

    // Координаты сопел левого и правого эмиттера в пространстве камеры (обновляются каждый кадр в 1-м лице)
    private static Vec3 fpLeftNozzle = null;
    private static Vec3 fpRightNozzle = null;

    private MonowireRenderer() {}

    public static void beginFirstPersonFrame() {
        fpLeftNozzle = null;
        fpRightNozzle = null;
    }

    public static ItemStack templateStack(Identifier modelId) {
        return TEMPLATE_STACKS.computeIfAbsent(modelId, id -> {
            ItemStack stack = new ItemStack(ModItems.MONOWIRE);
            stack.set(DataComponents.ITEM_MODEL, id);
            return stack;
        });
    }

    /** Отрисовка запястной катушки-эмиттера на руке от 1-го лица + сохранение позиции сопла в пространстве камеры. */
    public static void renderFirstPerson(PoseStack poseStack, SubmitNodeCollector collector, int light,
                                         LivingEntity entity, MonowireVariant variant, boolean isRight,
                                         float deploy, float chargeRatio) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForLiving(FP_EMITTER, templateStack(variant.emitterModel), ItemDisplayContext.NONE, entity);
        mc.getItemModelResolver().updateForLiving(FP_GLOW, templateStack(variant.emitterGlowModel), ItemDisplayContext.NONE, entity);

        boolean slim = entity instanceof AbstractClientPlayer acp
                && acp.getSkin().model() == PlayerModelType.SLIM;

        poseStack.pushPose();
        // Повторяем пивот и угол поворота AvatarRenderer.renderHand (±5/16, 2/16, 0; zRot ±0.1F)
        poseStack.translate(isRight ? -5.0F / 16.0F : 5.0F / 16.0F, 2.0F / 16.0F, 0.0F);
        poseStack.mulPose(Axis.ZP.rotation(isRight ? 0.1F : -0.1F));
        Vec3 nozzleCam = renderOnArm(poseStack, collector, light, 0,
                FP_EMITTER, FP_GLOW,
                isRight, slim, deploy, chargeRatio, false, 1.0F, true);
        if (nozzleCam != null) {
            if (isRight) fpRightNozzle = nozzleCam;
            else fpLeftNozzle = nozzleCam;
        }
        poseStack.popPose();
    }

    /**
     * Общая посадка компактной запястной катушки-эмиттера на руку PlayerModel (1-е и 3-е лицо).
     * Возвращает трансформированную точку выхода струны из сопла (в текущем пространстве PoseStack).
     */
    @Nullable
    public static Vec3 renderOnArm(PoseStack poseStack, SubmitNodeCollector collector, int light, int outlineColor,
                                   ItemStackRenderState emitter, @Nullable ItemStackRenderState glow,
                                   boolean isRight, boolean slimArms, float deploy, float chargeRatio,
                                   boolean glowOnlyAfterimage, float afterimageAlpha, boolean captureNozzle) {
        // Внутренняя поверхность руки PlayerModel (для wide и slim одинаково!):
        // rightArm: внутренняя грань на +1/16; leftArm: внутренняя грань на -1/16.
        poseStack.pushPose();
        poseStack.translate(isRight ? 1.0F / 16.0F : -1.0F / 16.0F, 7.8F / 16.0F, 0.0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        if (!isRight) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        }

        if (!glowOnlyAfterimage && emitter != null && !emitter.isEmpty()) {
            emitter.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, outlineColor);
        }

        if (glow != null && !glow.isEmpty()) {
            float time = System.currentTimeMillis() / 1000.0F;
            float pulse = 0.85F + 0.15F * Mth.sin(time * (7.0F + 10.0F * chargeRatio));
            float strength = (0.65F + 1.55F * deploy * (0.45F + 0.55F * chargeRatio)) * pulse * SandevistanConfig.get().glowStrength;
            if (glowOnlyAfterimage) strength *= afterimageAlpha * 1.4F;
            if (strength > 0.02F) {
                submitEmissive(poseStack, collector, glow, strength);
            }
        }

        Vec3 nozzle = null;
        if (captureNozzle) {
            // Точка выхода нити строго из центра светящегося сопла на внутренней стороне мини-порта
            Matrix4f mat = poseStack.last().pose();
            Vector4f pt = new Vector4f(-0.62F / 16.0F, -1.2F / 16.0F, 0.0F, 1.0F).mul(mat);
            nozzle = new Vec3(pt.x, pt.y, pt.z);
        }

        poseStack.popPose();
        return nozzle;
    }

    /**
     * Отрисовка тонкой, аккуратно натянутой светящейся Моноструны МЕЖДУ внутренними портами левой и правой руки
     * (RenderTypes.eyes + FULL_BRIGHT + мягкий ореол нужного цвета варианта).
     */
    public static void renderFirstPersonFilament(PoseStack poseStack, SubmitNodeCollector collector,
                                                 MonowireVariant variant, float deploy, float chargeRatio,
                                                 float heavyCharge, float whipAnim, boolean whipRight, float heavyAnim) {
        if (deploy <= 0.05F || fpLeftNozzle == null || fpRightNozzle == null) return;

        Vec3 left = fpLeftNozzle;
        Vec3 right = fpRightNozzle;
        float time = System.currentTimeMillis() / 1000.0F;
        float alpha = Mth.clamp(deploy, 0.0F, 1.0F);
        float coreBright = 0.85F + 0.15F * chargeRatio;

        int coreArgb = HoloUi.argb(alpha * coreBright, variant.wireCoreColor);
        int haloArgb = HoloUi.argb(alpha * (0.38F + 0.30F * chargeRatio), variant.wireGlowColor);

        // Тонкая лазерная нить с аккуратным мягким ореолом (как на референсе)
        float coreHalfW = 0.0028F + 0.0014F * chargeRatio;
        float haloHalfW = 0.0085F + 0.0055F * chargeRatio;

        float lash = Math.max(whipAnim > 0.001F ? Mth.sin(whipAnim * Mth.PI) : 0.0F,
                heavyAnim > 0.001F ? Mth.sin(heavyAnim * Mth.PI) : 0.0F);

        int segs = 14;
        Vec3[] pts = new Vec3[segs + 1];
        // В боевой стойке струна натянута почти идеально ровно (как на референсе) с минимальным прогибом
        float sag = (0.012F * (1.0F - heavyCharge)) * deploy;
        float vibAmp = (0.0010F + 0.0024F * chargeRatio + 0.0055F * heavyCharge) * deploy;

        for (int i = 0; i <= segs; i++) {
            float u = i / (float) segs;
            Vec3 p = left.lerp(right, u);
            float arch = Mth.sin(u * Mth.PI);

            double dy = -sag * arch;
            double dz = -(0.008F + 0.025F * heavyCharge) * arch;
            double dx = 0.0;

            // При взмахе ЛКМ/ПКМ — выхлест светящейся петли струны вперёд перед камерой
            if (lash > 0.01F) {
                float sideDir = heavyAnim > 0.001F ? Mth.cos(heavyAnim * Mth.PI * 1.3F) : (whipRight ? -1.0F : 1.0F);
                dz -= (heavyAnim > 0.001F ? 0.85F : 0.65F) * lash * arch;
                dx += sideDir * (0.42F * lash * arch);
                dy += (0.08F * lash * Mth.sin(u * Mth.PI * 2.0F));
            }

            float vib = Mth.sin(time * 42.0F + u * 14.0F) * vibAmp * arch;
            dy += vib;
            dz += Mth.cos(time * 34.0F + u * 11.0F) * vibAmp * 0.5F * arch;

            pts[i] = p.add(dx, dy, dz);
        }

        collector.submitCustomGeometry(poseStack, GlowRender.eyes(), (pose, buffer) -> {
            for (int i = 0; i < segs; i++) {
                drawCameraFilamentSegment(pose, buffer, pts[i], pts[i + 1], haloHalfW, haloArgb);
                drawCameraFilamentSegment(pose, buffer, pts[i], pts[i + 1], coreHalfW, coreArgb);
            }
        });
    }

    /**
     * Отрисовка тонкой светящейся Моноструны в 3-м лице: натянутая нить между запястьями
     * + светящийся свободный хлыст из правого запястья.
     */
    public static void renderThirdPersonFilament(PoseStack poseStack, SubmitNodeCollector collector,
                                                 MonowireVariant variant, Vec3 leftWrist, Vec3 rightWrist,
                                                 float deploy, float chargeRatio, boolean isAfterimage, float afterimageAlpha) {
        if (deploy <= 0.05F) return;

        float time = System.currentTimeMillis() / 1000.0F;
        float alpha = Mth.clamp(deploy, 0.0F, 1.0F) * (isAfterimage ? afterimageAlpha : 1.0F);
        int coreArgb = HoloUi.argb(alpha * (0.78F + 0.22F * chargeRatio), variant.wireCoreColor);
        int haloArgb = HoloUi.argb(alpha * (0.36F + 0.28F * chargeRatio), variant.wireGlowColor);

        float coreW = 0.009F + 0.004F * chargeRatio;
        float haloW = 0.022F + 0.010F * chargeRatio;

        // 1) Нить, соединяющая левый и правый эмиттеры с мягким прогибом вперёд/вниз
        int segs = 10;
        Vec3[] bridge = null;
        if (leftWrist != null && rightWrist != null) {
            bridge = new Vec3[segs + 1];
            for (int i = 0; i <= segs; i++) {
                float u = i / (float) segs;
                float arch = Mth.sin(u * Mth.PI);
                Vec3 p = leftWrist.lerp(rightWrist, u);
                float vib = Mth.sin(time * 28.0F + u * 10.0F) * 0.008F * arch;
                // В пространстве PlayerModel: +Y — вниз, -Z — вперёд
                bridge[i] = p.add(vib, 0.14F * arch, -0.18F * arch);
            }
        }

        // 2) Свободный свисающий/вытянутый хлыст из правого эмиттера
        Vec3[] whip = null;
        if (rightWrist != null) {
            whip = new Vec3[segs + 1];
            float len = 0.72F * deploy;
            for (int i = 0; i <= segs; i++) {
                float u = i / (float) segs;
                float sway = Mth.sin(time * 8.0F - u * 4.5F) * 0.055F * u;
                whip[i] = rightWrist.add(-0.06F * u + sway, 0.22F * u + 0.12F * u * u, -len * u);
            }
        }

        final Vec3[] fBridge = bridge;
        final Vec3[] fWhip = whip;
        collector.submitCustomGeometry(poseStack, GlowRender.eyes(), (pose, buffer) -> {
            if (fBridge != null) {
                for (int i = 0; i < segs; i++) {
                    drawCrossFilamentSegment(pose, buffer, fBridge[i], fBridge[i + 1], haloW, haloArgb);
                    drawCrossFilamentSegment(pose, buffer, fBridge[i], fBridge[i + 1], coreW, coreArgb);
                }
            }
            if (fWhip != null) {
                for (int i = 0; i < segs; i++) {
                    float taper = 1.0F - 0.55F * (i / (float) segs);
                    drawCrossFilamentSegment(pose, buffer, fWhip[i], fWhip[i + 1], haloW * taper, haloArgb);
                    drawCrossFilamentSegment(pose, buffer, fWhip[i], fWhip[i + 1], coreW * taper, coreArgb);
                }
            }
        });
    }

    /** Сегмент светящейся нити в пространстве камеры (ориентирован лицом к камере в 0,0,0). */
    private static void drawCameraFilamentSegment(PoseStack.Pose pose, VertexConsumer buf,
                                                  Vec3 a, Vec3 b, float halfW, int argb) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0E-8) return;
        Vec3 mid = a.add(b).scale(0.5);
        // Вектор к камере (0,0,0) = -mid
        Vec3 side = dir.cross(mid.scale(-1.0));
        if (side.lengthSqr() < 1.0E-8) side = new Vec3(0.0, 1.0, 0.0);
        else side = side.normalize().scale(halfW);

        emitDoubleRibbon(pose, buf, a, b, side, argb);
    }

    /** Крестообразный 3D-сегмент нити (два перпендикулярных квада — виден с любого ракурса в 3-м лице и в GUI). */
    private static void drawCrossFilamentSegment(PoseStack.Pose pose, VertexConsumer buf,
                                                 Vec3 a, Vec3 b, float halfW, int argb) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0E-8) return;
        Vec3 ref = Math.abs(dir.y) > 0.9 * dir.length() ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 s1 = dir.cross(ref).normalize().scale(halfW);
        Vec3 s2 = dir.cross(s1).normalize().scale(halfW);
        emitDoubleRibbon(pose, buf, a, b, s1, argb);
        emitDoubleRibbon(pose, buf, a, b, s2, argb);
    }

    private static void emitDoubleRibbon(PoseStack.Pose pose, VertexConsumer buf, Vec3 a, Vec3 b, Vec3 side, int argb) {
        Vec3 a0 = a.subtract(side), a1 = a.add(side);
        Vec3 b1 = b.add(side), b0 = b.subtract(side);

        GlowRender.vertex(buf, pose, (float) a0.x, (float) a0.y, (float) a0.z, argb);
        GlowRender.vertex(buf, pose, (float) a1.x, (float) a1.y, (float) a1.z, argb);
        GlowRender.vertex(buf, pose, (float) b1.x, (float) b1.y, (float) b1.z, argb);
        GlowRender.vertex(buf, pose, (float) b0.x, (float) b0.y, (float) b0.z, argb);

        GlowRender.vertex(buf, pose, (float) b0.x, (float) b0.y, (float) b0.z, argb);
        GlowRender.vertex(buf, pose, (float) b1.x, (float) b1.y, (float) b1.z, argb);
        GlowRender.vertex(buf, pose, (float) a1.x, (float) a1.y, (float) a1.z, argb);
        GlowRender.vertex(buf, pose, (float) a0.x, (float) a0.y, (float) a0.z, argb);
    }

    private static void submitEmissive(PoseStack poseStack, SubmitNodeCollector collector,
                                       ItemStackRenderState glow, float strength) {
        ItemStackRenderStateAccessor access = (ItemStackRenderStateAccessor) glow;
        ItemStackRenderState.LayerRenderState[] layers = access.sandevistan$layers();
        int count = access.sandevistan$activeLayerCount();

        for (int i = 0; i < count; i++) {
            ItemStackRenderState.LayerRenderState layer = layers[i];
            List<BakedQuad> quads = layer.prepareQuadList();
            if (quads.isEmpty()) continue;

            poseStack.pushPose();
            ((LayerRenderStateInvoker) layer).sandevistan$applyTransform(poseStack.last());
            var renderType = RenderTypes.eyes(quads.get(0).materialInfo().sprite().atlasLocation());
            for (float left = strength; left > 0.01F; left -= 1.0F) {
                int c = Math.round(Mth.clamp(left, 0.0F, 1.0F) * 255.0F);
                QuadInstance instance = new QuadInstance();
                instance.setColor(0xFF000000 | (c << 16) | (c << 8) | c);
                instance.setLightCoords(FULL_BRIGHT);
                instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
                collector.submitCustomGeometry(poseStack, renderType, (pose, buffer) -> {
                    for (BakedQuad quad : quads) {
                        buffer.putBakedQuad(pose, quad, instance);
                    }
                });
            }
            poseStack.popPose();
        }
    }
}
