package com.smi7i.sandevistan.client.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.math.Axis;
import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.MonowireVariant;
import com.smi7i.sandevistan.PlsVariant;
import com.smi7i.sandevistan.client.GorillaArmsRenderer;
import com.smi7i.sandevistan.client.MantisBladesRenderer;
import com.smi7i.sandevistan.client.MonowireRenderer;
import com.smi7i.sandevistan.client.PlsArmsRenderer;
import com.smi7i.sandevistan.client.SandevistanConfig;
import com.smi7i.sandevistan.mixin.client.ItemStackRenderStateAccessor;
import com.smi7i.sandevistan.mixin.client.LayerRenderStateInvoker;
import com.smi7i.sandevistan.mob.CyberLoadoutCarrier;
import com.smi7i.sandevistan.mob.MobArmImplant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.item.ItemModelResolver;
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
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Универсальный 3D-слой киберимплантов для мобов (Мальстрём, Арасака, Киберпсих):
 * - Руки: Система запуска снарядов (PLS), Клинки Богомола (обе руки), Руки Гориллы (обе руки),
 *   Моноструна + светящаяся лазерная нить (обе руки);
 * - Спина: 3D-модель Сандевистана / Экспериментального Сандевистана Дэвида вдоль позвоночника со свечением.
 */
public class MobPlsArmLayer extends RenderLayer<CyberMobRenderState, HumanoidModel<CyberMobRenderState>> {
    private static final int FULL_BRIGHT = 15728880;
    private static final Identifier SANDY_GLOW = Identifier.fromNamespaceAndPath("sandevistan", "sandevistan_glow");
    private static final Identifier SANDY_DAVID_GLOW = Identifier.fromNamespaceAndPath("sandevistan", "sandevistan_david_glow");

    private static ItemStack cachedSandy;
    private static ItemStack cachedSandyGlow;
    private static ItemStack cachedDavid;
    private static ItemStack cachedDavidGlow;

    private static final class DeployAnim {
        float prev;
        float cur;
        long lastTick;
    }

    private static final Map<Integer, DeployAnim> ANIMS = new HashMap<>();

    public MobPlsArmLayer(RenderLayerParent<CyberMobRenderState, HumanoidModel<CyberMobRenderState>> parent) {
        super(parent);
    }

    public static void clearAnims() {
        ANIMS.clear();
    }

