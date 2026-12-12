package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: открыть / закрыть «Систему запуска снарядов» (PLS) по клавише [C]. */
public record PlsTogglePayload() implements CustomPacketPayload {
    public static final Type<PlsTogglePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "pls_toggle"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PlsTogglePayload> CODEC =
            StreamCodec.unit(new PlsTogglePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
