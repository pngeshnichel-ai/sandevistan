package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smi7i.sandevistan.MonowireVariant;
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
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Слой 3-го лица для всех 3 вариаций Моноструны:
 * компактные запястные катушки-эмиттеры на обеих руках + тонкая светящаяся нить при активации.
 */
public class MonowireLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public static final RenderStateDataKey<Boolean> EQUIPPED =
            RenderStateDataKey.create(() -> "sandevistan:monowire_equipped");
    public static final RenderStateDataKey<Float> DEPLOY =
            RenderStateDataKey.create(() -> "sandevistan:monowire_deploy");
    public static final RenderStateDataKey<Float> CHARGE =
            RenderStateDataKey.create(() -> "sandevistan:monowire_charge");
    public static final RenderStateDataKey<MonowireVariant> VARIANT =
            RenderStateDataKey.create(() -> "sandevistan:monowire_variant");
    public static final RenderStateDataKey<ItemStackRenderState> EMITTER =
            RenderStateDataKey.create(() -> "sandevistan:monowire_emitter");
    public static final RenderStateDataKey<ItemStackRenderState> EMITTER_GLOW =
            RenderStateDataKey.create(() -> "sandevistan:monowire_emitter_glow");

    public MonowireLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    public static void init() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatar) {
                @SuppressWarnings("unchecked")
                RenderLayerParent<AvatarRenderState, PlayerModel> parent =
                        (RenderLayerParent<AvatarRenderState, PlayerModel>) (Object) avatar;
                helper.register(new MonowireLayer(parent));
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

        float charge = state.getDataOrDefault(CHARGE, 1.0F);
        MonowireVariant variant = state.getData(VARIANT);
        if (variant == null) variant = MonowireVariant.PHYSICAL;

        float afterimageAlpha = isAfterimage
                ? ((((AfterimageRenderState) state).afterimageColor >>> 24) & 0xFF) / 255.0F
                : 1.0F;
        boolean slimArms = state.skin != null && state.skin.model() == PlayerModelType.SLIM;

        ItemStackRenderState emitter = state.getData(EMITTER);
        ItemStackRenderState emitterGlow = state.getData(EMITTER_GLOW);
        PlayerModel model = getParentModel();

        // Инвертируем базовую матрицу модели, чтобы перевести захваченные позиции сопел в локальное пространство тела
        Matrix4f invRoot = new Matrix4f(poseStack.last().pose()).invert();
        Vec3 rightWristLocal = null;
        Vec3 leftWristLocal = null;

        if (model.rightArm.visible) {
            poseStack.pushPose();
            model.rightArm.translateAndRotate(poseStack);
            Vec3 worldPt = MonowireRenderer.renderOnArm(poseStack, collector, light, state.outlineColor,
                    emitter, emitterGlow, true, slimArms, deploy, charge, isAfterimage, afterimageAlpha, deploy > 0.05F);
            if (worldPt != null) rightWristLocal = toLocal(invRoot, worldPt);
            poseStack.popPose();
        }

        if (model.leftArm.visible) {
            poseStack.pushPose();
            model.leftArm.translateAndRotate(poseStack);
            Vec3 worldPt = MonowireRenderer.renderOnArm(poseStack, collector, light, state.outlineColor,
                    emitter, emitterGlow, false, slimArms, deploy, charge, isAfterimage, afterimageAlpha, deploy > 0.05F);
            if (worldPt != null) leftWristLocal = toLocal(invRoot, worldPt);
            poseStack.popPose();
        }

        // Светящаяся Моноструна между запястьями и хлыст из правой катушки при активации
        if (deploy > 0.05F && (rightWristLocal != null || leftWristLocal != null)) {
            MonowireRenderer.renderThirdPersonFilament(poseStack, collector, variant,
                    leftWristLocal, rightWristLocal, deploy, charge, isAfterimage, afterimageAlpha);
        }
    }

    private static Vec3 toLocal(Matrix4f invRoot, Vec3 pt) {
        Vector4f v = new Vector4f((float) pt.x, (float) pt.y, (float) pt.z, 1.0F).mul(invRoot);
        return new Vec3(v.x, v.y, v.z);
    }
}
