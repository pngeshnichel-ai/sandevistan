package com.smi7i.sandevistan;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Серверная логика всех 3 вариаций Клинков Богомола «Арасака» (слот Arms):
 * - PHYSICAL (Клинки богомола): +10.0 урона, кровотечение (Wither) + ослабление (Weakness);
 * - THERMAL (Термические клинки богомола): +8.0 урона, поджиг цели и огненные партиклы;
 * - ELECTRIC (Электрические клинки богомола): +8.0 урона, ELECTRIC_SPARK, звук разряда и оглушение (Slowness + Mining Fatigue).
 */
public final class MantisBladesServer {
    public static final Identifier DAMAGE_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blades_damage");
    public static final Identifier SPEED_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blades_speed");
    public static final Identifier REACH_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_blades_reach");

    private static final double SPEED_BONUS = 2.4;
    private static final double REACH_BONUS = 0.75;
    private static final float THERMAL_FIRE_SECONDS = 4.0F;
    private static final float THERMAL_LUNGE_FIRE_SECONDS = 5.0F;

    public static final double LUNGE_RANGE = 11.0;
    public static final int LUNGE_COOLDOWN_TICKS = 60;       // 3.0 сек
    public static final int LUNGE_COOLDOWN_SANDY_TICKS = 30; // 1.5 сек под Сандевистаном
    private static final int LUNGE_ACTIVE_TICKS = 11;

    private static final Map<UUID, Long> LUNGE_COOLDOWN_UNTIL = new HashMap<>();
    private static final Map<UUID, ActiveLunge> ACTIVE_LUNGES = new HashMap<>();

    private static final class ActiveLunge {
        int ticksLeft;
        final int targetId;
        final MantisVariant variant;
        boolean struck;

        ActiveLunge(int ticksLeft, int targetId, MantisVariant variant) {
            this.ticksLeft = ticksLeft;
            this.targetId = targetId;
            this.variant = variant;
        }
    }

