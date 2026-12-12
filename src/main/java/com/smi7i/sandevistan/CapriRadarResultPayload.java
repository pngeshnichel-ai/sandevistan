package com.smi7i.sandevistan;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Пакет Сервер -> Клиент: координаты найденных блоков и ID сущностей для сквозной AR-подсветки Капри.
 */
public record CapriRadarResultPayload(
        String label,
        int colorRgb,
        int radius,
        List<BlockPos> blocks,
        List<Integer> entityIds
) implements CustomPacketPayload {
    public static final Type<CapriRadarResultPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "capri_radar_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CapriRadarResultPayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeUtf(p.label == null ? "" : p.label, 64);
                        buf.writeInt(p.colorRgb);
                        buf.writeVarInt(p.radius);
                        int bCount = p.blocks == null ? 0 : Math.min(96, p.blocks.size());
                        buf.writeVarInt(bCount);
                        for (int i = 0; i < bCount; i++) {
                            buf.writeBlockPos(p.blocks.get(i));
                        }
                        int eCount = p.entityIds == null ? 0 : Math.min(48, p.entityIds.size());
                        buf.writeVarInt(eCount);
                        for (int i = 0; i < eCount; i++) {
                            buf.writeVarInt(p.entityIds.get(i));
                        }
                    },
                    buf -> {
                        String label = buf.readUtf(64);
                        int color = buf.readInt();
                        int radius = buf.readVarInt();
                        int bCount = Math.min(96, Math.max(0, buf.readVarInt()));
                        List<BlockPos> blocks = new ArrayList<>(bCount);
                        for (int i = 0; i < bCount; i++) {
                            blocks.add(buf.readBlockPos());
                        }
                        int eCount = Math.min(48, Math.max(0, buf.readVarInt()));
                        List<Integer> entities = new ArrayList<>(eCount);
                        for (int i = 0; i < eCount; i++) {
                            entities.add(buf.readVarInt());
                        }
                        return new CapriRadarResultPayload(label, color, radius, blocks, entities);
                    }
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
