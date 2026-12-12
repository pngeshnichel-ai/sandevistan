package com.smi7i.sandevistan;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * Киберпанк-катана (обычная или культовая). Поддерживает тиры Tier 1..5++ у Рипердока,
 * синергию с Сандевистаном, «Высокоплотным костным мозгом» и спец-рывок «Бякко» по ПКМ.
 */
public class KatanaItem extends Item {
    private final KatanaType type;

    public KatanaItem(KatanaType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public KatanaType getType() {
        return type;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (this.type == KatanaType.BYAKKO && hand == InteractionHand.MAIN_HAND) {
            if (!level.isClientSide() && player instanceof ServerPlayer sp) {
                if (KatanaServer.tryByakkoLunge(sp, player.getItemInHand(hand))) {
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        CyberwareTier tier = CyberwareUpgradeHelper.getTier(stack);
        if (type.iconic) {
            tooltip.accept(Component.translatable("tooltip.sandevistan.tier_iconic", tier.displayName())
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        } else {
            tooltip.accept(tier.displayName().copy().withStyle(tier.chatColor, ChatFormatting.BOLD));
        }
        String prefix = "item.sandevistan." + type.itemId;
        tooltip.accept(Component.translatable("item.sandevistan.katana.category").withStyle(ChatFormatting.RED));
        tooltip.accept(Component.translatable(prefix + ".desc").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(prefix + ".stats").withStyle(type.color));
        int effPct = Math.round(CyberwareUpgradeHelper.statMultiplier(stack) * 100.0F);
        tooltip.accept(Component.translatable("tooltip.sandevistan.chrome_efficiency", effPct).withStyle(tier.chatColor));
        if (CyberwareUpgradeHelper.canUpgrade(stack)) {
            tooltip.accept(Component.translatable("tooltip.sandevistan.visit_ripper").withStyle(ChatFormatting.RED));
        }
    }
}
