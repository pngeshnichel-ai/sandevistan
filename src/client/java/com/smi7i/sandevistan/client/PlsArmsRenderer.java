package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.PlsVariant;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 3-сегментный анимированный 3D-рендерер «Системы запуска снарядов» (PLS) и «Ручной пушки Мейна» (16×16):
 * 1) BASE   — корпус предплечья, радиальный барабан, нижний энергошланг и кибер-кисть;
 * 2) HATCH  — верхняя бронестворка, плавно откидывающаяся назад на шарнире при открытии [C];
 * 3) BARREL — выдвижной откидной ствол с гидроштоками, появляющийся из отсека и откатывающийся при отдаче.
 * Все 3 сегмента поддерживают 16×16 emissive-маски свечения (как у Рук Гориллы и Клинков Богомола).
 */
public final class PlsArmsRenderer {
    private static final int FULL_BRIGHT = 15728880;

    private static final Map<String, ItemStack> TEMPLATE_STACKS = new HashMap<>();

    private static final ItemStackRenderState FP_BASE = new ItemStackRenderState();
    private static final ItemStackRenderState FP_BASE_GLOW = new ItemStackRenderState();
    private static final ItemStackRenderState FP_HATCH = new ItemStackRenderState();
    private static final ItemStackRenderState FP_HATCH_GLOW = new ItemStackRenderState();
    private static final ItemStackRenderState FP_BARREL = new ItemStackRenderState();
    private static final ItemStackRenderState FP_BARREL_GLOW = new ItemStackRenderState();

    private PlsArmsRenderer() {}

