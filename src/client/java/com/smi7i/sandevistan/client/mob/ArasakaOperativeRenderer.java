package com.smi7i.sandevistan.client.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.smi7i.sandevistan.Sandevistan;
import com.smi7i.sandevistan.mob.ArasakaOperativeEntity;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Рендерер бойца «Арасаки» (3 каноничных варианта) с 3D ЭМИ «Системой запуска снарядов» на предплечье,
 * emissive-визорами и коротким шлейфом Керезникова при стрейф-уклонении.
 */
public class ArasakaOperativeRenderer extends HumanoidMobRenderer<ArasakaOperativeEntity, CyberMobRenderState, HumanoidModel<CyberMobRenderState>> {
    private static final Identifier[] TEXTURES = {
            Sandevistan.id("textures/entity/arasaka_agent.png"),
            Sandevistan.id("textures/entity/arasaka_heavy.png"),
            Sandevistan.id("textures/entity/arasaka_elite.png")
    };
    private static final Identifier[] GLOW_TEXTURES = {
            Sandevistan.id("textures/entity/arasaka_agent_glow.png"),
            Sandevistan.id("textures/entity/arasaka_heavy_glow.png"),
            Sandevistan.id("textures/entity/arasaka_elite_glow.png")
    };

    private static final int FULL_BRIGHT = 15728880;
    private static final int TRAIL_LIFE_TICKS = 10;

    private record StoredSnap(
            double x, double y, double z,
            float bodyRot, float yHeadRot, float xRot,
            float walkPos, float walkSpeed,
            long tick, int index
    ) {}

    private static final Map<Integer, Deque<StoredSnap>> TRAILS = new HashMap<>();
    private static final Map<Integer, Long> LAST_SNAP_TICK = new HashMap<>();
    private static int snapCounter = 0;

    public static void clearTrails() {
        TRAILS.clear();
        LAST_SNAP_TICK.clear();
    }

    public ArasakaOperativeRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.addLayer(new CyberEmissiveLayer(this, s -> GLOW_TEXTURES[Math.floorMod(s.variant, GLOW_TEXTURES.length)]));
        this.addLayer(new MobPlsArmLayer(this));
    }

    @Override
    public CyberMobRenderState createRenderState() {
        return new CyberMobRenderState();
    }

    @Override
    protected HumanoidModel.ArmPose getArmPose(ArasakaOperativeEntity entity, HumanoidArm arm) {
        if (arm == HumanoidArm.RIGHT && entity.getArmImplant() == com.smi7i.sandevistan.mob.MobArmImplant.PLS && entity.isArmDeployed()) {
            return HumanoidModel.ArmPose.BOW_AND_ARROW;
        }
        return super.getArmPose(entity, arm);
    }

    @Override
    public void extractRenderState(ArasakaOperativeEntity entity, CyberMobRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.variant = entity.getVariant();
        state.aiming = entity.getArmImplant() == com.smi7i.sandevistan.mob.MobArmImplant.PLS && entity.isArmDeployed();
        state.dashing = entity.isKerenzikovDodging();
        MobPlsArmLayer.extractCyberwareState(entity, entity, state, partialTicks);

        // Короткий шлейф Керезникова при стрейф-уклонении
        state.trailGhosts.clear();
        long now = entity.level().getGameTime();
        int id = entity.getId();
        Deque<StoredSnap> queue = TRAILS.computeIfAbsent(id, k -> new ArrayDeque<>());

        while (!queue.isEmpty() && now - queue.peekFirst().tick > TRAIL_LIFE_TICKS) {
            queue.pollFirst();
        }

        if (entity.isKerenzikovDodging()) {
            long last = LAST_SNAP_TICK.getOrDefault(id, -100L);
            if (now - last >= 2) {
                LAST_SNAP_TICK.put(id, now);
                queue.addLast(new StoredSnap(
                        entity.getX(), entity.getY(), entity.getZ(),
                        state.bodyRot, state.yRot, state.xRot,
                        state.walkAnimationPos, state.walkAnimationSpeed,
                        now, snapCounter++
                ));
                while (queue.size() > 4) queue.pollFirst();
            }
        }

        if (queue.isEmpty()) {
            TRAILS.remove(id);
            LAST_SNAP_TICK.remove(id);
            return;
        }

        for (StoredSnap snap : queue) {
            float age = (now - snap.tick) + partialTicks;
            float alpha = Mth.clamp(1.0F - age / (float) TRAIL_LIFE_TICKS, 0.0F, 1.0F) * 0.52F;
            if (alpha <= 0.03F) continue;
            state.trailGhosts.add(new CyberMobRenderState.TrailGhost(
                    snap.x - state.x,
                    snap.y - state.y,
                    snap.z - state.z,
                    snap.bodyRot,
                    snap.yHeadRot,
                    snap.xRot,
                    snap.walkPos,
                    snap.walkSpeed,
                    alpha,
                    (snap.index & 1) == 1
            ));
        }
    }

    @Override
    public void submit(CyberMobRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, poseStack, collector, camera);

        if (!state.trailGhosts.isEmpty()) {
            Identifier tex = getTextureLocation(state);
            for (CyberMobRenderState.TrailGhost g : state.trailGhosts) {
                CyberMobRenderState ghostState = new CyberMobRenderState();
                ghostState.ageInTicks = state.ageInTicks;
                ghostState.bodyRot = g.bodyRot();
                ghostState.yRot = g.yHeadRot();
                ghostState.xRot = g.xRot();
                ghostState.walkAnimationPos = g.walkPos();
                ghostState.walkAnimationSpeed = g.walkSpeed();
                ghostState.scale = 1.0F;

                int a = Math.max(12, Math.min(255, Math.round(g.alpha() * 255.0F)));
                int tint = g.altTint() ? ARGB.color(a, 0x28, 0xE0, 0xFF) : ARGB.color(a, 0xFF, 0x28, 0x3C);

                poseStack.pushPose();
                poseStack.translate(g.relX(), g.relY(), g.relZ());
                poseStack.scale(-1.0F, -1.0F, 1.0F);
                poseStack.translate(0.0F, -1.501F, 0.0F);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - g.bodyRot()));
                collector.order(2).submitModel(
                        this.getModel(),
                        ghostState,
                        poseStack,
                        RenderTypes.entityTranslucentEmissive(tex),
                        FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY,
                        tint,
                        null,
                        0,
                        null
                );
                poseStack.popPose();
            }
        }
    }

    @Override
    public Identifier getTextureLocation(CyberMobRenderState state) {
        return TEXTURES[Math.floorMod(state.variant, TEXTURES.length)];
    }
}
