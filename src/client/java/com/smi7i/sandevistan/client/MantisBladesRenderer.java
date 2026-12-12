package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.math.Axis;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.mixin.client.ItemStackRenderStateAccessor;
import com.smi7i.sandevistan.mixin.client.LayerRenderStateInvoker;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Единый иерархический 3-сегментный рендерер всех 3 вариаций Клинков Богомола «Арасака»:
 * 1) Основание/кожух на предплечье (base);
 * 2) Откидной рычаг-кронштейн, уходящий назад-вверх (arm);
 * 3) Длинное лезвие (edge) + опциональный emissive-слой без затемнения (edgeGlow для Thermal/Electric).
 */
public final class MantisBladesRenderer {
    private static final int FULL_BRIGHT = 15728880;

    private static final Map<Identifier, ItemStack> TEMPLATE_STACKS = new HashMap<>();

    private static final ItemStackRenderState FP_BASE = new ItemStackRenderState();
    private static final ItemStackRenderState FP_ARM = new ItemStackRenderState();
    private static final ItemStackRenderState FP_EDGE = new ItemStackRenderState();
    private static final ItemStackRenderState FP_EDGE_GLOW = new ItemStackRenderState();

    private MantisBladesRenderer() {}

    public static ItemStack templateStack(Identifier modelId) {
        return TEMPLATE_STACKS.computeIfAbsent(modelId, id -> {
            ItemStack stack = new ItemStack(ModItems.MANTIS_BLADES);
            stack.set(DataComponents.ITEM_MODEL, id);
            return stack;
        });
    }

    /**
     * Отрисовка клинка на руке от 1-го лица (в системе координат руки PlayerModel).
     * Учитывает фазу раскрытия (deploy), X-скрещивание (cross) и нагрев/импульс кромки (heatBoost).
     */
    public static void renderFirstPerson(PoseStack poseStack, SubmitNodeCollector collector, int light,
                                         LivingEntity entity, MantisVariant variant, boolean isRight,
                                         float deploy, float crossWeight, float lungeCharge, float heatBoost) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForLiving(FP_BASE, templateStack(variant.baseModel), ItemDisplayContext.NONE, entity);
        mc.getItemModelResolver().updateForLiving(FP_ARM, templateStack(variant.armModel), ItemDisplayContext.NONE, entity);
        mc.getItemModelResolver().updateForLiving(FP_EDGE, templateStack(variant.edgeModel), ItemDisplayContext.NONE, entity);
        if (variant.hasGlow && variant.edgeGlowModel != null) {
            mc.getItemModelResolver().updateForLiving(FP_EDGE_GLOW, templateStack(variant.edgeGlowModel), ItemDisplayContext.NONE, entity);
        } else {
            FP_EDGE_GLOW.clear();
        }

        float armT = easeOutBack(Mth.clamp(deploy / 0.65F, 0.0F, 1.0F));
        float bladeT = easeOutCubic(Mth.clamp((deploy - 0.20F) / 0.80F, 0.0F, 1.0F));
        float bladeScale = smoothstep(Mth.clamp((deploy - 0.06F) / 0.28F, 0.0F, 1.0F));

        float bracketAngle = -42.0F * armT - 4.0F * lungeCharge;
        float bladeAngle = Mth.lerp(bladeT, -18.0F, 28.0F - 8.0F * lungeCharge + 6.0F * crossWeight);
        // При зарядке Lunge лезвия выравниваются строго вперёд на цель (как два копья), при активации — сходятся в X
        float toeIn = (isRight ? (28.0F - 14.0F * lungeCharge + 22.0F * crossWeight)
                : -(28.0F - 14.0F * lungeCharge + 22.0F * crossWeight)) * bladeT;

