package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: тактический рывок «Связок Лироя». */
public record LegDashPayload(boolean sandevistanBoosted) implements CustomPacketPayload {
    public static final Type<LegDashPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "leg_dash"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LegDashPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, LegDashPayload::sandevistanBoosted, LegDashPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}