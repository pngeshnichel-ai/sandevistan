package com.smi7i.sandevistan;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Руки гориллы (Gorilla Arms) — силовой киберимплант слота рук (Arms) в 3 вариациях.
 */
public class GorillaArmsItem extends Item {
    private final GorillaVariant variant;

    public GorillaArmsItem(GorillaVariant variant, Properties properties) {
        super(properties);
        this.variant = variant;
    }

    public GorillaVariant getVariant() {
        return variant;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        String prefix = "item.sandevistan." + variant.itemId;
        tooltip.accept(Component.translatable("item.sandevistan.gorilla_arms.corp")
                .withStyle(ChatFormatting.RED));
        tooltip.accept(Component.translatable(prefix + ".desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(prefix + ".stats")
                .withStyle(variant.tooltipColor));
        tooltip.accept(Component.translatable("item.sandevistan.gorilla_arms.controls")
                .withStyle(ChatFormatting.DARK_AQUA));
    }
}
