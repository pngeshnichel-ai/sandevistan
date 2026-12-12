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
 * Иммуноблокаторы (Cyberpunk: Edgerunners):
 * - Мгновенно снимают 1.5–2 уровня киберпсихоза и убирают красные глитчи/перегрузку экрана;
 * - На 60 секунд замедляют накопление киберпсихоза на 50%;
 * - Повторный укол во время действия баффа вызывает лёгкую тошноту на 5 секунд.
 */
public class ImmunoblockerItem extends Item {
    public ImmunoblockerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            SandevistanManager.applyImmunoblocker(serverPlayer);
            if (!serverPlayer.getAbilities().instabuild) {
                stack.shrink(1);
            }
            serverPlayer.getCooldowns().addCooldown(stack, 12);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.sandevistan.immunoblocker.corp")
                .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("item.sandevistan.immunoblocker.desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("item.sandevistan.immunoblocker.stats")
                .withStyle(ChatFormatting.GREEN));
        tooltip.accept(Component.translatable("item.sandevistan.immunoblocker.warning")
                .withStyle(ChatFormatting.GOLD));
    }
}
