package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.PerkManager;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перк Интеллекта «Эрудит»: сниженная стоимость зачарований на столе зачарований (-25%).
 */
@Mixin(EnchantmentMenu.class)
public abstract class EnchantmentMenuPerkMixin {
    @Shadow @Final public int[] costs;
    @Unique private Player sandevistan$player;

    @Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",
            at = @At("TAIL"))
    private void sandevistan$capturePlayer(int containerId, Inventory inventory, ContainerLevelAccess access, CallbackInfo ci) {
        this.sandevistan$player = inventory.player;
    }

    @Inject(method = "slotsChanged", at = @At("TAIL"))
    private void sandevistan$discountEnchantCosts(Container container, CallbackInfo ci) {
        if (this.sandevistan$player != null && PerkManager.hasErudite(this.sandevistan$player)) {
            for (int i = 0; i < this.costs.length; i++) {
                if (this.costs[i] > 1) {
                    this.costs[i] = Math.max(1, Math.round(this.costs[i] * 0.75F));
                }
            }
        }
    }
}
