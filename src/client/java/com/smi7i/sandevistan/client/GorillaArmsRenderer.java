package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.math.Axis;
import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.ModItems;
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
import org.jetbrains.annotations.Nullable;

/**
 * Единый рендерер 3D-накладок предплечья, боковых гидропоршней и усиленных кастетов
 * для всех 3 вариаций Рук гориллы (1-е и 3-е лицо, с учётом slim/wide рук и emissive-свечения).
 */
public final class GorillaArmsRenderer {
    private static final int FULL_BRIGHT = 15728880;

    private static final Map<Identifier, ItemStack> TEMPLATE_STACKS = new HashMap<>();

    private static final ItemStackRenderState FP_GAUNTLET = new ItemStackRenderState();
    private static final ItemStackRenderState FP_GLOW = new ItemStackRenderState();

    private GorillaArmsRenderer() {}

    public static ItemStack templateStack(Identifier modelId) {
        return TEMPLATE_STACKS.computeIfAbsent(modelId, id -> {
            ItemStack stack = new ItemStack(ModItems.GORILLA_ARMS);
            stack.set(DataComponents.ITEM_MODEL, id);
            return stack;
        });
    }

    /** Отрисовка накладки, гидропоршней и кастета на руке от 1-го лица. */
    public static void renderFirstPerson(PoseStack poseStack, SubmitNodeCollector collector, int light,
                                         LivingEntity entity, GorillaVariant variant, boolean isRight,
                                         float chargeRatio, float impactPulse) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForLiving(FP_GAUNTLET, templateStack(variant.gauntletModel), ItemDisplayContext.NONE, entity);
        if (variant.hasGlow && variant.gauntletGlowModel != null) {
            mc.getItemModelResolver().updateForLiving(FP_GLOW, templateStack(variant.gauntletGlowModel), ItemDisplayContext.NONE, entity);
        } else {
            FP_GLOW.clear();
        }

        boolean slim = entity instanceof AbstractClientPlayer acp
                && acp.getSkin().model() == PlayerModelType.SLIM;

        poseStack.pushPose();
        // Пивот руки PlayerModel: (-5/16, 2/16, 0) для правой, (+5/16, 2/16, 0) для левой
        // AvatarRenderer.renderHand поворачивает rightArm.zRot = +0.1F, leftArm.zRot = -0.1F — повторяем этот угол!
        poseStack.translate(isRight ? -5.0F / 16.0F : 5.0F / 16.0F, 2.0F / 16.0F, 0.0F);
        poseStack.mulPose(Axis.ZP.rotation(isRight ? 0.1F : -0.1F));
        renderOnArm(poseStack, collector, light, 0,
                FP_GAUNTLET, variant.hasGlow ? FP_GLOW : null,
                isRight, slim, chargeRatio, impactPulse, false, 1.0F);
        poseStack.popPose();
    }

    /**
     * Общая посадка накладки Рук гориллы на руку PlayerModel (используется и в 1-м, и в 3-м лице).
     * Широкий скин (Steve): центр руки по X = ±1/16, ширина 4 px -> scaleX = 1.0.
     * Узкий скин (Alex/slim): центр руки по X = ±0.5/16, ширина 3 px -> scaleX = 0.78.
     */
    public static void renderOnArm(PoseStack poseStack, SubmitNodeCollector collector, int light, int outlineColor,
                                   ItemStackRenderState gauntlet, @Nullable ItemStackRenderState glow,
                                   boolean isRight, boolean slimArms, float chargeRatio, float impactPulse,
                                   boolean glowOnlyAfterimage, float afterimageAlpha) {
        float centerX = (slimArms ? 0.5F : 1.0F) / 16.0F;
        float sx = slimArms ? 0.78F : 1.0F;

        poseStack.pushPose();
        // Совмещаем центр модели (8,8,8) с предплечьем и переворачиваем по ZP(180°):
        // +Y модели (верх предплечья) -> -Y руки (к локтю), -Y модели (кастеты) -> +Y руки (на кисть/кулак)
        poseStack.translate(isRight ? -centerX : centerX, 6.2F / 16.0F, 0.0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        poseStack.scale(sx, 1.0F, 1.0F);

        if (!glowOnlyAfterimage && gauntlet != null && !gauntlet.isEmpty()) {
            gauntlet.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, outlineColor);
        }

        if (glow != null && !glow.isEmpty()) {
            float strength = computeGlow(chargeRatio, impactPulse, glowOnlyAfterimage, afterimageAlpha);
            if (strength > 0.02F) {
                submitEmissive(poseStack, collector, glow, strength);
            }
        }

        poseStack.popPose();
    }

    private static float computeGlow(float chargeRatio, float impactPulse, boolean afterimage, float afterimageAlpha) {
        float time = System.currentTimeMillis() / 1000.0F;
        float pulse = chargeRatio >= 0.99F
                ? (0.78F + 0.22F * Mth.sin(time * 18.0F))
                : (0.90F + 0.10F * Mth.sin(time * 6.5F));
        float base = (0.65F + 2.35F * chargeRatio + 1.15F * impactPulse) * pulse;
        float cfg = SandevistanConfig.get().glowStrength;
        return afterimage ? base * afterimageAlpha * 1.4F * cfg : base * cfg;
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
