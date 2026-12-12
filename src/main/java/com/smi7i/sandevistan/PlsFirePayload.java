package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: запрос на запуск снаряда PLS (обычный или усиленный после удержания). */
public record PlsFirePayload(boolean charged) implements CustomPacketPayload {
    public static final Type<PlsFirePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "pls_fire"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PlsFirePayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> buf.writeBoolean(p.charged),
                    buf -> new PlsFirePayload(buf.readBoolean())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
