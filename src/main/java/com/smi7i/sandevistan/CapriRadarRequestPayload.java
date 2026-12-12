package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Пакет Клиент -> Сервер: запрос на локальный радар-скан руд, сундуков, спавнеров или сущностей вокруг игрока.
 */
public record CapriRadarRequestPayload(String query, int radius) implements CustomPacketPayload {
    public static final Type<CapriRadarRequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "capri_radar_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CapriRadarRequestPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUtf(p.query == null ? "" : p.query, 64);
                        buf.writeVarInt(p.radius);
                    },
                    buf -> new CapriRadarRequestPayload(buf.readUtf(64), buf.readVarInt())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
