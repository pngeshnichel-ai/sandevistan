package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: выбор активного скрипта в Кибердеке (используется в том числе для автозагрузки с ПКМ Моноструны). */
public record QuickhackSelectPayload(int quickhackOrdinal) implements CustomPacketPayload {
    public static final Type<QuickhackSelectPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "quickhack_select"));

    public static final StreamCodec<RegistryFriendlyByteBuf, QuickhackSelectPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, QuickhackSelectPayload::quickhackOrdinal,
                    QuickhackSelectPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
