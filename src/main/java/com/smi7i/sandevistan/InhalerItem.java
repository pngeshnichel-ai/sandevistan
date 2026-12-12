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

/** Лечебный ингалятор («Максдок» или «Отскок»). Работает и в быстром слоте [X], и при ПКМ из руки. */
public class InhalerItem extends Item {
    private final InhalerType type;

    public InhalerItem(InhalerType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public InhalerType getType() {
        return type;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (ModAttachments.consumableCooldown(player) > 0) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            if (ConsumableSlotServer.applyInhalerEffect(sp, this.type)) {
                if (!sp.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                ConsumableSlotServer.startCooldown(sp);
                sp.getCooldowns().addCooldown(stack, ConsumableSlotServer.COOLDOWN_TICKS);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.FAIL;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.sandevistan.inhaler.corp", type.tier)
                .withStyle(type.color, ChatFormatting.BOLD));
        if (type.maxDoc) {
            tooltip.accept(Component.translatable("item.sandevistan.maxdoc.desc", Math.round(type.instantHeal))
                    .withStyle(ChatFormatting.GREEN));
        } else {
            String roman = type.regenAmplifier >= 2 ? "III" : "II";
            tooltip.accept(Component.translatable("item.sandevistan.bounce_back.desc",
                    Math.round(type.instantHeal), roman, type.regenTicks / 20)
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        tooltip.accept(Component.translatable("item.sandevistan.inhaler.slot_hint")
                .withStyle(ChatFormatting.AQUA));
    }
}
