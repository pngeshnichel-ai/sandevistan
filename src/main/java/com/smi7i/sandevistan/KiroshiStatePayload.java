package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Клиент -> сервер: синхронизация состояния визора «Кироси»:
 * - scannerActive: активен ли режим сканера («Часовой» даёт +25% регена RAM Кибердеки);
 * - priorityTargetId: ID ближайшего врага в прицеле («Оракул» даёт +10% урона ближнего боя по нему), -1 если нет.
 */
public record KiroshiStatePayload(boolean scannerActive, int priorityTargetId) implements CustomPacketPayload {
    public static final Type<KiroshiStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "kiroshi_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, KiroshiStatePayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, KiroshiStatePayload::scannerActive,
                    ByteBufCodecs.VAR_INT, KiroshiStatePayload::priorityTargetId,
                    KiroshiStatePayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