    private MantisBladesServer() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(MantisBladesServer::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            LUNGE_COOLDOWN_UNTIL.remove(id);
            ACTIVE_LUNGES.remove(id);
        });
        // Пока Клинки Богомола активированы, использование предметов и блоков руками заблокировано
        UseItemCallback.EVENT.register((player, world, hand) ->
                isDeployed(player) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) ->
                isDeployed(player) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    @Nullable
    public static MantisVariant getVariant(@Nullable Player player) {
        if (player == null) return null;
        return MantisVariant.fromStack(player.getAttachedOrCreate(ModAttachments.ARMS_IMPLANT));
    }

    public static boolean hasMantisBlades(@Nullable Player player) {
        return getVariant(player) != null;
    }

    public static boolean isDeployed(@Nullable Player player) {
        return hasMantisBlades(player) && ModAttachments.isMantisActive(player) && !ModAttachments.hasMech(player);
    }

    /** Пока Клинки Богомола активированы, они полностью занимают руки (взять предмет поверх них нельзя). */
    public static boolean isCombatReady(@Nullable Player player) {
        return isDeployed(player);
    }

    /** «Компенсатор памяти» (Скелет): срезает оставшийся кулдаун выпада Клинков Богомола на fraction (0.15..0.35). */
    public static boolean reduceLungeCooldownByFraction(ServerPlayer player, float fraction) {
        Long until = LUNGE_COOLDOWN_UNTIL.get(player.getUUID());
        if (until == null || fraction <= 0.0F) return false;
        long now = player.level().getGameTime();
        long rem = until - now;
        if (rem <= 1L) return false;
        long cut = Math.max(1L, Math.round(rem * fraction));
        LUNGE_COOLDOWN_UNTIL.put(player.getUUID(), Math.max(now, until - cut));
        return true;
    }

    public static void onToggle(ServerPlayer player) {
        MantisVariant variant = getVariant(player);
        if (variant == null || ModAttachments.hasMech(player) || player.isSpectator() || !player.isAlive()) {
            if (ModAttachments.isMantisActive(player)) {
                player.setAttached(ModAttachments.MANTIS_ACTIVE, false);
            }
            return;
        }

        boolean next = !ModAttachments.isMantisActive(player);
        player.setAttached(ModAttachments.MANTIS_ACTIVE, next);

        // При активации клинков автоматически переключаемся на пустой слот хотбара, если такой есть
        if (next && !player.getMainHandItem().isEmpty()) {
            for (int i = 0; i < 9; i++) {
                if (player.getInventory().getItem(i).isEmpty()) {
                    player.getInventory().setSelectedSlot(i);
                    player.connection.send(new ClientboundSetHeldSlotPacket(i));
                    break;
                }
            }
        }

        ServerLevel level = player.level();
        if (next) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.MANTIS_DEPLOY, SoundSource.PLAYERS, 0.85F, 1.05F);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 0.45F, 1.70F);
            switch (variant) {
                case PHYSICAL -> {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            ModSounds.MANTIS_SWING, SoundSource.PLAYERS, 0.55F, 1.25F);
                    level.sendParticles(ParticleTypes.CRIT,
                            player.getX(), player.getY() + 1.15, player.getZ(),
                            8, 0.3, 0.2, 0.3, 0.08);
                }
                case THERMAL -> {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.38F, 1.75F);
                    level.sendParticles(ParticleTypes.FLAME,
                            player.getX(), player.getY() + 1.15, player.getZ(),
                            10, 0.35, 0.2, 0.35, 0.05);
                }
                case ELECTRIC -> {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            ModSounds.BOOM_ZAP, SoundSource.PLAYERS, 0.55F, 1.35F);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            player.getX(), player.getY() + 1.15, player.getZ(),
                            14, 0.35, 0.25, 0.35, 0.12);
                }
            }
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.MANTIS_RETRACT, SoundSource.PLAYERS, 0.80F, 1.0F);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PISTON_CONTRACT, SoundSource.PLAYERS, 0.45F, 1.50F);
            switch (variant) {
                case PHYSICAL -> level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.32F, 1.85F);
                case THERMAL -> {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.28F, 1.85F);
                    level.sendParticles(ParticleTypes.SMOKE,
                            player.getX(), player.getY() + 1.1, player.getZ(),
                            6, 0.25, 0.15, 0.25, 0.02);
                }
                case ELECTRIC -> level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        player.getX(), player.getY() + 1.1, player.getZ(),
                        6, 0.25, 0.15, 0.25, 0.06);
            }
        }
    }

    public static void onLunge(ServerPlayer player, int targetEntityId) {
        MantisVariant variant = getVariant(player);
        if (variant == null || !isCombatReady(player) || player.isSpectator() || !player.isAlive()) return;
        if (player.isPassenger()) return;

        ServerLevel level = player.level();
        long now = level.getGameTime();
        long until = LUNGE_COOLDOWN_UNTIL.getOrDefault(player.getUUID(), 0L);
        if (now < until) return;

        boolean sandy = SandevistanManager.isActive(player);
        int baseCd = sandy ? LUNGE_COOLDOWN_SANDY_TICKS : LUNGE_COOLDOWN_TICKS;
        int cd = Math.max(8, Math.round(KiroshiServer.getLungeCooldownTicks(player, baseCd)
                * PerkManager.dashAndLungeCooldownMult(player)));
        LUNGE_COOLDOWN_UNTIL.put(player.getUUID(), now + cd);
        PerkManager.onDashTriggered(player);

        LivingEntity locked = null;
        if (targetEntityId >= 0) {
            Entity e = level.getEntity(targetEntityId);
            if (e instanceof LivingEntity living && living != player && living.isAlive()
                    && living.distanceToSqr(player) <= (LUNGE_RANGE + 1.5) * (LUNGE_RANGE + 1.5)) {
                locked = living;
            }
        }

        Vec3 dir;
        double speed;
        if (locked != null) {
            Vec3 to = locked.position().add(0.0, locked.getBbHeight() * 0.45, 0.0)
                    .subtract(player.position().add(0.0, 0.6, 0.0));
            double dist = to.length();
            dir = dist > 1.0E-4 ? to.scale(1.0 / dist) : player.getLookAngle();
            speed = Math.min(2.15, Math.max(1.35, 0.85 + dist * 0.14));
        } else {
            dir = player.getLookAngle().normalize();
            speed = 1.55;
        }
        if (sandy) speed *= 1.15;

        double vy = Math.max(0.20, Math.min(0.68, dir.y * speed + 0.18));
        player.setDeltaMovement(dir.x * speed, vy, dir.z * speed);
        player.hurtMarked = true;
        player.fallDistance = 0.0F;
        if (player.invulnerableTime < 6) {
            player.invulnerableTime = 6;
        }

        ACTIVE_LUNGES.put(player.getUUID(),
                new ActiveLunge(LUNGE_ACTIVE_TICKS, locked != null ? locked.getId() : -1, variant));
        // «Нанопокрытие»: 100% рикошет снарядов на 1.5с после Lunge + риск перегрузки 81-100%
        SkinImplantServer.grantNanoDeflectWindow(player, SkinImplantServer.NANO_DASH_DEFLECT_TICKS);
        CyberwareCapacity.onActiveAbilityUse(player, 0.18F);

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.MANTIS_SWING, SoundSource.PLAYERS, 0.90F, sandy ? 1.25F : 1.05F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.65F, 1.35F);
        switch (variant) {
            case PHYSICAL -> {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BREEZE_SLIDE, SoundSource.PLAYERS, 0.70F, sandy ? 1.5F : 1.25F);
                level.sendParticles(ParticleTypes.CRIT,
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        16, 0.35, 0.35, 0.35, 0.14);
            }
            case THERMAL -> {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.85F, sandy ? 1.45F : 1.2F);
                level.sendParticles(ParticleTypes.FLAME,
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        18, 0.35, 0.35, 0.35, 0.12);
                level.sendParticles(ParticleTypes.LAVA,
                        player.getX(), player.getY() + 0.9, player.getZ(),
                        6, 0.25, 0.25, 0.25, 0.08);
            }
            case ELECTRIC -> {
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.BOOM_ZAP, SoundSource.PLAYERS, 0.85F, sandy ? 1.45F : 1.2F);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        player.getX(), player.getY() + 1.0, player.getZ(),
                        24, 0.4, 0.35, 0.4, 0.18);
            }
        }
    }

    /** Вызывается из PlayerMantisAttackMixin после обычной атаки игрока с пустой рукой. */
    public static void onMeleeAttack(ServerPlayer player, Entity target) {
        MantisVariant variant = getVariant(player);
        if (variant == null || !isCombatReady(player)) return;
        if (!(target instanceof LivingEntity living) || !living.isAlive()) return;

        ServerLevel level = player.level();
        double cx = living.getX();
        double cy = living.getY() + living.getBbHeight() * 0.55;
        double cz = living.getZ();

        level.playSound(null, cx, cy, cz,
                ModSounds.MANTIS_HIT, SoundSource.PLAYERS, 0.72F, 1.05F);
        level.playSound(null, cx, cy, cz,
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.45F, 1.45F);

        switch (variant) {
            case PHYSICAL -> {
                // Кровотечение (короткий Wither) + ослабление (Weakness)
                living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0, false, true));
                living.addEffect(new MobEffectInstance(MobEffects.WITHER, 50, 0, false, true));
                level.sendParticles(ParticleTypes.CRIT, cx, cy, cz, 10, 0.25, 0.25, 0.25, 0.10);
                level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, cx, cy, cz, 4, 0.2, 0.2, 0.2, 0.05);
            }
            case THERMAL -> {
                living.igniteForSeconds(THERMAL_FIRE_SECONDS);
                level.sendParticles(ParticleTypes.FLAME, cx, cy, cz, 8, 0.25, 0.25, 0.25, 0.06);
                level.sendParticles(ParticleTypes.LAVA, cx, cy, cz, 3, 0.18, 0.18, 0.18, 0.04);
                level.playSound(null, cx, cy, cz,
                        SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.22F, 1.85F);
            }
            case ELECTRIC -> {
                // Краткое оглушение (Slowness + Mining Fatigue)
                living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 2, false, true));
                living.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 50, 2, false, true));
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, cx, cy, cz, 14, 0.3, 0.3, 0.3, 0.14);
                level.playSound(null, cx, cy, cz,
                        ModSounds.BOOM_ZAP, SoundSource.PLAYERS, 0.45F, 1.4F);
            }
        }
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            MantisVariant variant = getVariant(player);
            boolean equipped = variant != null;
            boolean inMech = ModAttachments.hasMech(player);
            if ((!equipped || inMech || !player.isAlive()) && ModAttachments.isMantisActive(player)) {
                player.setAttached(ModAttachments.MANTIS_ACTIVE, false);
            }

            boolean combat = isCombatReady(player) && variant != null;
            double tierMult = combat ? CyberwareUpgradeHelper.statMultiplier(player.getAttachedOrCreate(ModAttachments.ARMS_IMPLANT)) : 1.0;
            double dmg = combat ? variant.damageBonus * tierMult : 0.0;
            setModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), DAMAGE_ID, dmg,
                    AttributeModifier.Operation.ADD_VALUE, combat);
            setModifier(player.getAttribute(Attributes.ATTACK_SPEED), SPEED_ID, SPEED_BONUS,
                    AttributeModifier.Operation.ADD_VALUE, combat);
            setModifier(player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE), REACH_ID, REACH_BONUS,
                    AttributeModifier.Operation.ADD_VALUE, combat);
        }

        if (ACTIVE_LUNGES.isEmpty()) return;
        Iterator<Map.Entry<UUID, ActiveLunge>> it = ACTIVE_LUNGES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ActiveLunge> entry = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            ActiveLunge lunge = entry.getValue();
            if (player == null || !player.isAlive() || !isCombatReady(player)) {
                it.remove();
                continue;
            }

            player.fallDistance = 0.0F;
            ServerLevel level = player.level();
            switch (lunge.variant) {
                case PHYSICAL -> level.sendParticles(ParticleTypes.CRIT,
                        player.getX(), player.getY() + 0.95, player.getZ(), 4, 0.22, 0.25, 0.22, 0.05);
                case THERMAL -> level.sendParticles(ParticleTypes.FLAME,
                        player.getX(), player.getY() + 0.95, player.getZ(), 4, 0.22, 0.25, 0.22, 0.03);
                case ELECTRIC -> level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        player.getX(), player.getY() + 0.95, player.getZ(), 6, 0.25, 0.25, 0.25, 0.08);
            }

            if (!lunge.struck) {
                LivingEntity hit = findLungeImpactTarget(player, level, lunge.targetId);
                if (hit != null) {
                    lunge.struck = true;
                    applyLungeStrike(player, level, hit, lunge.variant);
                    Vec3 vel = player.getDeltaMovement();
                    player.setDeltaMovement(vel.x * 0.25, Math.min(vel.y, 0.12), vel.z * 0.25);
                    player.hurtMarked = true;
                }
            }

            lunge.ticksLeft--;
            if (lunge.ticksLeft <= 0 || (lunge.struck && lunge.ticksLeft <= 6)) {
                it.remove();
            }
        }
    }

    private static LivingEntity findLungeImpactTarget(ServerPlayer player, ServerLevel level, int preferredId) {
        if (preferredId >= 0) {
            Entity e = level.getEntity(preferredId);
            if (e instanceof LivingEntity living && living != player && living.isAlive()
                    && living.distanceToSqr(player) <= 2.75 * 2.75) {
                return living;
            }
        }
        AABB box = player.getBoundingBox().inflate(1.35, 0.75, 1.35);
        List<LivingEntity> nearby = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !e.isSpectator() && !player.isAlliedTo(e));
        LivingEntity closest = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : nearby) {
            double d = e.distanceToSqr(player);
            if (d < bestDist) {
                bestDist = d;
                closest = e;
            }
        }
        return closest;
    }

    private static void applyLungeStrike(ServerPlayer player, ServerLevel level, LivingEntity primary, MantisVariant variant) {
        applyVariantEffect(primary, variant, true);
        primary.hurtServer(level, player.damageSources().playerAttack(player), variant.lungeDamage);
        boolean killed = !primary.isAlive();

        AABB cleaveBox = primary.getBoundingBox().inflate(1.8, 0.8, 1.8);
        for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, cleaveBox,
                e -> e != player && e != primary && e.isAlive() && !e.isSpectator() && !player.isAlliedTo(e))) {
            applyVariantEffect(other, variant, false);
            other.hurtServer(level, player.damageSources().playerAttack(player), variant.lungeCleaveDamage);
            if (!other.isAlive()) killed = true;
        }

        // Перк Реакции «Кровавый танец» (восстановлен): убийство выпадом Lunge сбрасывает КД и лечит 2 HP
        if (killed && PerkManager.has(player, PerkNode.REFLEX_BLOOD_DANCE)) {
            LUNGE_COOLDOWN_UNTIL.remove(player.getUUID());
            player.heal(2.0F);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.85F, 1.65F);
            level.sendParticles(ParticleTypes.HEART,
                    player.getX(), player.getY() + 1.4, player.getZ(), 4, 0.25, 0.2, 0.25, 0.02);
            PerkManager.sync(player, PerkSyncPayload.EVENT_BLOOD_DANCE_RESET);
        }

        double cx = primary.getX();
        double cy = primary.getY() + primary.getBbHeight() * 0.55;
        double cz = primary.getZ();

        level.sendParticles(ParticleTypes.SWEEP_ATTACK, cx, cy, cz, 2, 0.35, 0.2, 0.35, 0.0);
        level.sendParticles(ParticleTypes.CRIT, cx, cy, cz, 12, 0.35, 0.35, 0.35, 0.12);
        level.playSound(null, cx, cy, cz,
                SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 1.15F);
        level.playSound(null, cx, cy, cz,
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.95F, 1.3F);

        switch (variant) {
            case PHYSICAL -> level.sendParticles(ParticleTypes.DAMAGE_INDICATOR,
                    cx, cy, cz, 10, 0.4, 0.4, 0.4, 0.08);
            case THERMAL -> {
                level.sendParticles(ParticleTypes.FLAME, cx, cy, cz, 22, 0.45, 0.4, 0.45, 0.14);
                level.sendParticles(ParticleTypes.LAVA, cx, cy, cz, 10, 0.3, 0.3, 0.3, 0.09);
                level.playSound(null, cx, cy, cz,
                        SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.75F, 1.35F);
            }
            case ELECTRIC -> {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, cx, cy, cz, 28, 0.5, 0.45, 0.5, 0.22);
                level.playSound(null, cx, cy, cz,
                        ModSounds.BOOM_ZAP, SoundSource.PLAYERS, 0.85F, 1.15F);
            }
        }
    }

    private static void applyVariantEffect(LivingEntity target, MantisVariant variant, boolean primary) {
        switch (variant) {
            case PHYSICAL -> {
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, primary ? 100 : 60, primary ? 1 : 0, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, primary ? 70 : 40, 0, false, true));
            }
            case THERMAL -> target.igniteForSeconds(primary ? THERMAL_LUNGE_FIRE_SECONDS : 3.0F);
            case ELECTRIC -> {
                target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, primary ? 80 : 50, primary ? 3 : 2, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, primary ? 80 : 50, 2, false, true));
            }
        }
    }

    private static void setModifier(AttributeInstance attr, Identifier id, double amount,
                                    AttributeModifier.Operation op, boolean on) {
        if (attr == null) return;
        AttributeModifier existing = attr.getModifier(id);
        if (on) {
            if (existing != null && Math.abs(existing.amount() - amount) < 1.0E-5 && existing.operation() == op) {
                return;
            }
            if (existing != null) attr.removeModifier(id);
            attr.addTransientModifier(new AttributeModifier(id, amount, op));
        } else if (existing != null) {
            attr.removeModifier(id);
        }
    }
}
