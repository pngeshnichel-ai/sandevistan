package com.smi7i.sandevistan;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Прогрессия игрока в системе навыков (Perks) и Репутации (Street Cred):
 * - streetCred: накопительные очки опыта репутации (каждые 100 = +1 уровень и +1 очко навыков);
 * - perkPoints: доступные очки навыков;
 * - perkRanks: карта прокачанных узлов (nodeId -> текущий ранг);
 * - xpMilestone: последний ванильный уровень XP, кратный 5, за который уже начислено очко навыков;
 * - reputation: рейтинг «Репутации» у Рипердока (0..100) для доступа к высоким тирам (20/50/80) и скидок (50+).
 */
public record PerkData(int streetCred, int perkPoints, Map<String, Integer> perkRanks, int xpMilestone, int reputation) {
    public static final int CRED_PER_LEVEL = 100;
    public static final int MAX_REPUTATION = 100;

    public static final PerkData EMPTY = new PerkData(0, 0, Map.of(), 0, 0);

    public static final Codec<PerkData> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.INT.optionalFieldOf("street_cred", 0).forGetter(PerkData::streetCred),
            Codec.INT.optionalFieldOf("perk_points", 0).forGetter(PerkData::perkPoints),
            Codec.unboundedMap(Codec.STRING, Codec.INT)
                    .optionalFieldOf("perk_ranks", Map.of())
                    .forGetter(PerkData::perkRanks),
            Codec.INT.optionalFieldOf("xp_milestone", 0).forGetter(PerkData::xpMilestone),
            Codec.INT.optionalFieldOf("reputation", -1).forGetter(PerkData::reputation)
    ).apply(inst, (cred, pts, map, xpM, rep) -> {
        int safeCred = Math.max(0, cred);
        // Миграция старых сохранений: если поле reputation ещё не записано, вычисляем из накопленного streetCred
        int safeRep = rep < 0 ? Math.min(MAX_REPUTATION, safeCred / 15) : Math.max(0, Math.min(MAX_REPUTATION, rep));
        return new PerkData(safeCred, Math.max(0, pts), Map.copyOf(map), Math.max(0, xpM), safeRep);
    }));

    public static final StreamCodec<RegistryFriendlyByteBuf, PerkData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PerkData::streetCred,
            ByteBufCodecs.VAR_INT, PerkData::perkPoints,
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT),
            d -> new HashMap<>(d.perkRanks),
            ByteBufCodecs.VAR_INT, PerkData::xpMilestone,
            ByteBufCodecs.VAR_INT, PerkData::reputation,
            (cred, pts, map, xpM, rep) -> new PerkData(
                    Math.max(0, cred), Math.max(0, pts), Collections.unmodifiableMap(map),
                    Math.max(0, xpM), Math.max(0, Math.min(MAX_REPUTATION, rep)))
    );

    public int streetCredLevel() {
        return Math.max(1, 1 + streetCred / CRED_PER_LEVEL);
    }

    public int credIntoCurrentLevel() {
        return streetCred % CRED_PER_LEVEL;
    }

    public float credProgress() {
        return credIntoCurrentLevel() / (float) CRED_PER_LEVEL;
    }

    public float reputationProgress() {
        return Math.max(0.0F, Math.min(1.0F, reputation / (float) MAX_REPUTATION));
    }

    public int rankOf(PerkNode node) {
        return perkRanks.getOrDefault(node.id, 0);
    }

    public int totalSpentPoints() {
        int sum = 0;
        for (int v : perkRanks.values()) sum += Math.max(0, v);
        return sum;
    }

    public int pointsInBranch(PerkBranch branch) {
        int sum = 0;
        for (PerkNode node : PerkNode.values()) {
            if (node.branch == branch) {
                sum += rankOf(node);
            }
        }
        return sum;
    }

    /** Проверяет, выполнены ли требования родительского узла и тира для прокачки node. */
    public boolean meetsRequirements(PerkNode node) {
        PerkNode parent = node.parent();
        if (parent != null) {
            int pRank = rankOf(parent);
            if (pRank < parent.maxRank) return false;
        }
        return pointsInBranch(node.branch) >= node.minBranchPoints;
    }

    /** Можно ли вложить ещё 1 очко в узел node прямо сейчас. */
    public boolean canUpgrade(PerkNode node) {
        return perkPoints > 0 && rankOf(node) < node.maxRank && meetsRequirements(node);
    }

    public PerkData withUpgrade(PerkNode node) {
        if (!canUpgrade(node)) return this;
        Map<String, Integer> next = new HashMap<>(perkRanks);
        next.put(node.id, rankOf(node) + 1);
        return new PerkData(streetCred, perkPoints - 1, Collections.unmodifiableMap(next), xpMilestone, reputation);
    }

    public PerkData withRespec() {
        int refunded = totalSpentPoints();
        if (refunded <= 0) return this;
        return new PerkData(streetCred, perkPoints + refunded, Map.of(), xpMilestone, reputation);
    }

    public PerkData withAddedCred(int delta) {
        if (delta <= 0) return this;
        int oldLvl = streetCred / CRED_PER_LEVEL;
        int newCred = streetCred + delta;
        int newLvl = newCred / CRED_PER_LEVEL;
        int gainedPoints = Math.max(0, newLvl - oldLvl);
        return new PerkData(newCred, perkPoints + gainedPoints, perkRanks, xpMilestone, reputation);
    }

    public PerkData withAddedReputation(int delta) {
        if (delta <= 0 || reputation >= MAX_REPUTATION) return this;
        return new PerkData(streetCred, perkPoints, perkRanks, xpMilestone,
                Math.min(MAX_REPUTATION, reputation + delta));
    }

    public PerkData withReputation(int value) {
        return new PerkData(streetCred, perkPoints, perkRanks, xpMilestone,
                Math.max(0, Math.min(MAX_REPUTATION, value)));
    }

    public PerkData withAddedPerkPoints(int delta) {
        if (delta <= 0) return this;
        return new PerkData(streetCred, perkPoints + delta, perkRanks, xpMilestone, reputation);
    }

    public PerkData withXpMilestone(int newMilestone, int gainedPoints) {
        return new PerkData(streetCred, perkPoints + Math.max(0, gainedPoints), perkRanks, newMilestone, reputation);
    }
}
