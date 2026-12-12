package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.CapriEventsServer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin {
    @Shadow
    private ServerPlayer player;

    @Shadow
    public abstract AdvancementProgress getOrStartProgress(AdvancementHolder advancement);

    @Inject(method = "award", at = @At("RETURN"))
    private void sandevistan$onAdvancementAward(AdvancementHolder advancement, String criterionKey,
                                                CallbackInfoReturnable<Boolean> cir) {
        if (!Boolean.TRUE.equals(cir.getReturnValue())) return;
        if (advancement.value().display().isEmpty()) return;
        if (!advancement.value().display().get().shouldAnnounceChat()) return;
        if (this.getOrStartProgress(advancement).isDone()) {
            CapriEventsServer.onAdvancementEarned(this.player, advancement);
        }
    }
}
