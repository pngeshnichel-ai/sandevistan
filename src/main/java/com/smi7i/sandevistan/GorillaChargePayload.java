package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: удержание ПКМ для накачки гидравлики Рук гориллы (0..100%). */
public record GorillaChargePayload(boolean charging) implements CustomPacketPayload {
    public static final Type<GorillaChargePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "gorilla_charge"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GorillaChargePayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, GorillaChargePayload::charging, GorillaChargePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