    public static ItemStack segmentStack(PlsVariant variant, String part, boolean glow) {
        String key = variantKey(variant) + "_" + part + (glow ? "_glow" : "");
        return TEMPLATE_STACKS.computeIfAbsent(key, k -> {
            ItemStack stack = new ItemStack(itemFor(variant));
            stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("sandevistan", "pls_arm_" + k));
            return stack;
        });
    }

    private static String variantKey(PlsVariant variant) {
        return switch (variant) {
            case PHYSICAL -> "physical";
            case THERMAL -> "thermal";
            case ELECTRIC -> "electric";
            case MAINE -> "maine";
        };
    }

    private static Item itemFor(PlsVariant variant) {
        return switch (variant) {
            case PHYSICAL -> ModItems.PLS_PHYSICAL;
            case THERMAL -> ModItems.PLS_THERMAL;
            case ELECTRIC -> ModItems.PLS_ELECTRIC;
            case MAINE -> ModItems.PLS_MAINE;
        };
    }

    /** Отрисовка 3-сегментной пусковой установки на руке от 1-го лица. */
    public static void renderFirstPerson(PoseStack poseStack, SubmitNodeCollector collector, int light,
                                         LivingEntity entity, PlsVariant variant, boolean isRight,
                                         float deploy, float charge, float recoil) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemModelResolver().updateForLiving(FP_BASE, segmentStack(variant, "base", false), ItemDisplayContext.NONE, entity);
        mc.getItemModelResolver().updateForLiving(FP_BASE_GLOW, segmentStack(variant, "base", true), ItemDisplayContext.NONE, entity);
        mc.getItemModelResolver().updateForLiving(FP_HATCH, segmentStack(variant, "hatch", false), ItemDisplayContext.NONE, entity);
        mc.getItemModelResolver().updateForLiving(FP_HATCH_GLOW, segmentStack(variant, "hatch", true), ItemDisplayContext.NONE, entity);
        if (deploy > 0.02F) {
            mc.getItemModelResolver().updateForLiving(FP_BARREL, segmentStack(variant, "barrel", false), ItemDisplayContext.NONE, entity);
            mc.getItemModelResolver().updateForLiving(FP_BARREL_GLOW, segmentStack(variant, "barrel", true), ItemDisplayContext.NONE, entity);
        } else {
            FP_BARREL.clear();
            FP_BARREL_GLOW.clear();
        }

        boolean slim = entity instanceof AbstractClientPlayer acp
                && acp.getSkin().model() == PlayerModelType.SLIM;

        poseStack.pushPose();
        poseStack.translate(isRight ? -5.0F / 16.0F : 5.0F / 16.0F, 2.0F / 16.0F, 0.0F);
        poseStack.mulPose(Axis.ZP.rotation(isRight ? 0.1F : -0.1F));
        renderOnArm(poseStack, collector, light, 0,
                FP_BASE, FP_BASE_GLOW, FP_HATCH, FP_HATCH_GLOW,
                deploy > 0.02F ? FP_BARREL : null, deploy > 0.02F ? FP_BARREL_GLOW : null,
                variant, isRight, slim, deploy, charge, recoil, false, 1.0F);
        poseStack.popPose();
    }

    /**
     * Общая анимированная сборка предплечья PLS на руке PlayerModel (1-е и 3-е лицо, wide/slim скин):
     * - deploy = 0.0: створка закрыта заподлицо, ствол полностью убран внутрь;
     * - deploy -> 1.0: створка откидывается вверх-назад, из отсека выдвигается и фиксируется ствол.
     */
    public static void renderOnArm(PoseStack poseStack, SubmitNodeCollector collector, int light, int outlineColor,
                                   @Nullable ItemStackRenderState base, @Nullable ItemStackRenderState baseGlow,
                                   @Nullable ItemStackRenderState hatch, @Nullable ItemStackRenderState hatchGlow,
                                   @Nullable ItemStackRenderState barrel, @Nullable ItemStackRenderState barrelGlow,
                                   PlsVariant variant, boolean isRight, boolean slimArms,
                                   float deploy, float charge, float recoil,
                                   boolean afterimage, float afterimageAlpha) {
        float centerX = (slimArms ? 0.5F : 1.0F) / 16.0F;
        float sx = slimArms ? 0.78F : 1.0F;
        boolean maine = variant == PlsVariant.MAINE;
        float glowStrength = computeGlow(deploy, charge, recoil, afterimage, afterimageAlpha);

        poseStack.pushPose();
        poseStack.translate(isRight ? -centerX : centerX, 6.2F / 16.0F, 0.0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        poseStack.scale(sx, 1.0F, 1.0F);

        // ===== СЕГМЕНТ 1: Корпус предплечья, радиальный барабан и кибер-кисть =====
        submitPart(poseStack, collector, light, outlineColor, base, baseGlow, glowStrength, afterimage);

        // ===== СЕГМЕНТ 2: Верхняя откидная бронестворка (открывается в первой фазе deploy) =====
        float hatchT = easeOutCubic(Mth.clamp(deploy / 0.55F, 0.0F, 1.0F));
        poseStack.pushPose();
        if (hatchT > 0.001F) {
            // Шарнир створки у переднего края радиального барабана (модель: y=10.6, z=5.1)
            float hy = (maine ? 2.75F : 2.60F) / 16.0F;
            float hz = (maine ? -3.05F : -2.90F) / 16.0F;
            poseStack.translate(0.0F, hy, hz);
            poseStack.translate(0.0F, (0.45F / 16.0F) * hatchT, (-0.25F / 16.0F) * hatchT);
            poseStack.mulPose(Axis.XP.rotationDegrees((maine ? 78.0F : 72.0F) * hatchT));
            poseStack.translate(0.0F, -hy, -hz);
        }
        submitPart(poseStack, collector, light, outlineColor, hatch, hatchGlow, glowStrength, afterimage);
        poseStack.popPose();

        // ===== СЕГМЕНТ 3: Выдвижной откидной ствол (появляется и фиксируется во второй фазе deploy) =====
        if (deploy > 0.05F) {
            float barrelT = easeOutBack(Mth.clamp((deploy - 0.16F) / 0.84F, 0.0F, 1.0F));
            float barrelScale = smoothstep(Mth.clamp((deploy - 0.06F) / 0.24F, 0.0F, 1.0F));

            float by = (maine ? 2.55F : 2.40F) / 16.0F;
            float bz = (maine ? -2.75F : -2.60F) / 16.0F;

            poseStack.pushPose();
            poseStack.translate(0.0F, by, bz);
            // Выдвижение ствола наружу (-Z) и вперёд (-Y), плюс механический откат назад (+Y) при отдаче выстрела
            float outZ = (maine ? -1.05F : -0.82F) / 16.0F * barrelT;
            float slideY = (-0.50F / 16.0F) * barrelT + (1.75F / 16.0F) * recoil;
            poseStack.translate(0.0F, slideY, outZ);
            poseStack.mulPose(Axis.XP.rotationDegrees((maine ? 13.0F : 10.0F) * barrelT + 6.5F * recoil));
            poseStack.scale(1.0F, barrelScale, barrelScale);
            poseStack.translate(0.0F, -by, -bz);

            submitPart(poseStack, collector, light, outlineColor, barrel, barrelGlow, glowStrength, afterimage);

            // Дульный заряд / вспышка внутри дульного среза ствола при зарядке или отдаче
            float chargeIntensity = Mth.clamp(charge * 0.95F + recoil * 0.85F, 0.0F, 1.0F) * barrelScale;
            if (chargeIntensity > 0.03F) {
                float time = System.currentTimeMillis() / 1000.0F;
                float alphaMult = afterimage ? afterimageAlpha * 0.85F : 1.0F;
                float pulse = 1.0F + 0.18F * Mth.sin(time * 28.0F) * (charge >= 0.98F ? 1.35F : 0.65F);
                float r = (maine ? 0.078F : 0.058F) * (0.50F + 0.65F * chargeIntensity) * pulse;
                float yMuzzle = (maine ? -4.9F : -3.9F) / 16.0F;
                float zMuzzle = (maine ? -3.45F : -3.20F) / 16.0F;
                int auraCol = HoloUi.argb(0.55F * chargeIntensity * alphaMult, variant.primaryColor);
                int coreCol = HoloUi.argb(0.92F * chargeIntensity * alphaMult, variant.glowColor);

                collector.submitCustomGeometry(poseStack, GlowRender.eyes(), (pose, buf) -> {
                    drawGlowBox(buf, pose, -r, yMuzzle - r * 1.10F, zMuzzle - r,
                            r, yMuzzle + r * 0.80F, zMuzzle + r, auraCol);
                    drawGlowBox(buf, pose, -r * 0.55F, yMuzzle - r * 0.60F, zMuzzle - r * 0.55F,
                            r * 0.55F, yMuzzle + r * 0.45F, zMuzzle + r * 0.55F, coreCol);
                });
            }

            poseStack.popPose();
        }

        poseStack.popPose();
    }

    private static void submitPart(PoseStack poseStack, SubmitNodeCollector collector, int light, int outlineColor,
                                   @Nullable ItemStackRenderState part, @Nullable ItemStackRenderState glow,
                                   float glowStrength, boolean afterimage) {
        if (!afterimage && part != null && !part.isEmpty()) {
            part.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, outlineColor);
        }
        if (glow != null && !glow.isEmpty() && glowStrength > 0.02F) {
            submitEmissive(poseStack, collector, glow, glowStrength);
        }
    }

    private static float computeGlow(float deploy, float charge, float recoil, boolean afterimage, float afterimageAlpha) {
        float time = System.currentTimeMillis() / 1000.0F;
        float pulse = charge >= 0.99F
                ? (0.76F + 0.24F * Mth.sin(time * 18.0F))
                : (0.90F + 0.10F * Mth.sin(time * 6.0F));
        float base = (0.55F + 0.45F * deploy + 1.95F * charge + 1.15F * recoil) * pulse;
        float cfg = SandevistanConfig.get().glowStrength;
        return afterimage ? base * afterimageAlpha * 1.35F * cfg : base * cfg;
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

    private static void drawGlowBox(VertexConsumer b, PoseStack.Pose p,
                                    float x0, float y0, float z0, float x1, float y1, float z1, int col) {
        quad(b, p, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, col);
        quad(b, p, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, col);
        quad(b, p, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, col);
        quad(b, p, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, col);
        quad(b, p, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, col);
        quad(b, p, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, col);
    }

    private static void quad(VertexConsumer b, PoseStack.Pose p,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, int col) {
        GlowRender.vertex(b, p, x0, y0, z0, col);
        GlowRender.vertex(b, p, x1, y1, z1, col);
        GlowRender.vertex(b, p, x2, y2, z2, col);
        GlowRender.vertex(b, p, x3, y3, z3, col);
    }
}