        poseStack.pushPose();
        poseStack.translate(isRight ? -5.0F / 16.0F : 5.0F / 16.0F, 2.0F / 16.0F, 0.0F);
        poseStack.translate(isRight ? -2.8F / 16.0F : 2.8F / 16.0F, 8.2F / 16.0F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(isRight ? -82.0F : 82.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        float scale = 0.66F;
        poseStack.scale(scale, scale, scale);

        submitSegments(poseStack, collector, light, 0,
                FP_BASE, FP_ARM, FP_EDGE, variant.hasGlow ? FP_EDGE_GLOW : null,
                deploy, bracketAngle, bladeAngle, toeIn, bladeScale,
                Math.max(lungeCharge, crossWeight * 0.7F), heatBoost, false, 1.0F);

        poseStack.popPose();
    }

    /**
     * Отрисовка клинка на руке от 3-го лица (в системе координат руки после rightArm/leftArm.translateAndRotate).
     * Под базовой матрицей Rx(+90°):
     * - base плотно облегает внешнюю поверхность предплечья (с учётом slim Alex / wide Steve);
     * - arm откидывается назад (+Z) и вверх (-Y) на -28° от запястья;
     * - edge разворачивается на +28° (итого X = +90°): оба клинка идут СТРОГО ВДОЛЬ ОПУЩЕННЫХ РУК ВНИЗ (+Y)
     *   как естественное продолжение предплечий (обух сзади +Z, режущая кромка спереди -Z),
     *   и синхронно двигаются вместе с анимацией руки при ходьбе, беге и ударе.
     */
    public static void renderThirdPerson(PoseStack poseStack, SubmitNodeCollector collector, int light, int outlineColor,
                                         ItemStackRenderState base, ItemStackRenderState arm,
                                         ItemStackRenderState edge, @Nullable ItemStackRenderState edgeGlow,
                                         boolean isRight, boolean slimArms, float deploy, float lungeCharge,
                                         float heatBoost, boolean glowOnlyAfterimage, float afterimageAlpha) {
        float armT = easeOutBack(Mth.clamp(deploy / 0.68F, 0.0F, 1.0F));
        float bladeT = easeOutCubic(Mth.clamp((deploy - 0.20F) / 0.80F, 0.0F, 1.0F));
        float bladeScale = smoothstep(Mth.clamp((deploy - 0.08F) / 0.30F, 0.0F, 1.0F));

        // Под Rx(+90°): отрицательный угол X откидывает рычаг назад (+Z) и вверх (-Y) от запястья,
        // а положительный угол на лезвии выравнивает его строго вдоль руки вниз (+Y, продолжение предплечья).
        float bracketAngle = -28.0F * armT - 5.0F * lungeCharge;
        float targetBladeAngle = -bracketAngle; // итоговый угол X = +90° -> лезвие строго вдоль руки вниз (+Y)
        float bladeAngle = Mth.lerp(bladeT, -12.0F, targetBladeAngle);

        float outerX = slimArms ? 1.80F / 16.0F : 2.70F / 16.0F;

        poseStack.pushPose();
        poseStack.translate(isRight ? -outerX : outerX, 8.6F / 16.0F, 0.35F / 16.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        float scale = 0.62F;
        poseStack.scale(scale, scale, scale);

        submitSegments(poseStack, collector, light, outlineColor,
                base, arm, edge, edgeGlow,
                deploy, bracketAngle, bladeAngle, 0.0F, bladeScale,
                lungeCharge, heatBoost, glowOnlyAfterimage, afterimageAlpha);

        poseStack.popPose();
    }

    private static void submitSegments(PoseStack poseStack, SubmitNodeCollector collector, int light, int outlineColor,
                                       ItemStackRenderState base, ItemStackRenderState arm,
                                       ItemStackRenderState edge, @Nullable ItemStackRenderState edgeGlow,
                                       float deploy, float bracketAngle, float bladeAngle, float bladeYaw,
                                       float bladeScale, float lungeCharge, float heatBoost,
                                       boolean glowOnlyAfterimage, float afterimageAlpha) {
        // ===== СЕГМЕНТ 1: Основание / кожух на предплечье =====
        if (!glowOnlyAfterimage && base != null && !base.isEmpty()) {
            base.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, outlineColor);
        }

        // ===== СЕГМЕНТ 2: Откидной рычаг-кронштейн =====
        if (deploy > 0.02F) {
            poseStack.pushPose();
            poseStack.translate(0.0F, 0.55F / 16.0F, -1.05F / 16.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(bracketAngle));

            if (!glowOnlyAfterimage && arm != null && !arm.isEmpty()) {
                arm.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, outlineColor);
            }

            // ===== СЕГМЕНТ 3: Длинное лезвие + emissive кромка (для Thermal / Electric) =====
            if (bladeScale > 0.02F) {
                poseStack.pushPose();
                poseStack.translate(0.0F, 0.40F / 16.0F, 8.20F / 16.0F);
                poseStack.mulPose(Axis.XP.rotationDegrees(bladeAngle));
                if (bladeYaw != 0.0F) {
                    poseStack.mulPose(Axis.YP.rotationDegrees(bladeYaw));
                }
                poseStack.scale(1.0F, 1.0F, bladeScale);

                if (!glowOnlyAfterimage && edge != null && !edge.isEmpty()) {
                    edge.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, outlineColor);
                }

                if (edgeGlow != null && !edgeGlow.isEmpty()) {
                    float glowStrength = computeEmissiveGlow(deploy, lungeCharge, heatBoost, glowOnlyAfterimage, afterimageAlpha);
                    if (glowStrength > 0.02F) {
                        submitEmissive(poseStack, collector, edgeGlow, glowStrength);
                    }
                }
                poseStack.popPose();
            }

            poseStack.popPose();
        }
    }

    private static float computeEmissiveGlow(float deploy, float lungeCharge, float heatBoost,
                                             boolean afterimage, float afterimageAlpha) {
        float time = System.currentTimeMillis() / 1000.0F;
        float pulse = 0.88F + 0.12F * Mth.sin(time * 9.5F);
        float baseStrength = (1.55F + 1.35F * lungeCharge + 0.95F * heatBoost) * pulse * deploy;
        float cfg = SandevistanConfig.get().glowStrength;
        if (afterimage) {
            return baseStrength * afterimageAlpha * 1.4F * cfg;
        }
        return baseStrength * cfg;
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

    private static float smoothstep(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    private static float easeOutCubic(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        float inv = 1.0F - x;
        return 1.0F - inv * inv * inv;
    }

    private static float easeOutBack(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        float c1 = 1.25F;
        float c3 = c1 + 1.0F;
        float t = x - 1.0F;
        return 1.0F + c3 * t * t * t + c1 * t * t;
    }
}
