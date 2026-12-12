package com.smi7i.sandevistan;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * Боевые и тактические быстрые скрипты (Quickhacks) нетраннера:
 * - SHORT_CIRCUIT (3 RAM): мгновенный электроурон + бонус по броне / железным големам / мехам;
 * - OVERHEAT (2 RAM): поджиг изнутри и периодический термический урон;
 * - CONTAGION (4 RAM): яд + замедление с заражением соседних врагов в радиусе 5 блоков;
 * - CYBERPSYCHOSIS (8 RAM): на 12с перенаправляет агрессию враждебного моба или вводит игрока в киберпсихоз;
 * - BLACKWALL_GATEWAY (6 RAM, только ИИ-чип «Капри»): цифровой разряд Чёрного заслона с цепным убийством.
 */
public enum QuickhackType {
    SHORT_CIRCUIT("short_circuit", "quickhack.sandevistan.short_circuit", "quickhack.sandevistan.short_circuit.tag", 3, 0.06F, 0x2CE8FF, true, false),
    OVERHEAT("overheat", "quickhack.sandevistan.overheat", "quickhack.sandevistan.overheat.tag", 2, 0.04F, 0xFF6A14, true, false),
    CONTAGION("contagion", "quickhack.sandevistan.contagion", "quickhack.sandevistan.contagion.tag", 4, 0.08F, 0x5AFF3C, true, false),
    CYBERPSYCHOSIS("cyberpsychosis", "quickhack.sandevistan.cyberpsychosis", "quickhack.sandevistan.cyberpsychosis.tag", 8, 0.20F, 0xFF2855, false, false),
    BLACKWALL_GATEWAY("blackwall_gateway", "quickhack.sandevistan.blackwall_gateway", "quickhack.sandevistan.blackwall_gateway.tag", 6, 0.16F, 0xFF1C3C, true, true);

    public final String id;
    public final String nameKey;
    public final String tagKey;
    public final int ramCost;
    public final float neuralLoad;
    public final int color;
    public final boolean combat;
    public final boolean capriOnly;

    QuickhackType(String id, String nameKey, String tagKey, int ramCost, float neuralLoad,
                  int color, boolean combat, boolean capriOnly) {
        this.id = id;
        this.nameKey = nameKey;
        this.tagKey = tagKey;
        this.ramCost = ramCost;
        this.neuralLoad = neuralLoad;
        this.color = color;
        this.combat = combat;
        this.capriOnly = capriOnly;
    }

    public String localizedName() {
        return Component.translatable(this.nameKey).getString();
    }

    public String localizedTag() {
        return Component.translatable(this.tagKey).getString();
    }

    public boolean isAvailableFor(@Nullable CyberdeckTier tier) {
        if (tier == null) return false;
        return !capriOnly || tier == CyberdeckTier.CAPRI;
    }

    public static List<QuickhackType> availableFor(@Nullable CyberdeckTier tier) {
        List<QuickhackType> list = new ArrayList<>();
        for (QuickhackType q : values()) {
            if (q.isAvailableFor(tier)) list.add(q);
        }
        return list;
    }

    public static QuickhackType byOrdinal(int ord) {
        QuickhackType[] vals = values();
        return (ord >= 0 && ord < vals.length) ? vals[ord] : SHORT_CIRCUIT;
    }
}
