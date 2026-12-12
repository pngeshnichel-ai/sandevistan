package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C: синхронизация зарядов и кулдауна перезарядки PLS для HUD игрока. */
public record PlsSyncPayload(int charges, int maxCharges, int cooldownTicks, int maxCooldownTicks) implements CustomPacketPayload {
    public static final Type<PlsSyncPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "pls_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PlsSyncPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeVarInt(p.charges);
                        buf.writeVarInt(p.maxCharges);
                        buf.writeVarInt(p.cooldownTicks);
                        buf.writeVarInt(p.maxCooldownTicks);
                    },
                    buf -> new PlsSyncPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
