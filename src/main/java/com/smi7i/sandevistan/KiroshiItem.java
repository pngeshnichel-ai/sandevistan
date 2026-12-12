package com.smi7i.sandevistan;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Имплант глазной оптики «Кироси» для слота Головы (Head).
 */
public class KiroshiItem extends Item {
    private final KiroshiType type;

    public KiroshiItem(KiroshiType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public KiroshiType getType() {
        return type;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        String prefix = "item.sandevistan." + type.itemId;
        tooltip.accept(Component.translatable("item.sandevistan.kiroshi.corp")
                .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable(prefix + ".desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(prefix + ".stats")
                .withStyle(type.tooltipColor));
        tooltip.accept(Component.translatable("item.sandevistan.kiroshi.controls")
                .withStyle(ChatFormatting.DARK_AQUA));
    }
}
