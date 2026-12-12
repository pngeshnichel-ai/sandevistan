package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

/**
 * 7 рангов улучшения киберимплантов в стиле Cyberpunk 2077 2.0:
 * Уровень 1 (0.5x нагрузки, урезанный) -> Уровень 3 (1.0x стандарт) -> Уровень 5++ (2.0x максимум).
 */
public enum CyberwareTier {
    TIER_1("tier.sandevistan.tier_1", "1", ChatFormatting.GRAY, 0xB8C0C8, 0.72F, 0.50F, 10, 1),
    TIER_2("tier.sandevistan.tier_2", "2", ChatFormatting.GREEN, 0x39E86B, 0.86F, 0.75F, 15, 2),
    TIER_3("tier.sandevistan.tier_3", "3", ChatFormatting.AQUA, 0x3AA8FF, 1.00F, 1.00F, 20, 3),
    TIER_4("tier.sandevistan.tier_4", "4", ChatFormatting.LIGHT_PURPLE, 0xC25BFF, 1.15F, 1.25F, 25, 4),
    TIER_5("tier.sandevistan.tier_5", "5", ChatFormatting.GOLD, 0xFF8C24, 1.32F, 1.50F, 30, 5),
    TIER_5_PLUS("tier.sandevistan.tier_5_plus", "5+", ChatFormatting.GOLD, 0xFFA824, 1.44F, 1.75F, 45, 5),
    TIER_5_PLUS_PLUS("tier.sandevistan.tier_5_plus_plus", "5++", ChatFormatting.YELLOW, 0xFFD43B, 1.58F, 2.00F, 0, 0);

    public final String translationKey;
    public final String shortLabel;
    public final ChatFormatting chatColor;
    public final int rgbColor;
    public final float statMult;
    public final float capacityMult;
    public final int upgradeCost;
    public final int requiredComponentTier;

    CyberwareTier(String translationKey, String shortLabel, ChatFormatting chatColor, int rgbColor,
                  float statMult, float capacityMult, int upgradeCost, int requiredComponentTier) {
        this.translationKey = translationKey;
        this.shortLabel = shortLabel;
        this.chatColor = chatColor;
        this.rgbColor = rgbColor;
        this.statMult = statMult;
        this.capacityMult = capacityMult;
        this.upgradeCost = upgradeCost;
        this.requiredComponentTier = requiredComponentTier;
    }

    public Component displayName() {
        return Component.translatable(this.translationKey);
    }

    public String localizedLabel() {
        return Component.translatable(this.translationKey).getString();
    }

    public boolean isMax() {
        return this == TIER_5_PLUS_PLUS;
    }

    @Nullable
    public CyberwareTier next() {
        int nextOrd = this.ordinal() + 1;
        CyberwareTier[] vals = values();
        return nextOrd < vals.length ? vals[nextOrd] : null;
    }

    @Nullable
    public Item requiredComponentItem() {
        return componentItemForTier(this.requiredComponentTier);
    }

    @Nullable
    public static Item componentItemForTier(int tier) {
        return switch (tier) {
            case 1 -> ModItems.ITEM_COMPONENT_TIER1;
            case 2 -> ModItems.ITEM_COMPONENT_TIER2;
            case 3 -> ModItems.ITEM_COMPONENT_TIER3;
            case 4 -> ModItems.ITEM_COMPONENT_TIER4;
            case 5 -> ModItems.ITEM_COMPONENT_TIER5;
            default -> null;
        };
    }

    public static CyberwareTier byOrdinal(int ord) {
        CyberwareTier[] vals = values();
        if (ord < 0) return TIER_1;
        if (ord >= vals.length) return TIER_5_PLUS_PLUS;
        return vals[ord];
    }
}
