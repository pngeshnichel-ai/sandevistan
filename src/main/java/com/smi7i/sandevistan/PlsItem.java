package com.smi7i.sandevistan;

import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Готовый имплант рук «Система запуска снарядов» (Projectile Launch System) / «Ручная пушка Мейна».
 * Усиливается через общее древо характеристик персонажа (Техника, Сила, Хладнокровие — [K] -> НАВЫКИ).
 */
public class PlsItem extends Item {
    private final PlsVariant variant;

    public PlsItem(PlsVariant variant, Properties properties) {
        super(properties);
        this.variant = variant;
    }

    public PlsVariant getVariant() {
        return variant;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable(variant.iconic
                        ? "item.sandevistan.pls_maine.corp"
                        : "item.sandevistan.pls.corp")
                .withStyle(variant.iconic ? ChatFormatting.GOLD : ChatFormatting.RED));

        float mult = CyberwareUpgradeHelper.statMultiplier(stack);
        tooltip.accept(Component.translatable("item.sandevistan.pls.stats",
                        String.format(Locale.ROOT, "%.1f", variant.baseExplosionPower * mult),
                        String.format(Locale.ROOT, "%.1f", variant.chargedExplosionPower * mult),
                        String.format(Locale.ROOT, "%.1f", variant.baseCooldownTicks / 20.0F))
                .withStyle(variant.tooltipColor));

        String effectKey = switch (variant) {
            case PHYSICAL -> "item.sandevistan.pls_physical.desc";
            case THERMAL -> "item.sandevistan.pls_thermal.desc";
            case ELECTRIC -> "item.sandevistan.pls_electric.desc";
            case MAINE -> "item.sandevistan.pls_maine.desc";
        };
        tooltip.accept(Component.translatable(effectKey).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("item.sandevistan.pls.controls").withStyle(ChatFormatting.DARK_AQUA));
    }
}
