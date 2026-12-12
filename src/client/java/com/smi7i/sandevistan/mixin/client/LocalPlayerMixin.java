package com.smi7i.sandevistan.mixin.client;

import com.smi7i.sandevistan.client.PsychosisSoul;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Игра применяет нажатия движения к игроку и отправляет его позицию на сервер, только если камера в нём.
 * Пока «душа» вне тела, камера в душе — но тело должно двигаться (автопилот) и сообщать серверу, где оно.
 * (Полная отмена LocalPlayer.tick при чужом Сандевистане убрана — замедление работает плавно через атрибуты.)
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "isControlledCamera", at = @At("HEAD"), cancellable = true)
    private void sandevistan$bodyStillControlled(CallbackInfoReturnable<Boolean> cir) {
        if (PsychosisSoul.active()) {
            cir.setReturnValue(true);
        }
    }
}
