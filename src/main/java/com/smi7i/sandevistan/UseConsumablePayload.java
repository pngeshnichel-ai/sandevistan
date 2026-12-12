package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: использовать расходник из быстрого слота [X]. */
public record UseConsumablePayload() implements CustomPacketPayload {
    public static final UseConsumablePayload INSTANCE = new UseConsumablePayload();
    public static final Type<UseConsumablePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "use_consumable"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UseConsumablePayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
