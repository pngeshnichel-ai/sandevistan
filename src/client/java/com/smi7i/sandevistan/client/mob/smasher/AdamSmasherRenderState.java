package com.smi7i.sandevistan.client.mob.smasher;

import com.smi7i.sandevistan.mob.SmasherAnimClip;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/**
 * Клиентское состояние рендера Адама Смэшера для MC 26.2.
 */
public class AdamSmasherRenderState extends LivingEntityRenderState {
    public SmasherAnimClip clip = SmasherAnimClip.IDLE;
    public float animTimeSec = 0.0F;
    public boolean phase2 = false;
    public boolean counterSandevistan = false;
    public boolean hurtFlash = false;
    public float headRelYaw = 0.0F;
    public float headPitch = 0.0F;

    public record TrailGhost(
            double relX, double relY, double relZ,
            float bodyRot,
            float headRelYaw,
            float headPitch,
            SmasherAnimClip clip,
            float animTimeSec,
            boolean phase2,
            float alpha
    ) {}

    public final List<TrailGhost> trailGhosts = new ArrayList<>();
}
