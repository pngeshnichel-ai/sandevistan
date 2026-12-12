package com.smi7i.sandevistan.client.mob;

import com.smi7i.sandevistan.Sandevistan;
import com.smi7i.sandevistan.mob.RipperdocNpcEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.Identifier;

/**
 * Рендерер мирного Рипердока в медицинском/техническом халате со светящейся кибер-оптикой на одном глазу.
 */
public class RipperdocNpcRenderer extends HumanoidMobRenderer<RipperdocNpcEntity, CyberMobRenderState, HumanoidModel<CyberMobRenderState>> {
    private static final Identifier TEXTURE = Sandevistan.id("textures/entity/ripperdoc_npc.png");
    private static final Identifier GLOW_TEXTURE = Sandevistan.id("textures/entity/ripperdoc_npc_glow.png");

    public RipperdocNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.addLayer(new CyberEmissiveLayer(this, s -> GLOW_TEXTURE));
    }

    @Override
    public CyberMobRenderState createRenderState() {
        return new CyberMobRenderState();
    }

    @Override
    public Identifier getTextureLocation(CyberMobRenderState state) {
        return TEXTURE;
    }
}
