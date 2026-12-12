package com.smi7i.sandevistan;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;

/**
 * Серверная логика быстрого слота расходников [X] (Иммуноблокатор, Максдок, Отскок):
 * - Общий кулдаун 4.5 секунды (90 тиков), синхронизируется клиенту через ModAttachments.CONSUMABLE_COOLDOWN;
 * - Шипение ингалятора + партиклы + мгновенное списание 1 ед. из CONSUMABLE_SLOT.
 */
public final class ConsumableSlotServer {
    public static final int COOLDOWN_TICKS = 90; // 4.5 секунды

    private ConsumableSlotServer() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(ConsumableSlotServer::tick);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            int cd = ModAttachments.consumableCooldown(player);
            if (cd > 0) {
                player.setAttached(ModAttachments.CONSUMABLE_COOLDOWN, cd - 1);
            }
        }
    }

    public static void startCooldown(ServerPlayer player) {
        player.setAttached(ModAttachments.CONSUMABLE_COOLDOWN, COOLDOWN_TICKS);
    }

    public static void onUseKeyPressed(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) return;
        if (ModAttachments.consumableCooldown(player) > 0) return;

        ItemStack stack = player.getAttachedOrCreate(ModAttachments.CONSUMABLE_SLOT);
        if (stack.isEmpty() || !QuickConsumableSlot.isQuickConsumable(stack)) return;

        boolean applied = false;
        InhalerType inhaler = InhalerType.fromStack(stack);
        if (inhaler != null) {
            applied = applyInhalerEffect(player, inhaler);
        } else if (stack.is(ModItems.IMMUNOBLOCKER)) {
            SandevistanManager.applyImmunoblocker(player);
            playInhalerHiss(player, 1.45F);
            applied = true;
        }

        if (!applied) return;

        if (!player.getAbilities().instabuild) {
            ItemStack updated = stack.copy();
            updated.shrink(1);
            player.setAttached(ModAttachments.CONSUMABLE_SLOT, updated.isEmpty() ? ItemStack.EMPTY : updated);
        }
        startCooldown(player);
    }

    public static boolean applyInhalerEffect(ServerPlayer player, InhalerType type) {
        player.heal(type.instantHeal);
        if (type.regenTicks > 0 && type.regenAmplifier >= 0) {
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, type.regenTicks, type.regenAmplifier, false, true));
        }

        playInhalerHiss(player, type.maxDoc ? 1.72F : 1.55F);

        ServerLevel level = player.level();
        level.sendParticles(type.maxDoc ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.HEART,
                player.getX(), player.getY() + 1.15, player.getZ(),
                type.maxDoc ? 10 : 6, 0.35, 0.35, 0.35, 0.05);
        level.sendParticles(ParticleTypes.CLOUD,
                player.getX(), player.getY() + 1.45, player.getZ(),
                5, 0.16, 0.10, 0.16, 0.03);
        return true;
    }

    private static void playInhalerHiss(ServerPlayer player, float pitch) {
        ServerLevel level = player.level();
        level.playSound(null, player.getX(), player.getY() + 1.2, player.getZ(),
                SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.38F, pitch);
        level.playSound(null, player.getX(), player.getY() + 1.2, player.getZ(),
                SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.35F, 1.65F);
    }
}
