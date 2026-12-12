package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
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
 * Слой 3-го лица для всех 3 вариаций Клинков Богомола на обеих руках игрока.
 * Учитывает тип модели рук скина (SLIM / WIDE) и повторяет движения rightArm / leftArm.
 */
public class MantisBladesLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public static final RenderStateDataKey<Boolean> EQUIPPED =
            RenderStateDataKey.create(() -> "sandevistan:mantis_equipped");
    public static final RenderStateDataKey<Float> DEPLOY =
            RenderStateDataKey.create(() -> "sandevistan:mantis_deploy");
    public static final RenderStateDataKey<Float> CHARGE =
            RenderStateDataKey.create(() -> "sandevistan:mantis_charge");
    public static final RenderStateDataKey<Float> HEAT =
            RenderStateDataKey.create(() -> "sandevistan:mantis_heat");
    public static final RenderStateDataKey<ItemStackRenderState> SEG_BASE =
            RenderStateDataKey.create(() -> "sandevistan:mantis_seg_base");
    public static final RenderStateDataKey<ItemStackRenderState> SEG_ARM =
            RenderStateDataKey.create(() -> "sandevistan:mantis_seg_arm");
    public static final RenderStateDataKey<ItemStackRenderState> SEG_EDGE =
            RenderStateDataKey.create(() -> "sandevistan:mantis_seg_edge");
    public static final RenderStateDataKey<ItemStackRenderState> SEG_EDGE_GLOW =
            RenderStateDataKey.create(() -> "sandevistan:mantis_seg_edge_glow");

    public MantisBladesLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    public static void init() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) {
                @SuppressWarnings("unchecked")
                RenderLayerParent<AvatarRenderState, PlayerModel> parent =
                        (RenderLayerParent<AvatarRenderState, PlayerModel>) (Object) avatar;
                helper.register(new MantisBladesLayer(parent));
            }
        });
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state,
                       float yRot, float xRot) {
        if (!Boolean.TRUE.equals(state.getData(EQUIPPED))) return;
        boolean isAfterimage = state instanceof AfterimageRenderState;
        if (state.isInvisible && !isAfterimage) return;

        float deploy = state.getDataOrDefault(DEPLOY, 0.0F);
        if (isAfterimage && deploy <= 0.05F) return;

        float charge = state.getDataOrDefault(CHARGE, 0.0F);
        float heat = state.getDataOrDefault(HEAT, 0.0F);
        float afterimageAlpha = isAfterimage
                ? ((((AfterimageRenderState) state).afterimageColor >>> 24) & 0xFF) / 255.0F
                : 1.0F;
        boolean slimArms = state.skin != null && state.skin.model() == PlayerModelType.SLIM;

        ItemStackRenderState base = state.getData(SEG_BASE);
        ItemStackRenderState arm = state.getData(SEG_ARM);
        ItemStackRenderState edge = state.getData(SEG_EDGE);
        ItemStackRenderState edgeGlow = state.getData(SEG_EDGE_GLOW);

        PlayerModel model = getParentModel();

        // Правая рука
        if (model.rightArm.visible) {
            poseStack.pushPose();
            model.rightArm.translateAndRotate(poseStack);
            MantisBladesRenderer.renderThirdPerson(poseStack, collector, light, state.outlineColor,
                    base, arm, edge, edgeGlow,
                    true, slimArms, deploy, charge, heat, isAfterimage, afterimageAlpha);
            poseStack.popPose();
        }

        // Левая рука
        if (model.leftArm.visible) {
            poseStack.pushPose();
            model.leftArm.translateAndRotate(poseStack);
            MantisBladesRenderer.renderThirdPerson(poseStack, collector, light, state.outlineColor,
                    base, arm, edge, edgeGlow,
                    false, slimArms, deploy, charge, heat, isAfterimage, afterimageAlpha);
            poseStack.popPose();
        }
    }
}
