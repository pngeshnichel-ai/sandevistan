package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Пакет Клиент -> Сервер: запрос Капри на поиск ближайшей структуры или биома.
 * category: "structure" или "biome"
 * target: тип структуры (например "village", "ancient_city") или ID биома (например "cherry_grove").
 */
public record CapriLocateRequestPayload(String category, String target) implements CustomPacketPayload {
    public static final Type<CapriLocateRequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "capri_locate_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CapriLocateRequestPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUtf(p.category == null ? "" : p.category, 32);
                        buf.writeUtf(p.target == null ? "" : p.target, 128);
                    },
                    buf -> new CapriLocateRequestPayload(buf.readUtf(32), buf.readUtf(128))
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
