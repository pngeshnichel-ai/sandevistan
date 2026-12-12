package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Сервер -> игроку в зоне чужого Сандевистана (ближе 30 блоков):
 * синхронизирует коэффициент замедления времени (1.0F = норма, 0.15F..0.25F = сильное замедление без полного фриза).
 * Если оба игрока активировали Сандевистан — обоим приходит 1.0F (взаимная компенсация).
 */
public record FreezePayload(float timeScale) implements CustomPacketPayload {
    public static final Type<FreezePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "freeze"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FreezePayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.FLOAT, FreezePayload::timeScale, FreezePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
