package com.smi7i.sandevistan;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * «Ядро киберскелета Смэшера» (Smasher's Cyber-Core):
 * - Гарантированный дроп с финального босса Адама Смэшера;
 * - При использовании навсегда увеличивает базовый лимит вместимости киберпрограмм игрока на +25 (до +100).
 */
public class SmasherCyberCoreItem extends Item {
    public static final int BONUS_PER_CORE = 25;
    public static final int MAX_CORE_BONUS = 100;

    private static final DustParticleOptions CORE_RED = new DustParticleOptions(0xFF1E32, 1.25F);
    private static final DustParticleOptions CORE_CYAN = new DustParticleOptions(0x2CE8F5, 1.15F);

    public SmasherCyberCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }

        int currentBonus = ModAttachments.smasherCoreBonus(sp);
        if (currentBonus >= MAX_CORE_BONUS) {
            sp.sendSystemMessage(
                    Component.translatable("message.sandevistan.smasher_core_max", MAX_CORE_BONUS)
                            .withStyle(ChatFormatting.GOLD));
            sl.playSound(null, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                    ModSounds.QUICKHACK_FAIL, SoundSource.PLAYERS, 0.75F, 0.85F);
            return InteractionResult.FAIL;
        }

        int nextBonus = Math.min(MAX_CORE_BONUS, currentBonus + BONUS_PER_CORE);
        sp.setAttached(ModAttachments.SMASHER_CORE_BONUS, nextBonus);
        CyberwareCapacity.refreshPlayer(sp);

        if (!sp.getAbilities().instabuild) {
            stack.shrink(1);
        }
        sp.getCooldowns().addCooldown(stack, 40);

        sl.sendParticles(CORE_RED, sp.getX(), sp.getY() + 1.2, sp.getZ(), 24, 0.55, 0.65, 0.55, 0.08);
        sl.sendParticles(CORE_CYAN, sp.getX(), sp.getY() + 1.2, sp.getZ(), 20, 0.50, 0.60, 0.50, 0.08);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, sp.getX(), sp.getY() + 1.2, sp.getZ(), 28, 0.6, 0.7, 0.6, 0.14);
        sl.playSound(null, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.95F, 1.05F);
        sl.playSound(null, sp.getX(), sp.getY() + 1.0, sp.getZ(),
                SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.85F, 1.25F);

        int newLimit = CyberwareCapacity.maxCapacity(sp);
        sp.sendSystemMessage(Component.translatable("message.sandevistan.smasher_core_used",
                BONUS_PER_CORE, newLimit).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.sandevistan.smasher_cyber_core.corp")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        tooltip.accept(Component.translatable("item.sandevistan.smasher_cyber_core.desc", BONUS_PER_CORE)
                .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("item.sandevistan.smasher_cyber_core.cap", MAX_CORE_BONUS)
                .withStyle(ChatFormatting.GRAY));
    }
}
