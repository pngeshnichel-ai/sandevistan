package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.PerkManager;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Начисляет Репутацию (Street Cred) игроку при первом открытии/зачистке лут-сундуков в структурах.
 */
@Mixin(RandomizableContainer.class)
public interface RandomizableContainerRepMixin {
    @Shadow
    @Nullable
    ResourceKey<LootTable> getLootTable();

    @Inject(method = "unpackLootTable", at = @At("HEAD"))
    private void sandevistan$awardStructureLootReputation(@Nullable Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer sp) {
            ResourceKey<LootTable> table = this.getLootTable();
            if (table != null) {
                PerkManager.onStructureChestLooted(sp, table);
            }
        }
    }
}
