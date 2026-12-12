package com.smi7i.sandevistan;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Серверная боевая логика всех 4 катан:
 * - Обычная Катана: +25% урона в Сандевистане + неоновый след взмаха;
 * - «Сатори»: 2.5x крит при ударе в падении и 3.0x крит во время активного Сандевистана;
 * - «Бякко»: мгновенный рывок к ближайшей цели (5 бл.) при ударе или ПКМ в Сандевистане + бафф скорости серии атак;
 * - Термокатана: поджиг на 5с, доп. огненный урон по бронированным целям + частицы пламени при взмахе.
 */
public final class KatanaServer {
    private static final Identifier BYAKKO_FLURRY_ID = Identifier.fromNamespaceAndPath("sandevistan", "byakko_flurry_speed");
    private static final double BYAKKO_FLURRY_BONUS = 0.42; // +42% скорости атаки в серии
    private static final int BYAKKO_FLURRY_TICKS = 80;      // 4 секунды
    private static final int BYAKKO_LUNGE_CD_TICKS = 16;    // 0.8с между рывками
    private static final double BYAKKO_LUNGE_RANGE = 5.5;

    private static final DustParticleOptions NEON_CYAN_DUST = new DustParticleOptions(0x2CE8F5, 1.0F);
    private static final DustParticleOptions NEON_GOLD_DUST = new DustParticleOptions(0xFFD43B, 1.05F);
    private static final DustParticleOptions NEON_FIRE_DUST = new DustParticleOptions(0xFF5A18, 1.15F);

    private static final Map<UUID, Integer> BYAKKO_FLURRY_LEFT = new HashMap<>();
    private static final Map<UUID, Long> BYAKKO_LUNGE_CD_UNTIL = new HashMap<>();

