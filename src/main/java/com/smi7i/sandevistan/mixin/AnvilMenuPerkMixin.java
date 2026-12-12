package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.PerkManager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.MenuType;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перк Техники «Бережливый инженер»: на наковальне тратится на 35% меньше уровней опыта.
 */
@Mixin(AnvilMenu.class)
public abstract class AnvilMenuPerkMixin extends ItemCombinerMenu {
    @Shadow @Final private DataSlot cost;

    protected AnvilMenuPerkMixin(@Nullable MenuType<?> type, int containerId, Inventory playerInventory,
                                 ContainerLevelAccess access, ItemCombinerMenuSlotDefinition slots) {
        super(type, containerId, playerInventory, access, slots);
    }

    @Inject(method = "createResult", at = @At("TAIL"))
    private void sandevistan$discountAnvilCost(CallbackInfo ci) {
        if (this.player != null && this.cost.get() > 1) {
            float mult = PerkManager.anvilCostMultiplier(this.player);
            if (mult < 0.99F) {
                this.cost.set(Math.max(1, Math.round(this.cost.get() * mult)));
            }
        }
    }
}
