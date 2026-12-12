package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Сервер -> клиенты: дуговой или круговой энергетический шлейф взмаха Моноструны. */
public record MonowireFxPayload(int variantOrdinal, boolean heavy, boolean swingRight,
                                float chargeRatio, double x, double y, double z,
                                float yaw, float pitch) implements CustomPacketPayload {
    public static final Type<MonowireFxPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "monowire_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MonowireFxPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeVarInt(p.variantOrdinal);
                        buf.writeBoolean(p.heavy);
                        buf.writeBoolean(p.swingRight);
                        buf.writeFloat(p.chargeRatio);
                        buf.writeDouble(p.x);
                        buf.writeDouble(p.y);
                        buf.writeDouble(p.z);
                        buf.writeFloat(p.yaw);
                        buf.writeFloat(p.pitch);
                    },
                    buf -> new MonowireFxPayload(
                            buf.readVarInt(),
                            buf.readBoolean(),
                            buf.readBoolean(),
                            buf.readFloat(),
                            buf.readDouble(),
                            buf.readDouble(),
                            buf.readDouble(),
                            buf.readFloat(),
                            buf.readFloat()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
