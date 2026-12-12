package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: открыть экран Кибердеки (CyberwareMenu). */
public record OpenCyberwarePayload() implements CustomPacketPayload {
    public static final Type<OpenCyberwarePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "open_cyberware"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenCyberwarePayload> CODEC =
            StreamCodec.unit(new OpenCyberwarePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
