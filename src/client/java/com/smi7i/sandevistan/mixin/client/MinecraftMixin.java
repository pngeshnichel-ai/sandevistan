package com.smi7i.sandevistan.mixin.client;

import com.smi7i.sandevistan.MantisBladesServer;
import com.smi7i.sandevistan.MonowireServer;
import com.smi7i.sandevistan.client.PsychosisController;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1) Во время киберпсихоза клавиши не работают (ESC остаётся).
 * 2) Пока активированы Клинки Богомола — блокируем переключение слотов хотбара (1-9), F (вторая рука), Q (выброс) и среднюю кнопку.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
    private void sandevistan$blockKeys(CallbackInfo ci) {
        if (PsychosisController.isControlling()
                || com.smi7i.sandevistan.client.mech.MechCutscene.active()
                || com.smi7i.sandevistan.client.mech.MechShowdownClient.locked()) {
            PsychosisController.swallowKeyPresses();
            ci.cancel();
            return;
        }

        Minecraft self = (Minecraft) (Object) this;
        // В режиме Сканера перехватываем [F], чтобы запуск быстрого скрипта не менял предметы в руках
        if (self.player != null && com.smi7i.sandevistan.client.CyberdeckClient.isScannerModeActive()) {
            while (self.options.keySwapOffhand.consumeClick()) {}
        }
        if (self.player != null && (MantisBladesServer.isDeployed(self.player)
                || MonowireServer.isDeployed(self.player))) {
            for (KeyMapping hotbarKey : self.options.keyHotbarSlots) {
                while (hotbarKey.consumeClick()) {}
            }
            while (self.options.keySwapOffhand.consumeClick()) {}
            while (self.options.keyPickItem.consumeClick()) {}
            while (self.options.keyDrop.consumeClick()) {}
        }
    }
}
