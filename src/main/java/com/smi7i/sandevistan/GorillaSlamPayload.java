package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Клиент -> сервер: запуск сокрушительного удара (Power Slam) Рук гориллы при 100% заряде. */
public record GorillaSlamPayload(boolean airborne) implements CustomPacketPayload {
    public static final Type<GorillaSlamPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "gorilla_slam"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GorillaSlamPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, GorillaSlamPayload::airborne, GorillaSlamPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
