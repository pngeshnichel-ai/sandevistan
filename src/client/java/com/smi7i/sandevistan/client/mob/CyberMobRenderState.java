package com.smi7i.sandevistan.client.mob;

import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.MonowireVariant;
import com.smi7i.sandevistan.PlsVariant;
import com.smi7i.sandevistan.mob.MobArmImplant;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.jetbrains.annotations.Nullable;

/**
 * Общее состояние рендера для гуманоидных мобов Cyberpunk 2077:
 * поддерживает 3D-модели всех 4 семейств имплантов рук (PLS, Клинки Богомола, Руки Гориллы, Моноструна),
 * 3D-Сандевистан на спине и шлейфы призрачных силуэтов.
 */
public class CyberMobRenderState extends HumanoidRenderState {
    public int variant = 0;
    public boolean aiming = false;
    public boolean dashing = false;
    public int shockwaveWindup = 0;

    // 3D киберимплант рук моба
    public @Nullable MobArmImplant armImplant = null;
    public float armDeploy = 0.0F;
    public float armCharge = 0.0F;
    public float armPulse = 0.0F;

    public @Nullable PlsVariant plsVariant = null;
    public @Nullable MantisVariant mantisVariant = null;
    public @Nullable GorillaVariant gorillaVariant = null;
    public @Nullable MonowireVariant monowireVariant = null;

    // Универсальные буферы сегментов 3D-моделей рук
    public final ItemStackRenderState seg1 = new ItemStackRenderState();     // base / gauntlet / emitter
    public final ItemStackRenderState seg1Glow = new ItemStackRenderState(); // baseGlow / gauntletGlow / emitterGlow
    public final ItemStackRenderState seg2 = new ItemStackRenderState();     // hatch / mantisArm
    public final ItemStackRenderState seg2Glow = new ItemStackRenderState(); // hatchGlow
    public final ItemStackRenderState seg3 = new ItemStackRenderState();     // barrel / mantisEdge
    public final ItemStackRenderState seg3Glow = new ItemStackRenderState(); // barrelGlow / mantisEdgeGlow

    // 3D-имплант на спине (Сандевистан / Сандевистан Дэвида)
    public MobArmImplant.BackImplant backImplant = MobArmImplant.BackImplant.NONE;
    public boolean backImplantActive = false;
    public final ItemStackRenderState backItem = new ItemStackRenderState();
    public final ItemStackRenderState backGlow = new ItemStackRenderState();

    public final List<TrailGhost> trailGhosts = new ArrayList<>();

    public record TrailGhost(
            double relX,
            double relY,
            double relZ,
            float bodyRot,
            float yHeadRot,
            float xRot,
            float walkPos,
            float walkSpeed,
            float alpha,
            boolean altTint
    ) {}
}
