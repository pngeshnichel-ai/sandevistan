package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: загрузка выбранного быстрого скрипта на цель из визора Кироси. */
public record QuickhackUploadPayload(int targetEntityId, int quickhackOrdinal) implements CustomPacketPayload {
    public static final Type<QuickhackUploadPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "quickhack_upload"));

    public static final StreamCodec<RegistryFriendlyByteBuf, QuickhackUploadPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, QuickhackUploadPayload::targetEntityId,
                    ByteBufCodecs.VAR_INT, QuickhackUploadPayload::quickhackOrdinal,
                    QuickhackUploadPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
