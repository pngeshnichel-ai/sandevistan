package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Сервер -> клиент: открыть GUI улучшения киберимплантов у Рипера. */
public record OpenRipperdocPayload() implements CustomPacketPayload {
    public static final Type<OpenRipperdocPayload> TYPE = new Type<>(Sandevistan.id("open_ripperdoc"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenRipperdocPayload> CODEC =
            StreamCodec.unit(new OpenRipperdocPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
