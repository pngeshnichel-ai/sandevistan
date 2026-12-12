package com.smi7i.sandevistan.mob;

import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.ModSounds;
import com.smi7i.sandevistan.PlsProjectileEntity;
import com.smi7i.sandevistan.PlsServer;
import com.smi7i.sandevistan.PlsVariant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Киберпсих (Cyberpsycho — редкий мини-босс):
 * - Без ванильного оружия: всегда носит 3D «Сандевистан Дэвида» на спине + «Укреплённые лодыжки» + один из 3 смертоносных билдов рук:
 *   1) «Ручная пушка Мейна» / Огненная PLS (40%) — заряженные залпы со светящейся рукой;
 *   2) Термические / Электрические Клинки Богомола (35%) — серия Lunge-выпадов под Сандевистаном;
 *   3) Термические / Электрические Руки Гориллы (25%) — Сейсмический Power Slam после прыжка;
 * - 130 HP, 14 брони, красный ServerBossEvent («Киберпсих»), глитч-частицы, шлейф силуэтов и ударная волна раз в 8 сек;
 * - Награда: +15 Репутации, 2–3 Компонента Ур. 4 и гарантированно 1–2 Компонента Ур. 5.
 */
public class CyberpsychoEntity extends Monster implements CyberLoadoutCarrier {
    private static final int CHARGE_MAX = 22;
    private static final int PULSE_MAX = 10;

