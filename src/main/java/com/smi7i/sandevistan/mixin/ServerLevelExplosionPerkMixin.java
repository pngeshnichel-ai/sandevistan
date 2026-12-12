package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.PerkManager;
import com.smi7i.sandevistan.PlsProjectileEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Перк Техники «Пиромания»: +25% к урону и радиусу всех взрывов (TNT и припасов игрока).
 * (Ракеты PlsProjectileEntity уже применяют explosionPowerMult самостоятельно.)
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelExplosionPerkMixin {
    @ModifyVariable(method = "explode", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float sandevistan$pyromaniaBoostTnt(float radius, @Nullable Entity source,
                                                @Nullable DamageSource damageSource) {
        if (source instanceof PlsProjectileEntity) return radius;
        Player owner = null;
        if (source instanceof PrimedTnt tnt && tnt.getOwner() instanceof Player p) {
            owner = p;
        } else if (damageSource != null && damageSource.getEntity() instanceof Player p) {
            owner = p;
        }
        return owner != null ? radius * PerkManager.explosionPowerMult(owner) : radius;
    }
}
