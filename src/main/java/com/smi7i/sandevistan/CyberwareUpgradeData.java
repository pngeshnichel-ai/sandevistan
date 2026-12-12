package com.smi7i.sandevistan;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Data Component киберимпланта: хранит текущий ранг улучшения (Ур. 1 .. Ур. 5++),
 * флаг культового статуса (Iconic) и бонусные характеристики.
 */
public record CyberwareUpgradeData(
        int tierOrdinal,
        boolean iconic,
        float bonusHealth,
        float bonusBlastRes,
        float bonusMeleeDmg,
        float bonusMeleeRes
) {
    public static final Codec<CyberwareUpgradeData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("tier").forGetter(CyberwareUpgradeData::tierOrdinal),
            Codec.BOOL.optionalFieldOf("iconic", false).forGetter(CyberwareUpgradeData::iconic),
            Codec.FLOAT.optionalFieldOf("bonus_health", 0.0F).forGetter(CyberwareUpgradeData::bonusHealth),
            Codec.FLOAT.optionalFieldOf("bonus_blast_res", 0.0F).forGetter(CyberwareUpgradeData::bonusBlastRes),
            Codec.FLOAT.optionalFieldOf("bonus_melee_dmg", 0.0F).forGetter(CyberwareUpgradeData::bonusMeleeDmg),
            Codec.FLOAT.optionalFieldOf("bonus_melee_res", 0.0F).forGetter(CyberwareUpgradeData::bonusMeleeRes)
    ).apply(instance, CyberwareUpgradeData::new));

    public static final StreamCodec<ByteBuf, CyberwareUpgradeData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CyberwareUpgradeData::tierOrdinal,
            ByteBufCodecs.BOOL, CyberwareUpgradeData::iconic,
            ByteBufCodecs.FLOAT, CyberwareUpgradeData::bonusHealth,
            ByteBufCodecs.FLOAT, CyberwareUpgradeData::bonusBlastRes,
            ByteBufCodecs.FLOAT, CyberwareUpgradeData::bonusMeleeDmg,
            ByteBufCodecs.FLOAT, CyberwareUpgradeData::bonusMeleeRes,
            CyberwareUpgradeData::new
    );

    public CyberwareTier tier() {
        return CyberwareTier.byOrdinal(tierOrdinal);
    }
}
