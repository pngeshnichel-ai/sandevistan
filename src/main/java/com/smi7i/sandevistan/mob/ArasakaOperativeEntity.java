package com.smi7i.sandevistan.mob;

import com.smi7i.sandevistan.CyberdeckServer;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.ModSounds;
import com.smi7i.sandevistan.PlsProjectileEntity;
import com.smi7i.sandevistan.PlsServer;
import com.smi7i.sandevistan.PlsVariant;
import com.smi7i.sandevistan.QuickhackFxPayload;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Боец «Арасаки» (Arasaka Operative — элитный корпоративный солдат):
 * - 3 каноничных архетипа и набора 3D-имплантов (без ванильного оружия!):
 *   0) Агент-нетраннер (костюм + очки): Электрическая/Физическая Моноструна или ЭМИ PLS + Кибердека (скрипты «Перегрев» / «Замыкание»);
 *   1) Тяжёлый штурмовик (чёрно-красная броня): ЭМИ PLS или Электрические/Термические Руки Гориллы (Power Slam) + Нанопокрытие (рикошет снарядов);
 *   2) Элитный боец (бело-чёрная броня): Электрические/Физические Клинки Богомола (Lunge) или ЭМИ PLS + 3D Сандевистан на спине + Нанопокрытие;
 * - Все варианты оснащены системой уклонения Керезников со шлейфом силуэтов;
 * - Награда: +5 Репутации, 1–2 Компонента Ур. 3 и 25% шанс на Компонент Ур. 4.
 */
public class ArasakaOperativeEntity extends Monster implements CyberLoadoutCarrier {
    public static final int VARIANT_COUNT = 3;
    private static final int CHARGE_MAX = 16;
    private static final int PULSE_MAX = 8;

