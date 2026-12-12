package com.smi7i.sandevistan;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Киберимплант категории «Скелет» (Skeleton) для 6-го слота Киберимплантов.
 */
public class SkeletonImplantItem extends Item {
    private final SkeletonImplantType type;

    public SkeletonImplantItem(SkeletonImplantType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public SkeletonImplantType getType() {
        return type;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        String prefix = "item.sandevistan." + type.itemId;
        tooltip.accept(Component.translatable("item.sandevistan.skeleton.corp")
                .withStyle(ChatFormatting.RED));
        tooltip.accept(Component.translatable(prefix + ".desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(prefix + ".stats")
                .withStyle(type.tooltipColor));
    }
}
