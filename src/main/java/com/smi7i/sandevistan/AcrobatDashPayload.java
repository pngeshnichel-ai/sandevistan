package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Клиент -> сервер: воздушный рывок перка Реакции «Акробат» (Air Dash). */
public record AcrobatDashPayload() implements CustomPacketPayload {
    public static final Type<AcrobatDashPayload> TYPE = new Type<>(Sandevistan.id("acrobat_dash"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AcrobatDashPayload> CODEC =
            StreamCodec.unit(new AcrobatDashPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
