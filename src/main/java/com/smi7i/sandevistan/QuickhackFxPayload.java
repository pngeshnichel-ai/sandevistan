package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Сервер -> клиенты: 3D-эффекты взлома и комбо-синергии Кибердеки + Моноструны.
 * kind:
 *  0 = загрузка скрипта (неоновое кольцо + луч взлома к цели)
 *  1 = распространение «Заражения» (зелёный луч между врагами)
 *  2 = критический термический взрыв (Перегрев + Термическая моноструна)
 *  3 = цепной разряд (Замыкание + Электрическая моноструна)
 */
public record QuickhackFxPayload(int kind, int color,
                                 double x0, double y0, double z0,
                                 double x1, double y1, double z1,
                                 float radius) implements CustomPacketPayload {
    public static final int KIND_UPLOAD = 0;
    public static final int KIND_SPREAD = 1;
    public static final int KIND_THERMAL_DETONATION = 2;
    public static final int KIND_CHAIN_SHOCK = 3;
    public static final int KIND_BLACKWALL_ARC = 4;

    public static final Type<QuickhackFxPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "quickhack_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, QuickhackFxPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeVarInt(p.kind);
                        buf.writeInt(p.color);
                        buf.writeDouble(p.x0);
                        buf.writeDouble(p.y0);
                        buf.writeDouble(p.z0);
                        buf.writeDouble(p.x1);
                        buf.writeDouble(p.y1);
                        buf.writeDouble(p.z1);
                        buf.writeFloat(p.radius);
                    },
                    buf -> new QuickhackFxPayload(
                            buf.readVarInt(),
                            buf.readInt(),
                            buf.readDouble(),
                            buf.readDouble(),
                            buf.readDouble(),
                            buf.readDouble(),
                            buf.readDouble(),
                            buf.readDouble(),
                            buf.readFloat()
                    )
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
