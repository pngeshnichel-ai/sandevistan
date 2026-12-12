package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: термический рывок (Lunge) Клинков Богомола к цели (или вперёд при targetEntityId = -1). */
public record MantisLungePayload(int targetEntityId) implements CustomPacketPayload {
    public static final Type<MantisLungePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "mantis_lunge"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MantisLungePayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, MantisLungePayload::targetEntityId, MantisLungePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