    /** Извлекает 3D-модели всех надетых на моба имплантов рук и спины. */
    public static void extractCyberwareState(LivingEntity entity, CyberLoadoutCarrier carrier,
                                             CyberMobRenderState state, float partialTicks) {
        MobArmImplant arm = carrier.getArmImplant();
        state.armImplant = arm;
        state.armCharge = carrier.getArmChargeProgress();
        state.armPulse = carrier.getArmActionPulse();

        long now = entity.level().getGameTime();
        DeployAnim anim = ANIMS.computeIfAbsent(entity.getId(), k -> {
            DeployAnim a = new DeployAnim();
            float init = carrier.isArmDeployed() ? 1.0F : 0.0F;
            a.prev = init;
            a.cur = init;
            a.lastTick = now;
            return a;
        });

        if (now != anim.lastTick) {
            anim.prev = anim.cur;
            float target = carrier.isArmDeployed() ? 1.0F : 0.0F;
            if (anim.cur < target) {
                anim.cur = Math.min(target, anim.cur + 0.16F);
            } else if (anim.cur > target) {
                anim.cur = Math.max(target, anim.cur - 0.14F);
            }
            anim.lastTick = now;
        }
        float deploy = Mth.lerp(partialTicks, anim.prev, anim.cur);
        state.armDeploy = deploy;

        ItemModelResolver resolver = Minecraft.getInstance().getItemModelResolver();
        state.seg1.clear();
        state.seg1Glow.clear();
        state.seg2.clear();
        state.seg2Glow.clear();
        state.seg3.clear();
        state.seg3Glow.clear();

        if (arm != null) {
            switch (arm) {
                case PLS -> {
                    PlsVariant v = carrier.getPlsVariant();
                    state.plsVariant = v;
                    resolver.updateForLiving(state.seg1, PlsArmsRenderer.segmentStack(v, "base", false), ItemDisplayContext.NONE, entity);
                    resolver.updateForLiving(state.seg1Glow, PlsArmsRenderer.segmentStack(v, "base", true), ItemDisplayContext.NONE, entity);
                    resolver.updateForLiving(state.seg2, PlsArmsRenderer.segmentStack(v, "hatch", false), ItemDisplayContext.NONE, entity);
                    resolver.updateForLiving(state.seg2Glow, PlsArmsRenderer.segmentStack(v, "hatch", true), ItemDisplayContext.NONE, entity);
                    if (deploy > 0.02F) {
                        resolver.updateForLiving(state.seg3, PlsArmsRenderer.segmentStack(v, "barrel", false), ItemDisplayContext.NONE, entity);
                        resolver.updateForLiving(state.seg3Glow, PlsArmsRenderer.segmentStack(v, "barrel", true), ItemDisplayContext.NONE, entity);
                    }
                }
                case MANTIS -> {
                    MantisVariant v = carrier.getMantisVariant();
                    state.mantisVariant = v;
                    resolver.updateForLiving(state.seg1, MantisBladesRenderer.templateStack(v.baseModel), ItemDisplayContext.NONE, entity);
                    if (deploy > 0.02F) {
                        resolver.updateForLiving(state.seg2, MantisBladesRenderer.templateStack(v.armModel), ItemDisplayContext.NONE, entity);
                        resolver.updateForLiving(state.seg3, MantisBladesRenderer.templateStack(v.edgeModel), ItemDisplayContext.NONE, entity);
                        if (v.hasGlow && v.edgeGlowModel != null) {
                            resolver.updateForLiving(state.seg3Glow, MantisBladesRenderer.templateStack(v.edgeGlowModel), ItemDisplayContext.NONE, entity);
                        }
                    }
                }
                case GORILLA -> {
                    GorillaVariant v = carrier.getGorillaVariant();
                    state.gorillaVariant = v;
                    resolver.updateForLiving(state.seg1, GorillaArmsRenderer.templateStack(v.gauntletModel), ItemDisplayContext.NONE, entity);
                    if (v.hasGlow && v.gauntletGlowModel != null) {
                        resolver.updateForLiving(state.seg1Glow, GorillaArmsRenderer.templateStack(v.gauntletGlowModel), ItemDisplayContext.NONE, entity);
                    }
                }
                case MONOWIRE -> {
                    MonowireVariant v = carrier.getMonowireVariant();
                    state.monowireVariant = v;
                    resolver.updateForLiving(state.seg1, MonowireRenderer.templateStack(v.emitterModel), ItemDisplayContext.NONE, entity);
                    resolver.updateForLiving(state.seg1Glow, MonowireRenderer.templateStack(v.emitterGlowModel), ItemDisplayContext.NONE, entity);
                }
            }
        }

        // 3D Сандевистан на спине
        MobArmImplant.BackImplant back = carrier.getBackImplant();
        state.backImplant = back;
        state.backImplantActive = carrier.isBackImplantActive();
        state.backItem.clear();
        state.backGlow.clear();
        if (back == MobArmImplant.BackImplant.SANDEVISTAN) {
            ensureBackTemplates();
            resolver.updateForLiving(state.backItem, cachedSandy, ItemDisplayContext.NONE, entity);
            resolver.updateForLiving(state.backGlow, cachedSandyGlow, ItemDisplayContext.NONE, entity);
        } else if (back == MobArmImplant.BackImplant.SANDEVISTAN_DAVID) {
            ensureBackTemplates();
            resolver.updateForLiving(state.backItem, cachedDavid, ItemDisplayContext.NONE, entity);
            resolver.updateForLiving(state.backGlow, cachedDavidGlow, ItemDisplayContext.NONE, entity);
        }
    }

