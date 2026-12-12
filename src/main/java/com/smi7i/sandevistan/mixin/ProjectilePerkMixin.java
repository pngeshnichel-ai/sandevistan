package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.PerkManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Перк Реакции «Соколиный глаз»: стрелы летят быстрее (+25%) и точнее (разброс ×0.35).
 */
@Mixin(Projectile.class)
public abstract class ProjectilePerkMixin {
    @ModifyArgs(method = "shootFromRotation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/Projectile;shoot(DDDFF)V"))
    private void sandevistan$hawkeyeBoostArrow(Args args, Entity shooter, float x, float y, float z, float velocity, float inaccuracy) {
        if ((Object) this instanceof AbstractArrow && shooter instanceof Player player && PerkManager.hasHawkeye(player)) {
            float vel = args.get(3);
            float inacc = args.get(4);
            args.set(3, vel * 1.25F);
            args.set(4, inacc * 0.35F);
        }
    }
}
