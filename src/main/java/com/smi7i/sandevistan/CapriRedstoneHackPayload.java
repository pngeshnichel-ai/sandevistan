package com.smi7i.sandevistan;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Пакет Клиент -> Сервер: удалённый взлом редстоун-механизма ИИ-чипом «Капри».
 * mode:
 *  0 = MODE_TOGGLE (удалённое переключение кнопки, рычага, двери, раздатчика, поршня, лампы и др.)
 *  1 = MODE_OVERLOAD_LOCK (перегрузка сигнала, временная блокировка повторителей/механизмов или подрыв TNT)
 */
public record CapriRedstoneHackPayload(BlockPos pos, int mode) implements CustomPacketPayload {
    public static final int MODE_TOGGLE = 0;
    public static final int MODE_OVERLOAD_LOCK = 1;

    public static final Type<CapriRedstoneHackPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "capri_redstone_hack"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CapriRedstoneHackPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeBlockPos(p.pos);
                        buf.writeVarInt(p.mode);
                    },
                    buf -> new CapriRedstoneHackPayload(buf.readBlockPos(), buf.readVarInt())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