    private static final EntityDataAccessor<Integer> DATA_VARIANT =
            SynchedEntityData.defineId(ArasakaOperativeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ARM_IMPLANT =
            SynchedEntityData.defineId(ArasakaOperativeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ARM_ELEMENT =
            SynchedEntityData.defineId(ArasakaOperativeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_ARM_DEPLOYED =
            SynchedEntityData.defineId(ArasakaOperativeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ARM_CHARGE =
            SynchedEntityData.defineId(ArasakaOperativeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ARM_PULSE =
            SynchedEntityData.defineId(ArasakaOperativeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_KERENZIKOV_TICKS =
            SynchedEntityData.defineId(ArasakaOperativeEntity.class, EntityDataSerializers.INT);

    private int dodgeCooldown = 0;
    private int quickhackCooldown = 70;

    public ArasakaOperativeEntity(EntityType<? extends ArasakaOperativeEntity> type, Level level) {
        super(type, level);
        this.xpReward = 14;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 45.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.MOVEMENT_SPEED, 0.30)
                .add(Attributes.ATTACK_DAMAGE, 7.5)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.25)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    public static boolean checkArasakaSpawnRules(EntityType<ArasakaOperativeEntity> type, ServerLevelAccessor level,
                                                 EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random) && random.nextFloat() < 0.45F;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VARIANT, 0);
        builder.define(DATA_ARM_IMPLANT, MobArmImplant.PLS.ordinal());
        builder.define(DATA_ARM_ELEMENT, 2); // ELECTRIC
        builder.define(DATA_ARM_DEPLOYED, false);
        builder.define(DATA_ARM_CHARGE, 0);
        builder.define(DATA_ARM_PULSE, 0);
        builder.define(DATA_KERENZIKOV_TICKS, 0);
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

    @Override
    public boolean isArmDeployed() {
        return this.entityData.get(DATA_ARM_DEPLOYED);
    }

    public void setArmDeployed(boolean deployed) {
        this.entityData.set(DATA_ARM_DEPLOYED, deployed);
    }

    @Override
    public float getArmChargeProgress() {
        return Mth.clamp(this.entityData.get(DATA_ARM_CHARGE) / (float) CHARGE_MAX, 0.0F, 1.0F);
    }

    public int getArmChargeTicks() {
        return this.entityData.get(DATA_ARM_CHARGE);
    }

    public void setArmChargeTicks(int ticks) {
        this.entityData.set(DATA_ARM_CHARGE, ticks);
    }

    @Override
    public float getArmActionPulse() {
        return Mth.clamp(this.entityData.get(DATA_ARM_PULSE) / (float) PULSE_MAX, 0.0F, 1.0F);
    }

    public void triggerArmPulse() {
        this.entityData.set(DATA_ARM_PULSE, PULSE_MAX);
    }

    public boolean isKerenzikovDodging() {
        return this.entityData.get(DATA_KERENZIKOV_TICKS) > 0;
    }

    @Override
    public MobArmImplant.BackImplant getBackImplant() {
        // Элитный боец в бело-чёрной броне носит видимый 3D Сандевистан на спине
        return getVariant() == 2 ? MobArmImplant.BackImplant.SANDEVISTAN : MobArmImplant.BackImplant.NONE;
    }

    @Override
    public boolean isBackImplantActive() {
        return getVariant() == 2 && isKerenzikovDodging();
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new ArasakaCyberwareCombatGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.88));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers(ArasakaOperativeEntity.class));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        RandomSource rand = level.getRandom();
        int v = rand.nextInt(VARIANT_COUNT);
        setVariant(v);
        switch (v) {
            case 0 -> { // Агент-нетраннер: Моноструна (60%) или ЭМИ PLS (40%) + Кибердека
                if (rand.nextFloat() < 0.60F) {
                    setArmImplant(MobArmImplant.MONOWIRE);
                    setArmElement(rand.nextFloat() < 0.65F ? 2 : 0); // ELECTRIC / PHYSICAL
                } else {
                    setArmImplant(MobArmImplant.PLS);
                    setArmElement(2); // ELECTRIC
                }
            }
            case 1 -> { // Тяжёлый штурмовик: ЭМИ PLS (60%) или Руки Гориллы (40%) + Нанопокрытие
                if (rand.nextFloat() < 0.60F) {
                    setArmImplant(MobArmImplant.PLS);
                    setArmElement(2);
                } else {
                    setArmImplant(MobArmImplant.GORILLA);
                    setArmElement(rand.nextBoolean() ? 2 : 1); // ELECTRIC / THERMAL
                }
            }
            default -> { // Элитный тактик: Клинки Богомола (55%) или ЭМИ PLS (45%) + Сандевистан + Нанопокрытие
                if (rand.nextFloat() < 0.55F) {
                    setArmImplant(MobArmImplant.MANTIS);
                    setArmElement(rand.nextFloat() < 0.65F ? 2 : 0); // ELECTRIC / PHYSICAL
                } else {
                    setArmImplant(MobArmImplant.PLS);
                    setArmElement(2);
                }
            }
        }
        return data;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity living) {
            triggerArmPulse();
            int elem = getArmElement();
            if (elem == 2) {
                living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 35, 1, false, true));
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, living.getX(), living.getY() + 1.0, living.getZ(),
                        8, 0.25, 0.25, 0.25, 0.08);
            } else if (elem == 1) {
                living.igniteForSeconds(3.5F);
            } else {
                PlsServer.applyBleeding(level, living, null, 60);
            }

            switch (getArmImplant()) {
                case MANTIS -> level.playSound(null, living.getX(), living.getY(), living.getZ(),
                        ModSounds.MANTIS_HIT, SoundSource.HOSTILE, 0.72F, 1.10F);
                case GORILLA -> level.playSound(null, living.getX(), living.getY(), living.getZ(),
                        ModSounds.GORILLA_PUNCH, SoundSource.HOSTILE, 0.80F, 1.05F);
                case MONOWIRE -> level.playSound(null, living.getX(), living.getY(), living.getZ(),
                        ModSounds.MONOWIRE_WHIP, SoundSource.HOSTILE, 0.72F, 1.20F);
                case PLS -> level.playSound(null, living.getX(), living.getY(), living.getZ(),
                        ModSounds.BOOM_ZAP, SoundSource.HOSTILE, 0.45F, 1.65F);
            }
        }
        return hit;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (dodgeCooldown > 0) dodgeCooldown--;
        if (quickhackCooldown > 0) quickhackCooldown--;
        int pulse = this.entityData.get(DATA_ARM_PULSE);
        if (pulse > 0) this.entityData.set(DATA_ARM_PULSE, pulse - 1);
        int ker = this.entityData.get(DATA_KERENZIKOV_TICKS);
        if (ker > 0) this.entityData.set(DATA_KERENZIKOV_TICKS, ker - 1);

        // Агент-нетраннер (вариант 0) применяет быстрые скрипты Кибердеки («Перегрев» / «Замыкание») на дистанции
        if (getVariant() == 0 && quickhackCooldown <= 0 && this.getTarget() instanceof LivingEntity target
                && target.isAlive() && this.hasLineOfSight(target)) {
            double distSqr = this.distanceToSqr(target);
            if (distSqr >= 30.0 && distSqr <= 324.0) {
                uploadNetrunnerQuickhack(level, target);
                quickhackCooldown = 140 + this.random.nextInt(40); // раз в 7–9 сек
            }
        }

        // Реакция Керезникова на прицеливание игрока прямо на бойца
        if (dodgeCooldown <= 0 && this.onGround() && this.getTarget() instanceof Player player
                && player.isAlive() && this.distanceToSqr(player) <= 256.0 && this.hasLineOfSight(player)) {
            Vec3 playerLook = player.getLookAngle().normalize();
            Vec3 toSelf = this.position().add(0.0, 1.0, 0.0).subtract(player.getEyePosition()).normalize();
            if (playerLook.dot(toSelf) > 0.955 && this.random.nextFloat() < 0.14F) {
                triggerKerenzikovDodge(level, player);
            }
        }
    }

    private void uploadNetrunnerQuickhack(ServerLevel level, LivingEntity target) {
        boolean shortCircuit = this.random.nextBoolean();
        int color = shortCircuit ? 0x2CE8F5 : 0xFF5A1F;
        CyberdeckServer.broadcastFx(level, new QuickhackFxPayload(
                QuickhackFxPayload.KIND_UPLOAD,
                color,
                this.getX(), this.getEyeY() - 0.1, this.getZ(),
                target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                1.0F
        ));
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.QUICKHACK_UPLOAD, SoundSource.HOSTILE, 0.65F, 1.15F);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                ModSounds.QUICKHACK_COMPLETE, SoundSource.HOSTILE, 0.70F, shortCircuit ? 1.30F : 0.95F);

        if (shortCircuit) {
            // «Замыкание»: мгновенный электрошок и замедление
            target.hurtServer(level, level.damageSources().magic(), 5.5F);
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1, false, true));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 1.0, target.getZ(),
                    14, 0.35, 0.45, 0.35, 0.12);
        } else {
            // «Перегрев»: термический поджог и ослабление
            target.igniteForSeconds(4.5F);
            target.hurtServer(level, level.damageSources().inFire(), 4.0F);
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, true));
            level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 1.0, target.getZ(),
                    14, 0.35, 0.45, 0.35, 0.06);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // «Нанопокрытие» (Кожа) у Штурмовика (18%) и Элитного бойца (22%): рикошет летящих снарядов игрока!
        if (getVariant() != 0 && source.getDirectEntity() instanceof Projectile proj) {
            float deflectChance = isKerenzikovDodging() ? 0.85F : (getVariant() == 2 ? 0.22F : 0.18F);
            if (this.random.nextFloat() < deflectChance) {
                Vec3 vel = proj.getDeltaMovement();
                proj.setDeltaMovement(vel.scale(-0.65).add(0.0, 0.25, 0.0));
                level.playSound(null, this.getX(), this.getY(), this.getZ(),
                        SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.35F, 1.95F);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.1, this.getZ(),
                        12, 0.3, 0.4, 0.3, 0.14);
                return false;
            }
        }

        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && this.isAlive() && dodgeCooldown <= 0 && this.onGround()) {
            Entity attacker = source.getEntity();
            if (attacker != null && attacker != this) {
                triggerKerenzikovDodge(level, attacker);
            }
        }
        return hurt;
    }

    private void triggerKerenzikovDodge(ServerLevel level, Entity threat) {
        Vec3 toThreat = threat.position().subtract(this.position());
        Vec3 side = new Vec3(-toThreat.z, 0.0, toThreat.x);
        if (side.lengthSqr() < 1.0E-4) return;
        side = side.normalize().scale(this.random.nextBoolean() ? 0.90 : -0.90);
        this.setDeltaMovement(side.x, 0.24, side.z);
        this.hurtMarked = true;
        this.dodgeCooldown = 65;
        this.entityData.set(DATA_KERENZIKOV_TICKS, 10);

        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.MECH_DASH, SoundSource.HOSTILE, 0.45F, 1.65F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 0.9, this.getZ(),
                10, 0.25, 0.35, 0.25, 0.08);
    }

    void fireEmpPls(ServerLevel level, LivingEntity target) {
        PlsProjectileEntity empRocket = new PlsProjectileEntity(level, this, PlsVariant.ELECTRIC, false, false);
        Vec3 origin = new Vec3(this.getX(), this.getEyeY() - 0.14, this.getZ());
        Vec3 dir = target.position().add(0.0, target.getBbHeight() * 0.48, 0.0).subtract(origin);
        Vec3 norm = dir.lengthSqr() > 1.0E-4 ? dir.normalize() : this.getLookAngle();
        Vec3 spawn = origin.add(norm.scale(0.68));
        empRocket.setPos(spawn.x, spawn.y, spawn.z);
        empRocket.shoot(dir.x, dir.y + Math.sqrt(dir.x * dir.x + dir.z * dir.z) * 0.05, dir.z, 1.95F, 1.8F);
        level.addFreshEntity(empRocket);

        triggerArmPulse();
        level.playSound(null, spawn.x, spawn.y, spawn.z,
                SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 0.85F, 1.25F);
        level.playSound(null, spawn.x, spawn.y, spawn.z,
                ModSounds.BOOM_ZAP, SoundSource.HOSTILE, 0.55F, 1.55F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, spawn.x, spawn.y, spawn.z, 12, 0.15, 0.15, 0.15, 0.10);
        level.sendParticles(ParticleTypes.SMOKE, spawn.x, spawn.y, spawn.z, 6, 0.12, 0.12, 0.12, 0.03);
    }

    void performMantisLunge(ServerLevel level, LivingEntity target) {
        Vec3 toTarget = target.position().subtract(this.position());
        Vec3 horiz = new Vec3(toTarget.x, 0.0, toTarget.z);
        if (horiz.lengthSqr() > 1.0E-4) horiz = horiz.normalize();
        this.setDeltaMovement(horiz.x * 1.35, 0.26, horiz.z * 1.35);
        this.hurtMarked = true;
        this.entityData.set(DATA_KERENZIKOV_TICKS, 10);
        this.swing(InteractionHand.MAIN_HAND);
        triggerArmPulse();
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.MANTIS_SWING, SoundSource.HOSTILE, 0.85F, 1.25F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.0, this.getZ(),
                14, 0.35, 0.4, 0.35, 0.12);
    }

    void performGorillaSlam(ServerLevel level) {
        this.swing(InteractionHand.MAIN_HAND);
        triggerArmPulse();
        double radius = 4.2;
        Vec3 c = this.position();
        AABB box = new AABB(c.x - radius, c.y - 1.5, c.z - radius, c.x + radius, c.y + 2.5, c.z + radius);
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != this && !(e instanceof ArasakaOperativeEntity) && e.isAlive() && !e.isSpectator());
        for (LivingEntity e : victims) {
            if (e.distanceToSqr(c) > radius * radius) continue;
            e.hurtServer(level, this.damageSources().mobAttack(this), 9.0F);
            Vec3 away = e.position().subtract(c);
            Vec3 horiz = new Vec3(away.x, 0.0, away.z);
            if (horiz.lengthSqr() > 1.0E-4) horiz = horiz.normalize();
            e.setDeltaMovement(e.getDeltaMovement().add(horiz.x * 0.90, 0.50, horiz.z * 0.90));
            e.hurtMarked = true;
            if (getArmElement() == 2) {
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 2, false, true));
            } else if (getArmElement() == 1) {
                e.igniteForSeconds(4.5F);
            }
        }
        level.playSound(null, c.x, c.y, c.z, ModSounds.GORILLA_SLAM, SoundSource.HOSTILE, 0.95F, 0.95F);
        level.sendParticles(getArmElement() == 2 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.FLAME,
                c.x, c.y + 0.3, c.z, 22, 1.4, 0.3, 1.4, 0.12);
    }

    void performMonowireLash(ServerLevel level, LivingEntity target) {
        this.swing(InteractionHand.MAIN_HAND);
        triggerArmPulse();
        Vec3 from = this.getEyePosition().add(0.0, -0.22, 0.0);
        Vec3 to = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0);
        for (int i = 1; i <= 10; i++) {
            double t = i / 10.0;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    Mth.lerp(t, from.x, to.x), Mth.lerp(t, from.y, to.y), Mth.lerp(t, from.z, to.z),
                    1, 0.05, 0.05, 0.05, 0.02);
        }
        AABB box = new AABB(this.position(), this.position()).inflate(4.8, 2.0, 4.8);
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != this && !(e instanceof ArasakaOperativeEntity) && e.isAlive() && !e.isSpectator());
        for (LivingEntity v : victims) {
            if (v.distanceToSqr(this) > 23.0) continue;
            v.hurtServer(level, this.damageSources().mobAttack(this), 8.0F);
            if (getArmElement() == 2) {
                v.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 45, 1, false, true));
                v.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 45, 1, false, true));
            } else {
                PlsServer.applyBleeding(level, v, null, 60);
            }
        }
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.MONOWIRE_WHIP, SoundSource.HOSTILE, 0.80F, 1.25F);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        int t3 = 1 + this.random.nextInt(2);
        this.spawnAtLocation(level, new ItemStack(ModItems.ITEM_COMPONENT_TIER3, t3));
        if (this.random.nextFloat() < 0.25F) {
            this.spawnAtLocation(level, new ItemStack(ModItems.ITEM_COMPONENT_TIER4, 1));
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PILLAGER_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.90F + this.random.nextFloat() * 0.10F;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("arasaka_variant", getVariant());
        output.putInt("arasaka_arm", getArmImplant().ordinal());
        output.putInt("arasaka_elem", getArmElement());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(input.getIntOr("arasaka_variant", 0));
        setArmImplant(MobArmImplant.byOrdinal(input.getIntOr("arasaka_arm", MobArmImplant.PLS.ordinal())));
        setArmElement(input.getIntOr("arasaka_elem", 2));
    }

    /**
     * Универсальная тактическая цель боя Арасаки под надетый имплант рук:
     * - PLS: держит дистанцию 7..15 бл., стрейфит и стреляет ЭМИ-снарядами;
     * - MANTIS / GORILLA / MONOWIRE: стремительно сближается, раскрывает 3D-имплант и применяет Lunge / Power Slam / AoE-хлыст!
     */
    private static final class ArasakaCyberwareCombatGoal extends Goal {
        private final ArasakaOperativeEntity mob;
        private int abilityCooldown = 28;
        private int meleeCooldown = 0;
        private int strafeTicks = 0;
        private boolean strafeRight = true;

        ArasakaCyberwareCombatGoal(ArasakaOperativeEntity mob) {
            this.mob = mob;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = mob.getTarget();
            return t != null && t.isAlive();
        }

        @Override
        public void stop() {
            mob.setArmDeployed(false);
            mob.setArmChargeTicks(0);
            mob.getMoveControl().strafe(0.0F, 0.0F);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null || !target.isAlive() || !(mob.level() instanceof ServerLevel sl)) return;

            double distSqr = mob.distanceToSqr(target);
            boolean canSee = mob.getSensing().hasLineOfSight(target);
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);

            if (abilityCooldown > 0) abilityCooldown--;
            if (meleeCooldown > 0) meleeCooldown--;

            MobArmImplant arm = mob.getArmImplant();

            // 1. Режим ЭМИ PLS (тактический дальний бой)
            if (arm == MobArmImplant.PLS) {
                if (distSqr < 20.25) {
                    mob.setArmChargeTicks(0);
                    mob.setArmDeployed(false);
                    mob.getNavigation().moveTo(target, 1.15);
                    if (distSqr <= 6.25 && meleeCooldown <= 0) {
                        meleeCooldown = 18;
                        mob.swing(InteractionHand.MAIN_HAND);
                        mob.doHurtTarget(sl, target);
                    }
                    return;
                }
                if (!mob.isArmDeployed()) {
                    mob.setArmDeployed(true);
                    sl.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                            SoundEvents.PISTON_EXTEND, SoundSource.HOSTILE, 0.50F, 1.55F);
                }
                if (!canSee || distSqr > 256.0) {
                    mob.getNavigation().moveTo(target, 1.06);
                } else {
                    mob.getNavigation().stop();
                    if (++strafeTicks >= 24) {
                        strafeTicks = 0;
                        if (mob.getRandom().nextFloat() < 0.45F) strafeRight = !strafeRight;
                    }
                    float forward = distSqr < 64.0 ? -0.45F : (distSqr > 196.0 ? 0.45F : 0.0F);
                    mob.getMoveControl().strafe(forward, strafeRight ? 0.52F : -0.52F);
                }
                int charge = mob.getArmChargeTicks();
                if (charge > 0) {
                    charge++;
                    mob.setArmChargeTicks(charge);
                    if (charge % 4 == 0) {
                        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, mob.getX(), mob.getY() + 1.25, mob.getZ(),
                                3, 0.2, 0.2, 0.2, 0.04);
                    }
                    if (charge >= CHARGE_MAX) {
                        mob.setArmChargeTicks(0);
                        mob.fireEmpPls(sl, target);
                        abilityCooldown = 58 + mob.getRandom().nextInt(22);
                    }
                } else if (canSee && distSqr <= 576.0 && abilityCooldown <= 0) {
                    mob.setArmChargeTicks(1);
                    sl.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                            ModSounds.BOOM_ZAP, SoundSource.HOSTILE, 0.35F, 1.80F);
                }
                return;
            }

            // 2. Режимы MANTIS / GORILLA / MONOWIRE (агрессивное сближение и спецспособности имплантов)
            if ((arm == MobArmImplant.MANTIS || arm == MobArmImplant.MONOWIRE) && !mob.isArmDeployed()) {
                mob.setArmDeployed(true);
                sl.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                        arm == MobArmImplant.MANTIS ? ModSounds.MANTIS_DEPLOY : ModSounds.MONOWIRE_DEPLOY,
                        SoundSource.HOSTILE, 0.55F, 1.15F);
            }

            mob.getNavigation().moveTo(target, arm == MobArmImplant.MANTIS ? 1.28 : 1.18);

            int charge = mob.getArmChargeTicks();
            if (charge > 0) {
                charge++;
                mob.setArmChargeTicks(charge);
                if (charge >= CHARGE_MAX) {
                    mob.setArmChargeTicks(0);
                    if (arm == MobArmImplant.MANTIS) {
                        mob.performMantisLunge(sl, target);
                        abilityCooldown = 75;
                    } else if (arm == MobArmImplant.GORILLA) {
                        mob.performGorillaSlam(sl);
                        abilityCooldown = 90;
                    }
                }
                return;
            }

            if (abilityCooldown <= 0 && canSee) {
                if (arm == MobArmImplant.MANTIS && distSqr >= 14.0 && distSqr <= 100.0 && mob.onGround()) {
                    mob.setArmChargeTicks(1);
                    sl.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                            ModSounds.MANTIS_SWING, SoundSource.HOSTILE, 0.60F, 0.90F);
                    return;
                } else if (arm == MobArmImplant.GORILLA && distSqr <= 18.0 && mob.onGround()) {
                    mob.setArmChargeTicks(1);
                    sl.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                            ModSounds.GORILLA_CHARGE, SoundSource.HOSTILE, 0.70F, 1.10F);
                    return;
                } else if (arm == MobArmImplant.MONOWIRE && distSqr <= 23.0) {
                    mob.performMonowireLash(sl, target);
                    abilityCooldown = 44;
                    return;
                }
            }

            if (distSqr <= 6.5 && meleeCooldown <= 0) {
                meleeCooldown = arm == MobArmImplant.MANTIS ? 13 : 17;
                mob.swing(InteractionHand.MAIN_HAND);
                mob.doHurtTarget(sl, target);
            }
        }
    }
}
