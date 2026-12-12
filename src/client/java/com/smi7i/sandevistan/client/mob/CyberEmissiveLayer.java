package com.smi7i.sandevistan.client.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Function;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * Emissive-слой свечения для киберимплантов, визоров и оптики мобов (полная яркость FULL_BRIGHT).
 */
public class CyberEmissiveLayer extends RenderLayer<CyberMobRenderState, HumanoidModel<CyberMobRenderState>> {
    private static final int FULL_BRIGHT = 15728880;
    private final Function<CyberMobRenderState, Identifier> textureResolver;

    public CyberEmissiveLayer(RenderLayerParent<CyberMobRenderState, HumanoidModel<CyberMobRenderState>> parent,
                              Function<CyberMobRenderState, Identifier> textureResolver) {
        super(parent);
        this.textureResolver = textureResolver;
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       CyberMobRenderState state, float yRot, float xRot) {
        if (state.isInvisible) return;
        Identifier tex = textureResolver.apply(state);
        if (tex == null) return;
        collector.order(1).submitModel(
                this.getParentModel(),
                state,
                poseStack,
                RenderTypes.eyes(tex),
                FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,
                state.outlineColor,
                null
        );
    }
}
