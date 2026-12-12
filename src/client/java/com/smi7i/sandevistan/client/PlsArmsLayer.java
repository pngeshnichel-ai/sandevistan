package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smi7i.sandevistan.PlsVariant;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.player.PlayerModelType;

/**
 * Слой 3-го лица для 3-сегментной модели «Системы запуска снарядов» (PLS) и «Ручной пушки Мейна»:
 * показывает закрытое предплечье в покое и плавно открывает створку с выдвижением ствола при активации [C].
 */
public class PlsArmsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public static final RenderStateDataKey<Boolean> EQUIPPED =
            RenderStateDataKey.create(() -> "sandevistan:pls_equipped");
    public static final RenderStateDataKey<Boolean> RIGHT_ARM =
            RenderStateDataKey.create(() -> "sandevistan:pls_right_arm");
    public static final RenderStateDataKey<Float> DEPLOY =
            RenderStateDataKey.create(() -> "sandevistan:pls_deploy");
    public static final RenderStateDataKey<Float> CHARGE =
            RenderStateDataKey.create(() -> "sandevistan:pls_charge");
    public static final RenderStateDataKey<Float> RECOIL =
            RenderStateDataKey.create(() -> "sandevistan:pls_recoil");
    public static final RenderStateDataKey<PlsVariant> VARIANT =
            RenderStateDataKey.create(() -> "sandevistan:pls_variant");

    public static final RenderStateDataKey<ItemStackRenderState> SEG_BASE =
            RenderStateDataKey.create(() -> "sandevistan:pls_seg_base");
    public static final RenderStateDataKey<ItemStackRenderState> SEG_BASE_GLOW =
            RenderStateDataKey.create(() -> "sandevistan:pls_seg_base_glow");
    public static final RenderStateDataKey<ItemStackRenderState> SEG_HATCH =
            RenderStateDataKey.create(() -> "sandevistan:pls_seg_hatch");
    public static final RenderStateDataKey<ItemStackRenderState> SEG_HATCH_GLOW =
            RenderStateDataKey.create(() -> "sandevistan:pls_seg_hatch_glow");
    public static final RenderStateDataKey<ItemStackRenderState> SEG_BARREL =
            RenderStateDataKey.create(() -> "sandevistan:pls_seg_barrel");
    public static final RenderStateDataKey<ItemStackRenderState> SEG_BARREL_GLOW =
            RenderStateDataKey.create(() -> "sandevistan:pls_seg_barrel_glow");

    public PlsArmsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    public static void init() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) {
                @SuppressWarnings("unchecked")
                RenderLayerParent<AvatarRenderState, PlayerModel> parent =
                        (RenderLayerParent<AvatarRenderState, PlayerModel>) (Object) avatar;
                helper.register(new PlsArmsLayer(parent));
            }
        });
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float yRot, float xRot) {
        if (!Boolean.TRUE.equals(state.getData(EQUIPPED))) return;
        boolean isAfterimage = state instanceof AfterimageRenderState;
        if (state.isInvisible && !isAfterimage) return;

        PlsVariant variant = state.getData(VARIANT);
        if (variant == null) return;

        ItemStackRenderState base = state.getData(SEG_BASE);
        ItemStackRenderState baseGlow = state.getData(SEG_BASE_GLOW);
        ItemStackRenderState hatch = state.getData(SEG_HATCH);
        ItemStackRenderState hatchGlow = state.getData(SEG_HATCH_GLOW);
        ItemStackRenderState barrel = state.getData(SEG_BARREL);
        ItemStackRenderState barrelGlow = state.getData(SEG_BARREL_GLOW);

        boolean isRight = !Boolean.FALSE.equals(state.getData(RIGHT_ARM));
        float deploy = state.getDataOrDefault(DEPLOY, 0.0F);
        float charge = state.getDataOrDefault(CHARGE, 0.0F);
        float recoil = state.getDataOrDefault(RECOIL, 0.0F);
        float afterimageAlpha = isAfterimage
                ? ((((AfterimageRenderState) state).afterimageColor >>> 24) & 0xFF) / 255.0F
                : 1.0F;
        boolean slimArms = state.skin != null && state.skin.model() == PlayerModelType.SLIM;

        PlayerModel model = getParentModel();
        var arm = isRight ? model.rightArm : model.leftArm;
        if (!arm.visible) return;

        poseStack.pushPose();
        arm.translateAndRotate(poseStack);
        PlsArmsRenderer.renderOnArm(poseStack, collector, light, state.outlineColor,
                base, baseGlow, hatch, hatchGlow, barrel, barrelGlow,
                variant, isRight, slimArms, deploy, charge, recoil, isAfterimage, afterimageAlpha);
        poseStack.popPose();
    }
}
