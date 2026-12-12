package com.smi7i.sandevistan;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Кибердека (Cyberdeck) для слота спины (ОС) — альтернатива Сандевистану для нетраннера.
 */
public class CyberdeckItem extends Item {
    private final CyberdeckTier tier;

    public CyberdeckItem(CyberdeckTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public CyberdeckTier getTier() {
        return tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        String prefix = "item.sandevistan." + tier.itemId;
        String corpKey = tier == CyberdeckTier.CAPRI ? "item.sandevistan.cyberdeck_capri.corp" : "item.sandevistan.cyberdeck.corp";
        tooltip.accept(Component.translatable(corpKey)
                .withStyle(tier == CyberdeckTier.CAPRI ? ChatFormatting.GOLD : ChatFormatting.RED));
        tooltip.accept(Component.translatable(prefix + ".desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(prefix + ".stats")
                .withStyle(tier.tooltipColor));
        if (tier == CyberdeckTier.CAPRI) {
            tooltip.accept(Component.translatable("item.sandevistan.cyberdeck_capri.passive")
                    .withStyle(ChatFormatting.GOLD));
        }
        tooltip.accept(Component.translatable("item.sandevistan.cyberdeck.controls")
                .withStyle(ChatFormatting.DARK_AQUA));
    }
}
