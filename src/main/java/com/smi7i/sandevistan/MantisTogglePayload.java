package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: переключение состояния Клинков Богомола (сложены / разложены). */
public record MantisTogglePayload() implements CustomPacketPayload {
    public static final Type<MantisTogglePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "mantis_toggle"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MantisTogglePayload> CODEC =
            StreamCodec.unit(new MantisTogglePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
