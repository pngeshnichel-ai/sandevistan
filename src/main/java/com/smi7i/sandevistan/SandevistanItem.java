package com.smi7i.sandevistan;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Позвоночный киберимплант «Сандевистан» (обычный и экспериментальный Дэвида из Cyberpunk: Edgerunners).
 */
public class SandevistanItem extends Item {
    private final boolean david;

    public SandevistanItem(boolean david, Properties properties) {
        super(properties);
        this.david = david;
    }

    public boolean isDavid() {
        return david;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        if (david) {
            tooltip.accept(Component.translatable("item.sandevistan.sandevistan_david.corp")
                    .withStyle(ChatFormatting.YELLOW));
            tooltip.accept(Component.translatable("item.sandevistan.sandevistan_david.desc")
                    .withStyle(ChatFormatting.GRAY));
            tooltip.accept(Component.translatable("item.sandevistan.sandevistan_david.stats")
                    .withStyle(ChatFormatting.GREEN));
            tooltip.accept(Component.translatable("item.sandevistan.sandevistan_david.warning")
                    .withStyle(ChatFormatting.RED));
        } else {
            tooltip.accept(Component.translatable("item.sandevistan.sandevistan.corp")
                    .withStyle(ChatFormatting.AQUA));
            tooltip.accept(Component.translatable("item.sandevistan.sandevistan.desc")
                    .withStyle(ChatFormatting.GRAY));
            tooltip.accept(Component.translatable("item.sandevistan.sandevistan.stats")
                    .withStyle(ChatFormatting.GREEN));
        }
    }
}
