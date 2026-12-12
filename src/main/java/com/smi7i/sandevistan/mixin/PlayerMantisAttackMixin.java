package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.GorillaArmsServer;
import com.smi7i.sandevistan.MantisBladesServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Серверные эффекты имплантов рук (Клинки Богомола и Руки гориллы) при обычной атаке игрока с пустой основной рукой.
 */
@Mixin(Player.class)
public abstract class PlayerMantisAttackMixin {
    @Inject(method = "attack(Lnet/minecraft/world/entity/Entity;)V", at = @At("TAIL"))
    private void sandevistan$mantisThermalAttack(Entity target, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player) {
            MantisBladesServer.onMeleeAttack(player, target);
            GorillaArmsServer.onMeleeAttack(player, target);
        }
    }
}
