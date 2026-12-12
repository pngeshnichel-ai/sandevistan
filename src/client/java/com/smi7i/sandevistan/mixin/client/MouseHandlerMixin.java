package com.smi7i.sandevistan.mixin.client;

import com.smi7i.sandevistan.client.KiroshiClient;
import com.smi7i.sandevistan.client.PsychosisController;
import com.smi7i.sandevistan.client.PsychosisSoul;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow private Minecraft minecraft;
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void sandevistan$psychosisLook(double frameSeconds, CallbackInfo ci) {
        if (com.smi7i.sandevistan.client.mech.MechCutscene.active()
                || com.smi7i.sandevistan.client.mech.MechShowdownClient.locked()) {
            ci.cancel();
            return;
        }

        // Если игрок замедлен чужим Сандевистаном — плавно замедляем поворот камеры вместо полной блокировки
        if (com.smi7i.sandevistan.client.PlayerFreeze.isSlowed()) {
            double lookScale = Math.max(0.22, com.smi7i.sandevistan.client.PlayerFreeze.timeScale() * 1.15);
            accumulatedDX *= lookScale;
            accumulatedDY *= lookScale;
        }

        // Снижаем скорость поворота камеры пропорционально кратности зума Кироси или при фокусировке Сканера
        float zoom = KiroshiClient.getCurrentZoom();
        if (zoom > 1.01F) {
            accumulatedDX /= zoom;
            accumulatedDY /= zoom;
        } else if (com.smi7i.sandevistan.client.CyberdeckClient.isScannerModeActive()) {
            accumulatedDX *= 0.72;
            accumulatedDY *= 0.72;
        }

        if (!PsychosisController.isControlling()) return;
        PsychosisController.turnFrame(frameSeconds);
        if (PsychosisSoul.active()) {
            double ss = minecraft.options.sensitivity().get() * 0.6 + 0.2;
            double sens = ss * ss * ss * 8.0;
            double dx = accumulatedDX * sens;
            double dy = accumulatedDY * sens;
            PsychosisSoul.turn(minecraft.options.invertMouseX().get() ? -dx : dx,
                    minecraft.options.invertMouseY().get() ? -dy : dy);
        }
        ci.cancel();
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void sandevistan$kiroshiZoomScroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
        if (minecraft.gui.screen() != null) return;
        // В режиме сканера Кироси при наведении на цель (≤ 18м) с Кибердекой колёсико листает быстрые скрипты
        if (com.smi7i.sandevistan.client.CyberdeckClient.onQuickhackScroll(yOffset)) {
            ci.cancel();
            return;
        }
        if (KiroshiClient.onZoomScroll(yOffset)) {
            ci.cancel();
            return;
        }
        // Блокируем прокрутку хотбара, пока активированы Клинки Богомола или Моноструна
        if (minecraft.player != null && (com.smi7i.sandevistan.MantisBladesServer.isDeployed(minecraft.player)
                || com.smi7i.sandevistan.MonowireServer.isDeployed(minecraft.player))) {
            ci.cancel();
        }
    }
}