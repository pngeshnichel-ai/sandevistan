package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Клиент -> сервер: запрос на улучшение конкретного киберимпланта у Рипердока.
 * - equipped == true:  slotIndex = 0..4 (ImplantSlot.Kind ordinal: BACK, HEAD, ARMS, LEGS, SKIN)
 * - equipped == false: slotIndex = индекс слота инвентаря игрока (0..35)
 */
public record RipperdocUpgradePayload(boolean equipped, int slotIndex) implements CustomPacketPayload {
    public static final Type<RipperdocUpgradePayload> TYPE = new Type<>(Sandevistan.id("ripperdoc_upgrade"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RipperdocUpgradePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, RipperdocUpgradePayload::equipped,
            ByteBufCodecs.VAR_INT, RipperdocUpgradePayload::slotIndex,
            RipperdocUpgradePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
