package com.smi7i.sandevistan.mob;

import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.ModSounds;
import com.smi7i.sandevistan.PlsProjectileEntity;
import com.smi7i.sandevistan.PlsServer;
import com.smi7i.sandevistan.PlsVariant;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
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
 * Бандит «Мальстрём» (Maelstrom Ganger — агрессивный уличный киберпанк):
 * - Без ванильного оружия: 4 боевых билда с реальными 3D-имплантами рук мода + импланты ног:
 *   1) Клинки Богомола (Физические / Термические) — Lunge-рывок, кровотечение/поджог;
 *   2) Руки Гориллы (Физические / Термические) — заряд кулаков и Power Slam с отбрасыванием;
 *   3) Моноструна (Термическая / Физическая) — светящийся 4.5м AoE-хлыст;
 *   4) Система запуска снарядов (Физическая / Огненная) — залп PlsProjectileEntity раз в 6–8 сек;
 * - Награда: +2 Репутации, 1–3 Компонента Ур. 1 и 30% шанс на Компонент Ур. 2.
 */
public class MaelstromGangerEntity extends Monster implements CyberLoadoutCarrier {
    public static final int VARIANT_COUNT = 3;
    private static final int CHARGE_MAX = 14;
    private static final int PULSE_MAX = 8;

    private static final EntityDataAccessor<Integer> DATA_VARIANT =
            SynchedEntityData.defineId(MaelstromGangerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ARM_IMPLANT =
            SynchedEntityData.defineId(MaelstromGangerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ARM_ELEMENT =
            SynchedEntityData.defineId(MaelstromGangerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_DASHING =
            SynchedEntityData.defineId(MaelstromGangerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_ARM_DEPLOYED =
            SynchedEntityData.defineId(MaelstromGangerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ARM_CHARGE =
            SynchedEntityData.defineId(MaelstromGangerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ARM_PULSE =
            SynchedEntityData.defineId(MaelstromGangerEntity.class, EntityDataSerializers.INT);

    private static final DustParticleOptions RED_SPARK = new DustParticleOptions(0xFF1A28, 0.85F);

    private int dashCooldown = 30;
    private int dashVisualTicks = 0;
    private int abilityCooldown = 70;
    private int plsStowHold = 0;

    public MaelstromGangerEntity(EntityType<? extends MaelstromGangerEntity> type, Level level) {
        super(type, level);
        this.xpReward = 8;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 28.0)
                .add(Attributes.MOVEMENT_SPEED, 0.33)
                .add(Attributes.ATTACK_DAMAGE, 6.5)
                .add(Attributes.ARMOR, 3.0)
                .add(Attributes.FOLLOW_RANGE, 28.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VARIANT, 0);
        builder.define(DATA_ARM_IMPLANT, MobArmImplant.MANTIS.ordinal());
        builder.define(DATA_ARM_ELEMENT, 0);
        builder.define(DATA_DASHING, false);
        builder.define(DATA_ARM_DEPLOYED, false);
        builder.define(DATA_ARM_CHARGE, 0);
        builder.define(DATA_ARM_PULSE, 0);
    }

    public int getVariant() {
        return Math.floorMod(this.entityData.get(DATA_VARIANT), VARIANT_COUNT);
    }

    public void setVariant(int variant) {
        this.entityData.set(DATA_VARIANT, Math.floorMod(variant, VARIANT_COUNT));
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
        return Math.max(0, Math.min(2, this.entityData.get(DATA_ARM_ELEMENT)));
    }

    public void setArmElement(int element) {
        this.entityData.set(DATA_ARM_ELEMENT, Math.max(0, Math.min(2, element)));
    }

    public boolean isDashing() {
        return this.entityData.get(DATA_DASHING);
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
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.24, false));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.95));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers(MaelstromGangerEntity.class));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        RandomSource rand = level.getRandom();
        setVariant(rand.nextInt(VARIANT_COUNT));

        // Разнообразный кибер-арсенал банды Мальстрём (без ванильного оружия!)
        float roll = rand.nextFloat();
        if (roll < 0.35F) {
            setArmImplant(MobArmImplant.MANTIS);
            setArmElement(rand.nextFloat() < 0.45F ? 1 : 0); // Физические / Термические Клинки
        } else if (roll < 0.65F) {
            setArmImplant(MobArmImplant.GORILLA);
            setArmElement(rand.nextFloat() < 0.45F ? 1 : 0); // Физические / Термические Руки Гориллы
        } else if (roll < 0.80F) {
            setArmImplant(MobArmImplant.MONOWIRE);
            setArmElement(rand.nextFloat() < 0.55F ? 1 : 0); // Термическая / Физическая Моноструна
        } else {
            setArmImplant(MobArmImplant.PLS);
            setArmElement(rand.nextFloat() < 0.45F ? 1 : 0); // Физическая / Огненная PLS
        }
        return data;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity living) {
            MobArmImplant arm = getArmImplant();
            int elem = getArmElement();
            this.entityData.set(DATA_ARM_PULSE, PULSE_MAX);

            if (elem == 1) {
                living.igniteForSeconds(3.5F);
                level.sendParticles(ParticleTypes.FLAME, living.getX(), living.getY() + 1.0, living.getZ(),
                        8, 0.25, 0.25, 0.25, 0.05);
            } else {
                PlsServer.applyBleeding(level, living, null, 60);
                level.sendParticles(RED_SPARK, living.getX(), living.getY() + 1.0, living.getZ(),
                        8, 0.25, 0.25, 0.25, 0.05);
            }

            switch (arm) {
                case MANTIS -> level.playSound(null, living.getX(), living.getY(), living.getZ(),
                        ModSounds.MANTIS_HIT, SoundSource.HOSTILE, 0.72F, 1.05F);
                case GORILLA -> {
                    level.playSound(null, living.getX(), living.getY(), living.getZ(),
                            ModSounds.GORILLA_PUNCH, SoundSource.HOSTILE, 0.80F, 1.0F);
                    Vec3 away = living.position().subtract(this.position());
                    Vec3 horiz = new Vec3(away.x, 0.0, away.z);
                    if (horiz.lengthSqr() > 1.0E-4) horiz = horiz.normalize();
                    living.setDeltaMovement(living.getDeltaMovement().add(horiz.x * 0.55, 0.26, horiz.z * 0.55));
                    living.hurtMarked = true;
                }
                case MONOWIRE -> level.playSound(null, living.getX(), living.getY(), living.getZ(),
                        ModSounds.MONOWIRE_WHIP, SoundSource.HOSTILE, 0.72F, 1.15F);
                case PLS -> level.playSound(null, living.getX(), living.getY(), living.getZ(),
                        ModSounds.GORILLA_PUNCH, SoundSource.HOSTILE, 0.65F, 1.15F);
            }
        }
        return hit;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);

        if (dashCooldown > 0) dashCooldown--;
        if (abilityCooldown > 0) abilityCooldown--;
        if (dashVisualTicks > 0) {
            dashVisualTicks--;
            if (dashVisualTicks == 0) this.entityData.set(DATA_DASHING, false);
        }
        int pulse = this.entityData.get(DATA_ARM_PULSE);
        if (pulse > 0) this.entityData.set(DATA_ARM_PULSE, pulse - 1);

        LivingEntity target = this.getTarget();
        MobArmImplant arm = getArmImplant();

        // Клинки Богомола и Моноструна раскрыты на протяжении всего боя, а вне боя складываются
        if (arm == MobArmImplant.MANTIS || arm == MobArmImplant.MONOWIRE) {
            boolean wantDeploy = target != null && target.isAlive();
            if (wantDeploy != isArmDeployed()) {
                this.entityData.set(DATA_ARM_DEPLOYED, wantDeploy);
                SoundEvent snd = arm == MobArmImplant.MANTIS
                        ? (wantDeploy ? ModSounds.MANTIS_DEPLOY : ModSounds.MANTIS_RETRACT)
                        : (wantDeploy ? ModSounds.MONOWIRE_DEPLOY : ModSounds.MONOWIRE_RETRACT);
                level.playSound(null, this.getX(), this.getY(), this.getZ(), snd, SoundSource.HOSTILE, 0.55F, 1.10F);
            }
        } else if (arm == MobArmImplant.PLS && plsStowHold > 0) {
            plsStowHold--;
            if (plsStowHold == 0 && this.entityData.get(DATA_ARM_CHARGE) == 0) {
                this.entityData.set(DATA_ARM_DEPLOYED, false);
            }
        }

        // Обработка активной зарядки (PLS выстрел / Gorilla Power Slam / Mantis Lunge)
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
            if (charge >= CHARGE_MAX) {
                this.entityData.set(DATA_ARM_CHARGE, 0);
                this.entityData.set(DATA_ARM_PULSE, PULSE_MAX);
                switch (arm) {
                    case PLS -> {
                        firePlsAt(level, target);
                        this.plsStowHold = 18;
                        this.abilityCooldown = 120 + this.random.nextInt(41); // 6–8 сек
                    }
                    case GORILLA -> {
                        performGorillaPowerSlam(level);
                        this.abilityCooldown = 100 + this.random.nextInt(30);
                    }
                    case MANTIS -> {
                        performMantisLunge(level, target);
                        this.abilityCooldown = 85 + this.random.nextInt(25);
                    }
                    default -> {}
                }
            }
            return;
        }

        if (target == null || !target.isAlive() || !this.hasLineOfSight(target)) return;
        double distSqr = this.distanceToSqr(target);

        // Способность по типу импланта рук
        if (abilityCooldown <= 0) {
            switch (arm) {
                case PLS -> {
                    if (distSqr >= 25.0 && distSqr <= 289.0) {
                        this.entityData.set(DATA_ARM_DEPLOYED, true);
                        this.entityData.set(DATA_ARM_CHARGE, 1);
                        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                                SoundEvents.PISTON_EXTEND, SoundSource.HOSTILE, 0.55F, 1.55F);
                        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                                SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.HOSTILE, 0.45F, 1.35F);
                        return;
                    }
                }
                case GORILLA -> {
                    if (distSqr <= 16.0 && this.onGround()) {
                        this.entityData.set(DATA_ARM_CHARGE, 1);
                        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                                ModSounds.GORILLA_CHARGE, SoundSource.HOSTILE, 0.70F, 1.15F);
                        return;
                    }
                }
                case MANTIS -> {
                    if (distSqr >= 12.25 && distSqr <= 81.0 && this.onGround()) {
                        this.entityData.set(DATA_ARM_CHARGE, 1);
                        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                                ModSounds.MANTIS_SWING, SoundSource.HOSTILE, 0.65F, 0.85F);
                        return;
                    }
                }
                case MONOWIRE -> {
                    if (distSqr <= 22.0) {
                        performMonowireWhip(level, target);
                        this.abilityCooldown = 48 + this.random.nextInt(20);
                        return;
                    }
                }
            }
        }

        // Кибер-рывок / прыжок ногами при сближении (3.5..9.5 блоков)
        if (dashCooldown <= 0 && this.onGround() && distSqr >= 12.25 && distSqr <= 90.25) {
            Vec3 toTarget = target.position().subtract(this.position());
            Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
            if (horiz.lengthSqr() > 1.0E-4) {
                horiz = horiz.normalize();
                double dy = target.getY() - this.getY() > 1.2 ? 0.52 : 0.30;
                this.setDeltaMovement(horiz.x * 0.96, dy, horiz.z * 0.96);
                this.hurtMarked = true;
                this.dashCooldown = 75;
                this.dashVisualTicks = 10;
                this.entityData.set(DATA_DASHING, true);
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.BREEZE_JUMP, SoundSource.HOSTILE, 0.72F, 1.35F);
                level.sendParticles(RED_SPARK, this.getX(), this.getY() + 1.0, this.getZ(),
                        10, 0.3, 0.4, 0.3, 0.05);
                level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.2, this.getZ(),
                        6, 0.25, 0.1, 0.25, 0.04);
            }
        }
    }

    private void performMantisLunge(ServerLevel level, LivingEntity target) {
        Vec3 toTarget = target.position().subtract(this.position());
        Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
        if (horiz.lengthSqr() > 1.0E-4) horiz = horiz.normalize();
        this.setDeltaMovement(horiz.x * 1.28, 0.28, horiz.z * 1.28);
        this.hurtMarked = true;
        this.dashVisualTicks = 10;
        this.entityData.set(DATA_DASHING, true);
        this.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.MANTIS_SWING, SoundSource.HOSTILE, 0.85F, 1.25F);
        level.sendParticles(getArmElement() == 1 ? ParticleTypes.FLAME : RED_SPARK,
                this.getX(), this.getY() + 1.0, this.getZ(), 14, 0.4, 0.4, 0.4, 0.08);
    }

    private void performGorillaPowerSlam(ServerLevel level) {
        this.swing(InteractionHand.MAIN_HAND);
        double radius = 3.8;
        Vec3 c = this.position();
        AABB box = new AABB(c.x - radius, c.y - 1.5, c.z - radius, c.x + radius, c.y + 2.5, c.z + radius);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != this && !(e instanceof MaelstromGangerEntity) && e.isAlive() && !e.isSpectator());
        for (LivingEntity e : targets) {
            if (e.distanceToSqr(c) > radius * radius) continue;
            e.hurtServer(level, this.damageSources().mobAttack(this), 8.5F);
            Vec3 away = e.position().subtract(c);
            Vec3 horiz = new Vec3(away.x, 0.0, away.z);
            if (horiz.lengthSqr() > 1.0E-4) horiz = horiz.normalize();
            e.setDeltaMovement(e.getDeltaMovement().add(horiz.x * 0.85, 0.48, horiz.z * 0.85));
            e.hurtMarked = true;
            if (getArmElement() == 1) e.igniteForSeconds(4.0F);
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 35, 1, false, true));
        }
        level.playSound(null, c.x, c.y, c.z, ModSounds.GORILLA_SLAM, SoundSource.HOSTILE, 0.90F, 1.0F);
        level.sendParticles(getArmElement() == 1 ? ParticleTypes.FLAME : ParticleTypes.CLOUD,
                c.x, c.y + 0.25, c.z, 18, 1.2, 0.2, 1.2, 0.08);
    }

    private void performMonowireWhip(ServerLevel level, LivingEntity target) {
        this.swing(InteractionHand.MAIN_HAND);
        this.entityData.set(DATA_ARM_PULSE, PULSE_MAX);
        Vec3 from = this.getEyePosition().add(0.0, -0.25, 0.0);
        Vec3 to = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
        int elem = getArmElement();
        for (int i = 1; i <= 10; i++) {
            double t = i / 10.0;
            double px = Mth.lerp(t, from.x, to.x);
            double py = Mth.lerp(t, from.y, to.y);
            double pz = Mth.lerp(t, from.z, to.z);
            level.sendParticles(elem == 1 ? ParticleTypes.FLAME : RED_SPARK, px, py, pz, 1, 0.05, 0.05, 0.05, 0.01);
        }
        // Дуговой AoE-удар Моноструны в радиусе 4.6 блока по направлению взгляда
        AABB box = new AABB(this.position(), this.position()).inflate(4.6, 2.0, 4.6);
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != this && !(e instanceof MaelstromGangerEntity) && e.isAlive() && !e.isSpectator());
        for (LivingEntity v : victims) {
            if (v.distanceToSqr(this) > 21.5) continue;
            v.hurtServer(level, this.damageSources().mobAttack(this), 7.0F);
            if (elem == 1) v.igniteForSeconds(3.5F);
            else PlsServer.applyBleeding(level, v, null, 60);
        }
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.MONOWIRE_WHIP, SoundSource.HOSTILE, 0.80F, 1.15F);
    }

    private void firePlsAt(ServerLevel level, LivingEntity target) {
        PlsVariant v = getArmElement() == 1 ? PlsVariant.THERMAL : PlsVariant.PHYSICAL;
        PlsProjectileEntity rocket = new PlsProjectileEntity(level, this, v, false, false);
        Vec3 dir = target.position().add(0.0, target.getBbHeight() * 0.45, 0.0)
                .subtract(this.getX(), this.getEyeY() - 0.14, this.getZ());
        Vec3 norm = dir.lengthSqr() > 1.0E-4 ? dir.normalize() : this.getLookAngle();
        Vec3 spawn = new Vec3(this.getX(), this.getEyeY() - 0.14, this.getZ()).add(norm.scale(0.65));
        rocket.setPos(spawn.x, spawn.y, spawn.z);
        rocket.shoot(dir.x, dir.y + Math.sqrt(dir.x * dir.x + dir.z * dir.z) * 0.06, dir.z, 1.75F, 2.5F);
        level.addFreshEntity(rocket);

        level.playSound(null, spawn.x, spawn.y, spawn.z,
                SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 0.88F, 1.10F);
        level.sendParticles(ParticleTypes.FLAME, spawn.x, spawn.y, spawn.z, 8, 0.12, 0.12, 0.12, 0.05);
        level.sendParticles(ParticleTypes.SMOKE, spawn.x, spawn.y, spawn.z, 6, 0.14, 0.14, 0.14, 0.03);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide() && isDashing()) {
            this.level().addParticle(RED_SPARK,
                    this.getX() + (this.random.nextDouble() - 0.5) * 0.5,
                    this.getY() + 0.6 + this.random.nextDouble() * 0.9,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 0.5,
                    0.0, 0.02, 0.0);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        int t1 = 1 + this.random.nextInt(3);
        this.spawnAtLocation(level, new ItemStack(ModItems.ITEM_COMPONENT_TIER1, t1));
        if (this.random.nextFloat() < 0.30F) {
            this.spawnAtLocation(level, new ItemStack(ModItems.ITEM_COMPONENT_TIER2, 1));
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.VINDICATOR_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VINDICATOR_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VINDICATOR_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.78F + this.random.nextFloat() * 0.15F;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("maelstrom_variant", getVariant());
        output.putInt("maelstrom_arm", getArmImplant().ordinal());
        output.putInt("maelstrom_elem", getArmElement());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(input.getIntOr("maelstrom_variant", 0));
        setArmImplant(MobArmImplant.byOrdinal(input.getIntOr("maelstrom_arm", MobArmImplant.MANTIS.ordinal())));
        setArmElement(input.getIntOr("maelstrom_elem", 0));
    }
}
