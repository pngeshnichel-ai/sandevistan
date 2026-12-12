package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** C2S: запрос на крафт базового киберимпланта Уровня 1 на вкладке «Крафты» Станции Рипердока. */
public record RipperdocCraftPayload(String recipeId) implements CustomPacketPayload {
    public static final Type<RipperdocCraftPayload> TYPE =
            new Type<>(Sandevistan.id("ripperdoc_craft"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RipperdocCraftPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, RipperdocCraftPayload::recipeId,
                    RipperdocCraftPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
