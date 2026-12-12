package com.smi7i.sandevistan.client.mob;

import com.smi7i.sandevistan.Sandevistan;
import com.smi7i.sandevistan.mob.MaelstromGangerEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Рендерер бандита «Мальстрём»: 3 варианта 64×64 скинов + emissive-слой визора/имплантов
 * + 3D многолинзовый визор + 3D предплечная «Система запуска снарядов» (Физическая/Огненная).
 */
public class MaelstromGangerRenderer extends HumanoidMobRenderer<MaelstromGangerEntity, CyberMobRenderState, HumanoidModel<CyberMobRenderState>> {
    private static final Identifier[] TEXTURES = {
            Sandevistan.id("textures/entity/maelstrom_ganger_0.png"),
            Sandevistan.id("textures/entity/maelstrom_ganger_1.png"),
            Sandevistan.id("textures/entity/maelstrom_ganger_2.png")
    };
    private static final Identifier[] GLOW_TEXTURES = {
            Sandevistan.id("textures/entity/maelstrom_ganger_0_glow.png"),
            Sandevistan.id("textures/entity/maelstrom_ganger_1_glow.png"),
            Sandevistan.id("textures/entity/maelstrom_ganger_2_glow.png")
    };

    public MaelstromGangerRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.addLayer(new CyberEmissiveLayer(this, s -> GLOW_TEXTURES[Math.floorMod(s.variant, GLOW_TEXTURES.length)]));
        this.addLayer(new MaelstromVisorLayer(this));
        this.addLayer(new MobPlsArmLayer(this));
    }

    @Override
    public CyberMobRenderState createRenderState() {
        return new CyberMobRenderState();
    }

    @Override
    protected HumanoidModel.ArmPose getArmPose(MaelstromGangerEntity entity, HumanoidArm arm) {
        if (arm == HumanoidArm.RIGHT && entity.getArmImplant() == com.smi7i.sandevistan.mob.MobArmImplant.PLS && entity.isArmDeployed()) {
            return HumanoidModel.ArmPose.BOW_AND_ARROW;
        }
        return super.getArmPose(entity, arm);
    }

    @Override
    public void extractRenderState(MaelstromGangerEntity entity, CyberMobRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.variant = entity.getVariant();
        state.dashing = entity.isDashing();
        MobPlsArmLayer.extractCyberwareState(entity, entity, state, partialTicks);
    }

    @Override
    public Identifier getTextureLocation(CyberMobRenderState state) {
        return TEXTURES[Math.floorMod(state.variant, TEXTURES.length)];
    }
}
