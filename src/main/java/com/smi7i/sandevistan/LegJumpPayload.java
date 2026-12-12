package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: игрок отпустил заряженный прыжок «Укреплённых лодыжек» (charge: 0..1). */
public record LegJumpPayload(float charge) implements CustomPacketPayload {
    public static final Type<LegJumpPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "leg_jump"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LegJumpPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.FLOAT, LegJumpPayload::charge, LegJumpPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}