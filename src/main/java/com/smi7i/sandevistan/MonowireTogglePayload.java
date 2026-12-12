package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: переключение состояния Моноструны (выпущена / смотана). */
public record MonowireTogglePayload() implements CustomPacketPayload {
    public static final Type<MonowireTogglePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "monowire_toggle"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MonowireTogglePayload> CODEC =
            StreamCodec.unit(new MonowireTogglePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
