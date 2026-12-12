package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.PerkManager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Перки «Стальной хват» (-25% расхода голода при беге и прыжках) и «Эрудит» (+30% опыта из всех источников).
 */
@Mixin(Player.class)
public abstract class PlayerPerkMixin {
    @ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
    private float sandevistan$reduceHungerExhaustion(float exhaustion) {
        Player self = (Player) (Object) this;
        if (self.isSprinting() || !self.onGround()) {
            return exhaustion * PerkManager.hungerExhaustionMult(self);
        }
        return exhaustion;
    }

    @ModifyVariable(method = "giveExperiencePoints", at = @At("HEAD"), argsOnly = true)
    private int sandevistan$boostExperienceGain(int amount) {
        if (amount <= 0) return amount;
        Player self = (Player) (Object) this;
        float mult = PerkManager.globalXpMultiplier(self);
        return mult > 1.01F ? Math.max(amount, Math.round(amount * mult)) : amount;
    }
}
