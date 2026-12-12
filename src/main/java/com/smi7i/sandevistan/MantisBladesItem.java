package com.smi7i.sandevistan;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Клинки Богомола «Арасака» — имплант для слота рук (Arms) в 3 вариациях (Physical / Thermal / Electric).
 */
public class MantisBladesItem extends Item {
    private final MantisVariant variant;

    public MantisBladesItem(MantisVariant variant, Properties properties) {
        super(properties);
        this.variant = variant;
    }

    public MantisVariant getVariant() {
        return variant;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        String prefix = "item.sandevistan." + variant.itemId;
        tooltip.accept(Component.translatable("item.sandevistan.mantis_blades.corp")
                .withStyle(ChatFormatting.RED));
        tooltip.accept(Component.translatable(prefix + ".desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(prefix + ".stats")
                .withStyle(variant.tooltipColor));
        tooltip.accept(Component.translatable("item.sandevistan.mantis_blades.controls")
                .withStyle(ChatFormatting.DARK_AQUA));
    }
}