    private KatanaServer() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(KatanaServer::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            BYAKKO_FLURRY_LEFT.remove(id);
            BYAKKO_LUNGE_CD_UNTIL.remove(id);
        });
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            Integer left = BYAKKO_FLURRY_LEFT.get(id);
            boolean holdingByakko = KatanaType.fromStack(player.getMainHandItem()) == KatanaType.BYAKKO;
            boolean active = left != null && left > 0 && holdingByakko;
            if (left != null) {
                if (left <= 1) BYAKKO_FLURRY_LEFT.remove(id);
                else BYAKKO_FLURRY_LEFT.put(id, left - 1);
            }
            setSpeedModifier(player.getAttribute(Attributes.ATTACK_SPEED), active);
        }
    }

    /** Модификация урона и визуально-боевые эффекты всех 4 катан (вызывается из LivingEntityDamageMixin). */
    public static float modifyKatanaDamage(ServerPlayer attacker, LivingEntity target, float amount) {
        ItemStack held = attacker.getMainHandItem();
        KatanaType type = KatanaType.fromStack(held);
        if (type == null || amount <= 0.0F) return amount;

        boolean sandyActive = SandevistanManager.isActive(attacker);
        float tierMult = CyberwareUpgradeHelper.statMultiplier(held);
        // Масштабируем урон по тиру (Tier 1..5++)
        float result = amount * (0.85F + (tierMult - 0.72F) * 0.65F);

        ServerLevel level = attacker.level();

        switch (type) {
            case REGULAR -> {
                if (sandyActive) {
                    result *= 1.25F;
                    spawnSlashTrail(level, attacker, target, NEON_CYAN_DUST, false);
                }
            }
            case SATORI -> {
                boolean vanillaFallCrit = !attacker.onGround() && attacker.fallDistance > 0.0F
                        && !attacker.isInWater() && !attacker.onClimbable();
                if (sandyActive) {
                    // Целевой множитель 3.0x (если ванилла уже дала 1.5x крит — домножаем на 2.0x)
                    result *= vanillaFallCrit ? 2.0F : 3.0F;
                    level.sendParticles(ParticleTypes.CRIT,
                            target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                            18, 0.35, 0.35, 0.35, 0.18);
                    spawnSlashTrail(level, attacker, target, NEON_CYAN_DUST, false);
                    level.playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.95F, 1.45F);
                } else if (vanillaFallCrit) {
                    // Целевой множитель 2.5x при критическом ударе в падении (2.5 / 1.5 = 1.6667x поверх ваниллы)
                    result *= (2.5F / 1.5F);
                    level.sendParticles(ParticleTypes.CRIT,
                            target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                            14, 0.30, 0.30, 0.30, 0.14);
                    level.playSound(null, target.getX(), target.getY(), target.getZ(),
                            SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.85F, 1.30F);
                }
            }
            case BYAKKO -> {
                if (sandyActive) {
                    result *= 1.20F;
                    BYAKKO_FLURRY_LEFT.put(attacker.getUUID(), BYAKKO_FLURRY_TICKS);
                    setSpeedModifier(attacker.getAttribute(Attributes.ATTACK_SPEED), true);
                    spawnSlashTrail(level, attacker, target, NEON_GOLD_DUST, false);
                    // Если цель на краю дистанции — подтягиваемся вплотную с быстрым рывком
                    if (attacker.distanceTo(target) > 2.4F && attacker.distanceTo(target) <= BYAKKO_LUNGE_RANGE) {
                        snapTowards(attacker, target, level);
                    }
                }
            }
            case THERMAL -> {
                if (sandyActive) {
                    result *= 1.15F;
                }
                target.igniteForSeconds(5.0F);
                int armor = target.getArmorValue();
                if (armor > 0) {
                    // Доп. огненный урон по бронированным целям (растёт от брони цели и тира катаны)
                    result += (2.0F + armor * 0.35F) * tierMult;
                }
                spawnSlashTrail(level, attacker, target, NEON_FIRE_DUST, true);
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.42F, 1.55F);
            }
        }
        return result;
    }

    /** Рывок «Бякко» по ПКМ во время работы Сандевистана к ближайшей цели в радиусе 5 блоков. */
    public static boolean tryByakkoLunge(ServerPlayer player, ItemStack katana) {
        if (!SandevistanManager.isActive(player)) return false;
        ServerLevel level = player.level();
        long now = level.getGameTime();
        Long cdUntil = BYAKKO_LUNGE_CD_UNTIL.get(player.getUUID());
        if (cdUntil != null && now < cdUntil) return false;

        AABB box = player.getBoundingBox().inflate(BYAKKO_LUNGE_RANGE);
        Vec3 look = player.getLookAngle().normalize();
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !e.isSpectator() && player.hasLineOfSight(e));
        if (candidates.isEmpty()) return false;

        candidates.sort(Comparator.comparingDouble(e -> {
            Vec3 dir = e.position().subtract(player.position()).normalize();
            double align = look.dot(dir);
            return e.distanceToSqr(player) - align * 8.0;
        }));
        LivingEntity target = candidates.get(0);

        BYAKKO_LUNGE_CD_UNTIL.put(player.getUUID(), now + BYAKKO_LUNGE_CD_TICKS);
        BYAKKO_FLURRY_LEFT.put(player.getUUID(), BYAKKO_FLURRY_TICKS);
        setSpeedModifier(player.getAttribute(Attributes.ATTACK_SPEED), true);

        snapTowards(player, target, level);
        player.swing(InteractionHand.MAIN_HAND, true);

        float dmg = (6.5F + KatanaType.BYAKKO.damageBonus) * CyberwareUpgradeHelper.statMultiplier(katana);
        target.hurtServer(level, level.damageSources().playerAttack(player), dmg);
        spawnSlashTrail(level, player, target, NEON_GOLD_DUST, false);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.90F, 1.55F);
        return true;
    }

    private static void snapTowards(ServerPlayer player, LivingEntity target, ServerLevel level) {
        Vec3 from = player.position();
        Vec3 toTarget = target.position().subtract(from);
        double dist = toTarget.length();
        if (dist > 1.45) {
            Vec3 step = toTarget.normalize().scale(Math.min(dist - 1.25, 4.2));
            player.setDeltaMovement(step.x * 0.65, Math.max(0.08, step.y * 0.35), step.z * 0.65);
            player.hurtMarked = true;
            for (int i = 1; i <= 5; i++) {
                double t = i / 5.0;
                level.sendParticles(NEON_GOLD_DUST,
                        from.x + step.x * t, from.y + 1.0 + step.y * t, from.z + step.z * t,
                        3, 0.12, 0.12, 0.12, 0.02);
            }
        }
    }

    private static void spawnSlashTrail(ServerLevel level, ServerPlayer attacker, LivingEntity target,
                                        DustParticleOptions dust, boolean flame) {
        Vec3 center = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
        Vec3 right = attacker.getLookAngle().cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0E-4) right = new Vec3(1.0, 0.0, 0.0);
        else right = right.normalize();

        for (int i = -4; i <= 4; i++) {
            double frac = i / 4.0;
            double x = center.x + right.x * frac * 1.15;
            double y = center.y + frac * 0.38;
            double z = center.z + right.z * frac * 1.15;
            level.sendParticles(dust, x, y, z, 2, 0.06, 0.06, 0.06, 0.02);
            if (flame) {
                level.sendParticles(ParticleTypes.FLAME, x, y, z, 2, 0.08, 0.08, 0.08, 0.04);
            }
        }
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, center.x, center.y, center.z, 1, 0.0, 0.0, 0.0, 0.0);
    }

    private static void setSpeedModifier(AttributeInstance attr, boolean on) {
        if (attr == null) return;
        boolean has = attr.hasModifier(BYAKKO_FLURRY_ID);
        if (on && !has) {
            attr.addTransientModifier(new AttributeModifier(BYAKKO_FLURRY_ID, BYAKKO_FLURRY_BONUS,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        } else if (!on && has) {
            attr.removeModifier(BYAKKO_FLURRY_ID);
        }
    }
}
