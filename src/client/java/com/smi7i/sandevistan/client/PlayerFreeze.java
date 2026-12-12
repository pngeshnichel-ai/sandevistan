package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.FreezePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.Packet;
import net.minecraft.util.Mth;

/**
 * Клиентское состояние замедления игрока в зоне чужого Сандевистана (без полного фриза и без буферизации пакетов):
 * - Сервер синхронизирует коэффициент timeScale (1.0F = норма, 0.15F..0.25F = сильное замедление);
 * - Игрок продолжает свободно двигаться, поворачиваться (с вязким слоумо), атаковать и открывать интерфейсы;
 * - Движение, скорость атаки и гравитация синхронизированы через серверные атрибуты без rubberbanding.
 */
public final class PlayerFreeze {
    private static volatile float timeScale = 1.0F;

    private PlayerFreeze() {}

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(FreezePayload.TYPE,
                (payload, context) -> timeScale = Mth.clamp(payload.timeScale(), 0.10F, 1.0F));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> timeScale = 1.0F);
    }

    /** Текущий коэффициент течения времени для локального игрока (1.0F — норма, 0.15F..0.25F — замедлен чужим Сандевистаном). */
    public static float timeScale() {
        return timeScale;
    }

    /** Находится ли локальный игрок под замедлением от чужого Сандевистана. */
    public static boolean isSlowed() {
        return timeScale < 0.99F;
    }

    /** Полная заморозка больше не используется (оставлено для обратной совместимости вызовов). */
    public static boolean frozen() {
        return false;
    }

    /** Буферизация сетевых пакетов отключена — клиент получает обновления мира в реальном времени. */
    public static boolean shouldBuffer(Packet<?> packet, Object listener) {
        return false;
    }

    public static boolean replaying() {
        return false;
    }
}