    private static void ensureBackTemplates() {
        if (cachedSandy == null) {
            cachedSandy = new ItemStack(ModItems.SANDEVISTAN);
            cachedSandyGlow = new ItemStack(ModItems.SANDEVISTAN);
            cachedSandyGlow.set(DataComponents.ITEM_MODEL, SANDY_GLOW);
            cachedDavid = new ItemStack(ModItems.SANDEVISTAN_DAVID);
            cachedDavidGlow = new ItemStack(ModItems.SANDEVISTAN_DAVID);
            cachedDavidGlow.set(DataComponents.ITEM_MODEL, SANDY_DAVID_GLOW);
        }
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       CyberMobRenderState state, float yRot, float xRot) {
        if (state.isInvisible) return;
        HumanoidModel<CyberMobRenderState> model = this.getParentModel();

        // 1. Рендер 3D-импланта рук
        if (state.armImplant != null) {
            switch (state.armImplant) {
                case PLS -> {
                    if (state.plsVariant != null && model.rightArm.visible) {
                        poseStack.pushPose();
                        model.rightArm.translateAndRotate(poseStack);
                        PlsArmsRenderer.renderOnArm(
                                poseStack, collector, packedLight, state.outlineColor,
                                state.seg1, state.seg1Glow,
                                state.seg2, state.seg2Glow,
                                state.armDeploy > 0.02F ? state.seg3 : null,
                                state.armDeploy > 0.02F ? state.seg3Glow : null,
                                state.plsVariant, true, false,
                                state.armDeploy, state.armCharge, state.armPulse,
                                false, 1.0F
                        );
                        poseStack.popPose();
                    }
                }
                case MANTIS -> {
                    if (model.rightArm.visible) {
                        poseStack.pushPose();
                        model.rightArm.translateAndRotate(poseStack);
                        MantisBladesRenderer.renderThirdPerson(
                                poseStack, collector, packedLight, state.outlineColor,
                                state.seg1, state.seg2, state.seg3, state.seg3Glow,
                                true, false, state.armDeploy, state.armCharge, state.armPulse,
                                false, 1.0F
                        );
                        poseStack.popPose();
                    }
                    if (model.leftArm.visible) {
                        poseStack.pushPose();
                        model.leftArm.translateAndRotate(poseStack);
                        MantisBladesRenderer.renderThirdPerson(
                                poseStack, collector, packedLight, state.outlineColor,
                                state.seg1, state.seg2, state.seg3, state.seg3Glow,
                                false, false, state.armDeploy, state.armCharge, state.armPulse,
                                false, 1.0F
                        );
                        poseStack.popPose();
                    }
                }
                case GORILLA -> {
                    if (model.rightArm.visible) {
                        poseStack.pushPose();
                        model.rightArm.translateAndRotate(poseStack);
                        GorillaArmsRenderer.renderOnArm(
                                poseStack, collector, packedLight, state.outlineColor,
                                state.seg1, state.seg1Glow,
                                true, false, state.armCharge, state.armPulse,
                                false, 1.0F
                        );
                        poseStack.popPose();
                    }
                    if (model.leftArm.visible) {
                        poseStack.pushPose();
                        model.leftArm.translateAndRotate(poseStack);
                        GorillaArmsRenderer.renderOnArm(
                                poseStack, collector, packedLight, state.outlineColor,
                                state.seg1, state.seg1Glow,
                                false, false, state.armCharge, state.armPulse,
                                false, 1.0F
                        );
                        poseStack.popPose();
                    }
                }
                case MONOWIRE -> {
                    MonowireVariant mv = state.monowireVariant != null ? state.monowireVariant : MonowireVariant.PHYSICAL;
                    Matrix4f invRoot = new Matrix4f(poseStack.last().pose()).invert();
                    Vec3 rightLocal = null;
                    Vec3 leftLocal = null;

                    if (model.rightArm.visible) {
                        poseStack.pushPose();
                        model.rightArm.translateAndRotate(poseStack);
                        Vec3 pt = MonowireRenderer.renderOnArm(
                                poseStack, collector, packedLight, state.outlineColor,
                                state.seg1, state.seg1Glow,
                                true, false, state.armDeploy, Math.max(0.75F, state.armCharge),
                                false, 1.0F, state.armDeploy > 0.05F
                        );
                        if (pt != null) rightLocal = toLocal(invRoot, pt);
                        poseStack.popPose();
                    }
                    if (model.leftArm.visible) {
                        poseStack.pushPose();
                        model.leftArm.translateAndRotate(poseStack);
                        Vec3 pt = MonowireRenderer.renderOnArm(
                                poseStack, collector, packedLight, state.outlineColor,
                                state.seg1, state.seg1Glow,
                                false, false, state.armDeploy, Math.max(0.75F, state.armCharge),
                                false, 1.0F, state.armDeploy > 0.05F
                        );
                        if (pt != null) leftLocal = toLocal(invRoot, pt);
                        poseStack.popPose();
                    }
                    if (state.armDeploy > 0.05F && (rightLocal != null || leftLocal != null)) {
                        MonowireRenderer.renderThirdPersonFilament(
                                poseStack, collector, mv, leftLocal, rightLocal,
                                state.armDeploy, 0.90F + state.armPulse * 0.1F, false, 1.0F
                        );
                    }
                }
            }
        }

        // 2. Рендер 3D Сандевистана на спине вдоль позвоночника
        if (state.backImplant != MobArmImplant.BackImplant.NONE && !state.backItem.isEmpty()) {
            poseStack.pushPose();
            model.body.translateAndRotate(poseStack);
            poseStack.translate(0.0F, 0.25F, 0.14F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
            state.backItem.submit(poseStack, collector, packedLight, OverlayTexture.NO_OVERLAY, state.outlineColor);
            if (!state.backGlow.isEmpty()) {
                float pulse = 0.72F + 0.28F * Mth.sin(state.ageInTicks * 0.45F);
                float strength = (state.backImplantActive ? 3.2F : 0.75F) * pulse * SandevistanConfig.get().glowStrength;
                submitEmissive(poseStack, collector, state.backGlow, strength);
            }
            poseStack.popPose();
        }
    }

    private static Vec3 toLocal(Matrix4f invRoot, Vec3 pt) {
        Vector4f v = new Vector4f((float) pt.x, (float) pt.y, (float) pt.z, 1.0F).mul(invRoot);
        return new Vec3(v.x, v.y, v.z);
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
