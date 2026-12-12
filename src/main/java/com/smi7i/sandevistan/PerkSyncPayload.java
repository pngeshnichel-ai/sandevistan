package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Сервер -> клиент: мгновенная синхронизация прогрессии и клиентских событий от перков:
 * - EVENT_SYNC (0): обычное обновление данных;
 * - EVENT_CRED_LEVEL_UP (1): получен новый уровень Репутации (+1 очко навыков);
 * - EVENT_BLOOD_DANCE_RESET (2): ульта «Кровавый танец» сбросила КД рывка Lunge на клиенте;
 * - EVENT_OVERCLOCK_FLASH (3): ульта «Разгон» сожгла HP вместо RAM — красная глитч-вспышка визора;
 * - EVENT_EDGERUNNER_FURY (4): сработала боевая ярость «Бегущего по краю».
 */
public record PerkSyncPayload(PerkData data, int eventKind) implements CustomPacketPayload {
    public static final int EVENT_SYNC = 0;
    public static final int EVENT_CRED_LEVEL_UP = 1;
    public static final int EVENT_BLOOD_DANCE_RESET = 2;
    public static final int EVENT_OVERCLOCK_FLASH = 3;
    public static final int EVENT_EDGERUNNER_FURY = 4;

    public static final Type<PerkSyncPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "perk_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PerkSyncPayload> CODEC = StreamCodec.composite(
            PerkData.STREAM_CODEC, PerkSyncPayload::data,
            ByteBufCodecs.VAR_INT, PerkSyncPayload::eventKind,
            PerkSyncPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
