package com.smi7i.sandevistan;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Серверная логика специализированных моделей оптики «Кироси»:
 * - «Часовой» (SENTRY): дальность взлома до 36 блоков и +25% регена RAM Кибердеки при активном сканере;
 * - «Оракул» (ORACLE): +10% урона ближнего боя по приоритетной цели (сохраняется до 15с после сканирования);
 * - «Василиск» (BASILISK): +20% шанс критического удара (x1.5) в ближнем бою и -20% КД рывка Lunge Клинков Богомола.
 */
public final class KiroshiServer {
    private static final int SCANNER_STATE_TTL_TICKS = 45;     // 2.25 сек между хартбитами клиента
    private static final int ORACLE_MARK_TTL_TICKS = 300;      // 15 сек удержания приоритетной цели
    private static final float SENTRY_RAM_REGEN_MULT = 1.25F;  // +25% реген RAM в сканере
    private static final float ORACLE_PRIORITY_DMG_MULT = 1.10F; // +10% ближний урон по приоритетной цели
    private static final float BASILISK_CRIT_CHANCE = 0.20F;   // +20% шанс крита в ближнем бою
    private static final float BASILISK_CRIT_MULT = 1.50F;
    private static final float BASILISK_LUNGE_CD_MULT = 0.80F; // -20% КД Lunge

    private static final Map<UUID, OpticsState> STATES = new HashMap<>();

    private static final class OpticsState {
        boolean scannerActive = false;
        long scannerUntilTick = 0L;
        int priorityTargetId = -1;
        long priorityUntilTick = 0L;
    }

    private KiroshiServer() {}

    public static void init() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                STATES.remove(handler.player.getUUID()));
    }

    @Nullable
    public static KiroshiType getType(@Nullable Player player) {
        if (player == null) return null;
        return KiroshiType.fromStack(player.getAttachedOrCreate(ModAttachments.HEAD_IMPLANT));
    }

    public static boolean hasAnyKiroshi(@Nullable Player player) {
        return getType(player) != null;
    }

    /** Максимальная дальность загрузки быстрых скриптов Кибердеки с учётом оптики. */
    public static double getQuickhackRange(@Nullable Player player) {
        KiroshiType type = getType(player);
        return type != null ? type.quickhackRange : CyberdeckServer.QUICKHACK_RANGE;
    }

    /** Кулдаун рывка Lunge Клинков Богомола с учётом «Кироси «Василиск»» (-20%). */
    public static int getLungeCooldownTicks(@Nullable Player player, int baseTicks) {
        if (getType(player) == KiroshiType.BASILISK) {
            return Math.max(8, Math.round(baseTicks * BASILISK_LUNGE_CD_MULT));
        }
        return baseTicks;
    }

    /** Обновляет состояние сканера и приоритетной цели с клиента. */
    public static void onClientState(ServerPlayer player, boolean scannerActive, int priorityTargetId) {
        long now = player.level().getGameTime();
        OpticsState st = STATES.computeIfAbsent(player.getUUID(), k -> new OpticsState());
        st.scannerActive = scannerActive;
        st.scannerUntilTick = scannerActive ? now + SCANNER_STATE_TTL_TICKS : 0L;

        if (priorityTargetId >= 0) {
            st.priorityTargetId = priorityTargetId;
            st.priorityUntilTick = now + ORACLE_MARK_TTL_TICKS;
        } else if (getType(player) != KiroshiType.ORACLE) {
            st.priorityTargetId = -1;
            st.priorityUntilTick = 0L;
        }
    }

    /** Множитель регенерации RAM Кибердеки: +25% при активном сканере с «Кироси «Часовой»». */
    public static float getRamRegenMultiplier(ServerPlayer player) {
        if (getType(player) != KiroshiType.SENTRY) return 1.0F;
        OpticsState st = STATES.get(player.getUUID());
        if (st == null || !st.scannerActive) return 1.0F;
        long now = player.level().getGameTime();
        return now <= st.scannerUntilTick ? SENTRY_RAM_REGEN_MULT : 1.0F;
    }

    /**
     * Модифицирует урон ближнего боя от игрока с «Кироси «Оракул»» или «Кироси «Василиск»».
     */
    public static float modifyMeleeDamage(ServerPlayer attacker, LivingEntity victim, DamageSource source, float amount) {
        if (amount <= 0.0F || attacker == victim) return amount;
        // Только прямой ближний бой (не снаряды, не магия, не огонь, не взрыв)
        if (source.getDirectEntity() != attacker) return amount;
        if (source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_EXPLOSION)
                || source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.WITCH_RESISTANT_TO)) {
            return amount;
        }

        KiroshiType type = getType(attacker);
        if (type == null) return amount;

        float out = amount;
        long now = attacker.level().getGameTime();

        // «Оракул»: +10% урона ближнего боя по помеченной приоритетной цели
        if (type == KiroshiType.ORACLE) {
            OpticsState st = STATES.get(attacker.getUUID());
            if (st != null && st.priorityTargetId == victim.getId() && now <= st.priorityUntilTick) {
                out *= ORACLE_PRIORITY_DMG_MULT;
                ServerLevel level = attacker.level();
                level.sendParticles(ParticleTypes.ENCHANTED_HIT,
                        victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ(),
                        6, 0.25, 0.25, 0.25, 0.05);
            }
        }

        // «Василиск»: +20% шанс критического удара (x1.5) в ближнем бою
        if (type == KiroshiType.BASILISK && attacker.getRandom().nextFloat() < BASILISK_CRIT_CHANCE) {
            out *= BASILISK_CRIT_MULT;
            ServerLevel level = attacker.level();
            level.sendParticles(ParticleTypes.CRIT,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.55, victim.getZ(),
                    14, 0.35, 0.35, 0.35, 0.14);
            level.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                    SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.72F, 1.22F);
        }

        return out;
    }
}