    private static final EntityDataAccessor<Integer> DATA_ARM_IMPLANT =
            SynchedEntityData.defineId(CyberpsychoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ARM_ELEMENT =
            SynchedEntityData.defineId(CyberpsychoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SANDY_TICKS =
            SynchedEntityData.defineId(CyberpsychoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SHOCKWAVE_WINDUP =
            SynchedEntityData.defineId(CyberpsychoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_ARM_DEPLOYED =
            SynchedEntityData.defineId(CyberpsychoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ARM_CHARGE =
            SynchedEntityData.defineId(CyberpsychoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ARM_PULSE =
            SynchedEntityData.defineId(CyberpsychoEntity.class, EntityDataSerializers.INT);

    private static final DustParticleOptions GLITCH_RED = new DustParticleOptions(0xFF1430, 1.05F);
    private static final DustParticleOptions GLITCH_PURPLE = new DustParticleOptions(0xB824FF, 0.95F);
    private static final double BOSSBAR_RANGE = 32.0;
    private static final int SHOCKWAVE_INTERVAL = 160; // 8 секунд
    private static final int SHOCKWAVE_WINDUP_TICKS = 12;

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            this.getUUID(),
            Component.translatable("entity.sandevistan.cyberpsycho"),
            BossEvent.BossBarColor.RED,
            BossEvent.BossBarOverlay.NOTCHED_10
    );

    private int sandyCooldown = 55;
    private int shockwaveCooldown = 110;
    private int highJumpCooldown = 80;
    private int armAbilityCooldown = 60;
    private int plsStowHold = 0;

    public CyberpsychoEntity(EntityType<? extends CyberpsychoEntity> type, Level level) {
        super(type, level);
        this.xpReward = 45;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 130.0)
                .add(Attributes.ARMOR, 14.0)
                .add(Attributes.ARMOR_TOUGHNESS, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.ATTACK_DAMAGE, 10.5)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.60)
                .add(Attributes.SAFE_FALL_DISTANCE, 12.0)
                .add(Attributes.FOLLOW_RANGE, 36.0);
    }

    public static boolean checkCyberpsychoSpawnRules(EntityType<CyberpsychoEntity> type, ServerLevelAccessor level,
                                                     EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        if (!Monster.checkMonsterSpawnRules(type, level, reason, pos, random)) return false;
        AABB area = new AABB(pos).inflate(96.0, 48.0, 96.0);
        return level.getEntitiesOfClass(CyberpsychoEntity.class, area).isEmpty() && random.nextFloat() < 0.25F;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ARM_IMPLANT, MobArmImplant.PLS.ordinal());
        builder.define(DATA_ARM_ELEMENT, 3); // MAINE
        builder.define(DATA_SANDY_TICKS, 0);
        builder.define(DATA_SHOCKWAVE_WINDUP, 0);
        builder.define(DATA_ARM_DEPLOYED, false);
        builder.define(DATA_ARM_CHARGE, 0);
        builder.define(DATA_ARM_PULSE, 0);
    }

    @Override
    public MobArmImplant getArmImplant() {
        return MobArmImplant.byOrdinal(this.entityData.get(DATA_ARM_IMPLANT));
    }

    public void setArmImplant(MobArmImplant implant) {
        this.entityData.set(DATA_ARM_IMPLANT, implant.ordinal());
    }

    @Override
    public int getArmElement() {
        return Math.max(0, Math.min(3, this.entityData.get(DATA_ARM_ELEMENT)));
    }

    public void setArmElement(int element) {
        this.entityData.set(DATA_ARM_ELEMENT, Math.max(0, Math.min(3, element)));
    }

    @Override
    public MobArmImplant.BackImplant getBackImplant() {
        return MobArmImplant.BackImplant.SANDEVISTAN_DAVID;
    }

    @Override
    public boolean isBackImplantActive() {
        return isSandevistanDashing() || getShockwaveWindup() > 0;
    }

    public int getSandyTicks() {
        return this.entityData.get(DATA_SANDY_TICKS);
    }

    public boolean isSandevistanDashing() {
        return getSandyTicks() > 0;
    }

    public int getShockwaveWindup() {
        return this.entityData.get(DATA_SHOCKWAVE_WINDUP);
    }

    @Override
    public boolean isArmDeployed() {
        return this.entityData.get(DATA_ARM_DEPLOYED);
    }

    @Override
    public float getArmChargeProgress() {
        return Mth.clamp(this.entityData.get(DATA_ARM_CHARGE) / (float) CHARGE_MAX, 0.0F, 1.0F);
    }

    @Override
    public float getArmActionPulse() {
        return Mth.clamp(this.entityData.get(DATA_ARM_PULSE) / (float) PULSE_MAX, 0.0F, 1.0F);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.28, false));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.90));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        RandomSource rand = level.getRandom();
        float roll = rand.nextFloat();
        if (roll < 0.40F) {
            setArmImplant(MobArmImplant.PLS);
            setArmElement(rand.nextFloat() < 0.72F ? 3 : 1); // Ручная пушка Мейна / Огненная PLS
        } else if (roll < 0.75F) {
            setArmImplant(MobArmImplant.MANTIS);
            setArmElement(rand.nextBoolean() ? 1 : 2); // Термические / Электрические Клинки Богомола
        } else {
            setArmImplant(MobArmImplant.GORILLA);
            setArmElement(rand.nextBoolean() ? 1 : 2); // Термические / Электрические Руки Гориллы
        }
        return data;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity living) {
            this.entityData.set(DATA_ARM_PULSE, PULSE_MAX);
            int elem = getArmElement();
            if (elem == 1) {
                living.igniteForSeconds(4.5F);
            } else if (elem == 2) {
                living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 2, false, true));
            } else {
                PlsServer.applyBleeding(level, living, null, 70);
            }
            SoundEvent hitSnd = switch (getArmImplant()) {
                case MANTIS -> ModSounds.MANTIS_HIT;
                case GORILLA -> ModSounds.GORILLA_SLAM;
                case MONOWIRE -> ModSounds.MONOWIRE_WHIP;
                case PLS -> ModSounds.GORILLA_PUNCH;
            };
            level.playSound(null, living.getX(), living.getY(), living.getZ(), hitSnd, SoundSource.HOSTILE, 0.80F, 0.95F);
            level.sendParticles(GLITCH_RED, living.getX(), living.getY() + 1.0, living.getZ(),
                    10, 0.3, 0.3, 0.3, 0.06);
        }
        return hit;
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        if (name != null) {
            this.bossEvent.setName(this.getDisplayName());
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        this.bossEvent.removeAllPlayers();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);

        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        Set<ServerPlayer> inRange = new HashSet<>(level.getEntitiesOfClass(
                ServerPlayer.class, this.getBoundingBox().inflate(BOSSBAR_RANGE),
                p -> p.isAlive() && !p.isSpectator() && p.distanceToSqr(this) <= BOSSBAR_RANGE * BOSSBAR_RANGE
        ));
        for (ServerPlayer sp : inRange) this.bossEvent.addPlayer(sp);
        for (ServerPlayer sp : List.copyOf(this.bossEvent.getPlayers())) {
            if (!inRange.contains(sp)) this.bossEvent.removePlayer(sp);
        }

        int sandy = getSandyTicks();
        if (sandy > 0) this.entityData.set(DATA_SANDY_TICKS, sandy - 1);
        int pulse = this.entityData.get(DATA_ARM_PULSE);
        if (pulse > 0) this.entityData.set(DATA_ARM_PULSE, pulse - 1);

        LivingEntity target = this.getTarget();
        MobArmImplant arm = getArmImplant();

        if (arm == MobArmImplant.MANTIS) {
            boolean wantDeploy = target != null && target.isAlive();
            if (wantDeploy != isArmDeployed()) {
                this.entityData.set(DATA_ARM_DEPLOYED, wantDeploy);
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        wantDeploy ? ModSounds.MANTIS_DEPLOY : ModSounds.MANTIS_RETRACT,
                        SoundSource.HOSTILE, 0.65F, 0.90F);
            }
        } else if (arm == MobArmImplant.PLS && plsStowHold > 0) {
            plsStowHold--;
            if (plsStowHold == 0 && this.entityData.get(DATA_ARM_CHARGE) == 0) {
                this.entityData.set(DATA_ARM_DEPLOYED, false);
            }
        }

        if (sandyCooldown > 0) sandyCooldown--;
        if (shockwaveCooldown > 0) shockwaveCooldown--;
        if (highJumpCooldown > 0) highJumpCooldown--;
        if (armAbilityCooldown > 0) armAbilityCooldown--;

        int windup = getShockwaveWindup();
        if (windup > 0) {
            windup--;
            this.entityData.set(DATA_SHOCKWAVE_WINDUP, windup);
            level.sendParticles(GLITCH_RED, this.getX(), this.getY() + 1.0, this.getZ(), 8, 0.7, 0.5, 0.7, 0.05);
            level.sendParticles(GLITCH_PURPLE, this.getX(), this.getY() + 1.0, this.getZ(), 6, 0.6, 0.5, 0.6, 0.05);
            if (windup == 0) unleashShockwave(level);
            return;
        }

        int charge = this.entityData.get(DATA_ARM_CHARGE);
        if (charge > 0) {
            if (target == null || !target.isAlive()) {
                this.entityData.set(DATA_ARM_CHARGE, 0);
                if (arm == MobArmImplant.PLS) this.entityData.set(DATA_ARM_DEPLOYED, false);
                return;
            }
            this.getLookControl().setLookAt(target, 30.0F, 30.0F);
            charge++;
            this.entityData.set(DATA_ARM_CHARGE, charge);
            if (charge % 3 == 0) {
                level.sendParticles(getArmElement() == 2 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.FLAME,
                        this.getX(), this.getY() + 1.35, this.getZ(), 5, 0.28, 0.22, 0.28, 0.06);
            }
            if (charge >= CHARGE_MAX) {
                this.entityData.set(DATA_ARM_CHARGE, 0);
                this.entityData.set(DATA_ARM_PULSE, PULSE_MAX);
                switch (arm) {
                    case PLS -> {
                        fireChargedPls(level, target);
                        this.plsStowHold = 22;
                        this.armAbilityCooldown = 115 + this.random.nextInt(35);
                    }
                    case MANTIS -> {
                        performSandevistanMantisLunge(level, target);
                        this.armAbilityCooldown = 75 + this.random.nextInt(25);
                    }
                    case GORILLA -> {
                        performSeismicGorillaSlam(level);
                        this.armAbilityCooldown = 95 + this.random.nextInt(30);
                    }
                    default -> {}
                }
            }
            return;
        }

        if (target == null || !target.isAlive()) return;
        double distSqr = this.distanceToSqr(target);

        // 1. Круговая ударная волна раз в 8 секунд (160 тиков)
        if (shockwaveCooldown <= 0 && distSqr <= 81.0) {
            this.shockwaveCooldown = SHOCKWAVE_INTERVAL;
            this.entityData.set(DATA_SHOCKWAVE_WINDUP, SHOCKWAVE_WINDUP_TICKS);
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                    ModSounds.PSYCHOSIS_START, SoundSource.HOSTILE, 0.85F, 1.25F);
            return;
        }

        // 2. Главная способность импланта рук (PLS заряженный залп / Mantis Sandevistan Lunge / Gorilla Seismic Slam)
        if (armAbilityCooldown <= 0 && this.hasLineOfSight(target)) {
            if (arm == MobArmImplant.PLS && distSqr >= 25.0 && distSqr <= 576.0) {
                this.entityData.set(DATA_ARM_DEPLOYED, true);
                this.entityData.set(DATA_ARM_CHARGE, 1);
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        ModSounds.MANTIS_DEPLOY, SoundSource.HOSTILE, 0.65F, 0.78F);
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        ModSounds.GORILLA_CHARGE, SoundSource.HOSTILE, 0.75F, 1.10F);
                return;
            } else if (arm == MobArmImplant.MANTIS && distSqr >= 16.0 && distSqr <= 196.0 && this.onGround()) {
                this.entityData.set(DATA_ARM_CHARGE, 1);
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        ModSounds.START, SoundSource.HOSTILE, 0.75F, 0.90F);
                return;
            } else if (arm == MobArmImplant.GORILLA && distSqr <= 25.0 && this.onGround()) {
                this.entityData.set(DATA_ARM_CHARGE, 1);
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        ModSounds.GORILLA_CHARGE, SoundSource.HOSTILE, 0.85F, 0.95F);
                return;
            }
        }

        // 3. Высокий гидравлический прыжок «Укреплённых лодыжек» к цели
        if (highJumpCooldown <= 0 && this.onGround() && distSqr >= 30.0 && distSqr <= 256.0) {
            Vec3 toTarget = target.position().subtract(this.position());
            Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
            if (horiz.lengthSqr() > 1.0E-4) {
                horiz = horiz.normalize();
                double vy = target.getY() - this.getY() > 1.0 ? 0.88 : 0.76;
                this.setDeltaMovement(horiz.x * 0.92, vy, horiz.z * 0.92);
                this.hurtMarked = true;
                this.fallDistance = 0.0F;
                this.highJumpCooldown = 120;
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.BREEZE_JUMP, SoundSource.HOSTILE, 0.90F, 1.15F);
                level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.1, this.getZ(),
                        14, 0.35, 0.08, 0.35, 0.08);
                return;
            }
        }

        // 4. Сверхбыстрый рывок Сандевистана (оставляет шлейф призрачных силуэтов)
        if (sandyCooldown <= 0 && this.onGround() && distSqr >= 16.0 && distSqr <= 324.0 && this.hasLineOfSight(target)) {
            Vec3 toTarget = target.position().subtract(this.position());
            Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
            if (horiz.lengthSqr() > 1.0E-4) {
                horiz = horiz.normalize();
                this.setDeltaMovement(horiz.x * 1.42, 0.30, horiz.z * 1.42);
                this.hurtMarked = true;
                this.sandyCooldown = 105;
                this.entityData.set(DATA_SANDY_TICKS, 18);
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        ModSounds.START, SoundSource.HOSTILE, 0.85F, 0.82F);
                level.sendParticles(GLITCH_RED, this.getX(), this.getY() + 1.0, this.getZ(), 16, 0.4, 0.7, 0.4, 0.08);
            }
        }
    }

    private void performSandevistanMantisLunge(ServerLevel level, LivingEntity target) {
        Vec3 toTarget = target.position().subtract(this.position());
        Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
        if (horiz.lengthSqr() > 1.0E-4) horiz = horiz.normalize();
        this.setDeltaMovement(horiz.x * 1.65, 0.32, horiz.z * 1.65);
        this.hurtMarked = true;
        this.entityData.set(DATA_SANDY_TICKS, 18);
        this.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.MANTIS_SWING, SoundSource.HOSTILE, 0.95F, 1.05F);
        level.sendParticles(getArmElement() == 2 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.FLAME,
                this.getX(), this.getY() + 1.0, this.getZ(), 20, 0.5, 0.5, 0.5, 0.14);
    }

    private void performSeismicGorillaSlam(ServerLevel level) {
        this.swing(InteractionHand.MAIN_HAND);
        double radius = 5.5;
        Vec3 c = this.position();
        AABB box = new AABB(c.x - radius, c.y - 2.0, c.z - radius, c.x + radius, c.y + 3.0, c.z + radius);
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != this && e.isAlive() && !e.isSpectator());
        for (LivingEntity e : victims) {
            if (e.distanceToSqr(c) > radius * radius) continue;
            e.hurtServer(level, this.damageSources().mobAttack(this), 11.0F);
            Vec3 away = e.position().subtract(c);
            Vec3 horiz = new Vec3(away.x, 0.0, away.z);
            if (horiz.lengthSqr() > 1.0E-4) horiz = horiz.normalize();
            e.setDeltaMovement(e.getDeltaMovement().add(horiz.x * 1.15, 0.68, horiz.z * 1.15));
            e.hurtMarked = true;
            if (getArmElement() == 1) e.igniteForSeconds(5.0F);
            if (getArmElement() == 2) {
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 3, false, true));
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1, false, true));
            }
        }
        level.playSound(null, c.x, c.y, c.z, ModSounds.GORILLA_SLAM, SoundSource.HOSTILE, 1.15F, 0.80F);
        level.playSound(null, c.x, c.y, c.z, ModSounds.BOOM_ZAP, SoundSource.HOSTILE, 0.80F, 1.15F);
        level.sendParticles(getArmElement() == 2 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.FLAME,
                c.x, c.y + 0.35, c.z, 34, 1.8, 0.35, 1.8, 0.16);
    }

    private void fireChargedPls(ServerLevel level, LivingEntity target) {
        PlsVariant v = getArmElement() == 1 ? PlsVariant.THERMAL : PlsVariant.MAINE;
        PlsProjectileEntity rocket = new PlsProjectileEntity(level, this, v, true, true);
        Vec3 origin = new Vec3(this.getX(), this.getEyeY() - 0.14, this.getZ());
        Vec3 dir = target.position().add(0.0, target.getBbHeight() * 0.45, 0.0).subtract(origin);
        Vec3 norm = dir.lengthSqr() > 1.0E-4 ? dir.normalize() : this.getLookAngle();
        Vec3 spawn = origin.add(norm.scale(0.75));
        rocket.setPos(spawn.x, spawn.y, spawn.z);
        float speed = v == PlsVariant.MAINE ? 2.45F : 2.15F;
        rocket.shoot(dir.x, dir.y + Math.sqrt(dir.x * dir.x + dir.z * dir.z) * 0.03, dir.z, speed, 1.2F);
        level.addFreshEntity(rocket);

        level.playSound(null, spawn.x, spawn.y, spawn.z,
                SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 1.15F, v == PlsVariant.MAINE ? 0.68F : 0.88F);
        level.playSound(null, spawn.x, spawn.y, spawn.z,
                ModSounds.BOOM_ZAP, SoundSource.HOSTILE, 0.65F, 1.25F);
        level.sendParticles(ParticleTypes.FLAME, spawn.x, spawn.y, spawn.z, 16, 0.18, 0.18, 0.18, 0.07);
        level.sendParticles(ParticleTypes.SMOKE, spawn.x, spawn.y, spawn.z, 10, 0.16, 0.16, 0.16, 0.04);
    }

    private void unleashShockwave(ServerLevel level) {
        double radius = 6.5;
        Vec3 center = this.position();
        AABB box = new AABB(center.x - radius, center.y - 2.0, center.z - radius,
                center.x + radius, center.y + 3.5, center.z + radius);
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != this && e.isAlive() && !e.isSpectator());

        for (LivingEntity e : victims) {
            double d = Math.sqrt(e.distanceToSqr(center));
            if (d > radius) continue;
            Vec3 away = e.position().subtract(center);
            Vec3 horiz = new Vec3(away.x, 0.0, away.z);
            if (horiz.lengthSqr() > 1.0E-4) horiz = horiz.normalize();
            double falloff = 1.0 - (d / (radius + 1.5));
            e.hurtServer(level, this.damageSources().mobAttack(this), (float) (6.0 + 4.0 * falloff));
            e.setDeltaMovement(e.getDeltaMovement().add(horiz.x * (0.75 + 0.45 * falloff), 0.72, horiz.z * (0.75 + 0.45 * falloff)));
            e.hurtMarked = true;
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2, false, true));
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1, false, true));
        }

        for (int i = 0; i < 32; i++) {
            double a = (i / 32.0) * Math.PI * 2.0;
            double rx = center.x + Math.cos(a) * 3.2;
            double rz = center.z + Math.sin(a) * 3.2;
            level.sendParticles(i % 2 == 0 ? GLITCH_RED : GLITCH_PURPLE, rx, center.y + 0.35, rz, 2, 0.15, 0.15, 0.15, 0.06);
        }
        level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.5, center.z, 3, 1.2, 0.25, 1.2, 0.0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y + 0.8, center.z, 26, 2.2, 0.5, 2.2, 0.15);
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.15F, 0.68F);
        level.playSound(null, center.x, center.y, center.z,
                ModSounds.BOOM_PUNCH, SoundSource.HOSTILE, 0.90F, 0.85F);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            int count = isSandevistanDashing() ? 4 : (this.tickCount % 2 == 0 ? 2 : 1);
            for (int i = 0; i < count; i++) {
                double px = this.getX() + (this.random.nextDouble() - 0.5) * 0.85;
                double py = this.getY() + 0.2 + this.random.nextDouble() * 1.75;
                double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 0.85;
                this.level().addParticle(this.random.nextBoolean() ? GLITCH_RED : GLITCH_PURPLE, px, py, pz, 0.0, 0.02, 0.0);
            }
            if (this.tickCount % 5 == 0) {
                this.level().addParticle(ParticleTypes.ELECTRIC_SPARK,
                        this.getX() + (this.random.nextDouble() - 0.5) * 0.6,
                        this.getY() + 0.9 + (this.random.nextDouble() - 0.5) * 0.8,
                        this.getZ() + (this.random.nextDouble() - 0.5) * 0.6,
                        0.0, 0.03, 0.0);
            }
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        int t4 = 2 + this.random.nextInt(2);
        int t5 = 1 + this.random.nextInt(2);
        this.spawnAtLocation(level, new ItemStack(ModItems.ITEM_COMPONENT_TIER4, t4));
        this.spawnAtLocation(level, new ItemStack(ModItems.ITEM_COMPONENT_TIER5, t5));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WITHER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_HURT;
    }

    @Override
    public float getVoicePitch() {
        return 0.62F + this.random.nextFloat() * 0.14F;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("cyberpsycho_arm", getArmImplant().ordinal());
        output.putInt("cyberpsycho_elem", getArmElement());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setArmImplant(MobArmImplant.byOrdinal(input.getIntOr("cyberpsycho_arm", MobArmImplant.PLS.ordinal())));
        setArmElement(input.getIntOr("cyberpsycho_elem", 3));
    }
}
