package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.PerkManager;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Перк Техники «Бережливый инженер»: прочность инструментов расходуется на 20% медленнее.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackPerkMixin {
    @Inject(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), cancellable = true)
    private void sandevistan$saveDurability(int amount, ServerLevel level, @Nullable ServerPlayer player,
                                            Consumer<Item> onBreak, CallbackInfo ci) {
        if (player != null && amount > 0 && PerkManager.hasToolDurabilitySave(player)
                && player.getRandom().nextFloat() < 0.20F) {
            ci.cancel();
        }
    }
}
