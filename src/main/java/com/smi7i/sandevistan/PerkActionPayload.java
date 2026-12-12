package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Клиент -> сервер: действия на вкладке «НАВЫКИ»:
 * - ACTION_UPGRADE (0): вложить 1 очко навыков в узел nodeId;
 * - ACTION_CONVERT_XP (1): обменять 5 уровней ванильного XP на +1 очко навыков;
 * - ACTION_RESPEC (2): сбросить все вложенные перки и вернуть очки навыков.
 */
public record PerkActionPayload(int action, String nodeId) implements CustomPacketPayload {
    public static final int ACTION_UPGRADE = 0;
    public static final int ACTION_CONVERT_XP = 1;
    public static final int ACTION_RESPEC = 2;

    public static final Type<PerkActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "perk_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PerkActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PerkActionPayload::action,
            ByteBufCodecs.STRING_UTF8, PerkActionPayload::nodeId,
            PerkActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
