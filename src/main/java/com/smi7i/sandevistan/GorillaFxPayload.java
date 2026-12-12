package com.smi7i.sandevistan;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Сервер -> клиенты: визуальный эффект ударной волны Power Slam и цепных разрядов Рук гориллы. */
public record GorillaFxPayload(int variantOrdinal, double x, double y, double z,
                               List<Integer> chainEntityIds) implements CustomPacketPayload {
    public static final Type<GorillaFxPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "gorilla_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GorillaFxPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, GorillaFxPayload::variantOrdinal,
                    ByteBufCodecs.DOUBLE, GorillaFxPayload::x,
                    ByteBufCodecs.DOUBLE, GorillaFxPayload::y,
                    ByteBufCodecs.DOUBLE, GorillaFxPayload::z,
                    ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), GorillaFxPayload::chainEntityIds,
                    GorillaFxPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
