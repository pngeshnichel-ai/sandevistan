package com.smi7i.sandevistan;

import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 3D-микроракета «Системы запуска снарядов» / «Ручной пушки Мейна»:
 * - При попадании создаёт настоящий взрыв в мире (level.explode с Level.ExplosionInteraction.TNT);
 * - Обычные версии: 2.5f / 3.5f (Огненная: createFire=true); Культовая пушка Мейна: 4.5f / 6.0f;
 * - Синергия с общим древом навыков: Пиромания (+20% сила/урон), Закалённый корпус (-85% урона по себе + рокет-джамп),
 *   Мастер стихий (+20% шанс / +50% длительность статусов), Синхронизация баллистики (без замедления в Сандевистане).
 */
public class PlsProjectileEntity extends ThrowableProjectile {
    private static final EntityDataAccessor<Integer> DATA_VARIANT =
            SynchedEntityData.defineId(PlsProjectileEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_CHARGED =
            SynchedEntityData.defineId(PlsProjectileEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SANDEVISTAN_BYPASS =
            SynchedEntityData.defineId(PlsProjectileEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_MOB_FIRED =
            SynchedEntityData.defineId(PlsProjectileEntity.class, EntityDataSerializers.BOOLEAN);

    private int lifeTicks = 0;
    private boolean detonated = false;

    public PlsProjectileEntity(EntityType<? extends PlsProjectileEntity> type, Level level) {
        super(type, level);
    }

    public PlsProjectileEntity(Level level, ServerPlayer owner, PlsVariant variant,
                               boolean charged, boolean bypassSandevistan) {
        super(PlsServer.PLS_ROCKET, owner.getX(), owner.getEyeY() - 0.12, owner.getZ(), level);
        this.setOwner(owner);
        this.entityData.set(DATA_VARIANT, variant.ordinal());
        this.entityData.set(DATA_CHARGED, charged);
        this.entityData.set(DATA_SANDEVISTAN_BYPASS, bypassSandevistan);
        this.entityData.set(DATA_MOB_FIRED, false);
    }

    /** Конструктор для стрельбы из предплечной Системы запуска снарядов мобов (Мальстрём, Арасака, Киберпсих). */
    public PlsProjectileEntity(Level level, LivingEntity mobOwner, PlsVariant variant,
                               boolean charged, boolean bypassSandevistan) {
        super(PlsServer.PLS_ROCKET, mobOwner.getX(), mobOwner.getEyeY() - 0.14, mobOwner.getZ(), level);
        this.setOwner(mobOwner);
        this.entityData.set(DATA_VARIANT, variant.ordinal());
        this.entityData.set(DATA_CHARGED, charged);
        this.entityData.set(DATA_SANDEVISTAN_BYPASS, bypassSandevistan);
        this.entityData.set(DATA_MOB_FIRED, true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_VARIANT, PlsVariant.PHYSICAL.ordinal());
        builder.define(DATA_CHARGED, false);
        builder.define(DATA_SANDEVISTAN_BYPASS, false);
        builder.define(DATA_MOB_FIRED, false);
    }

    public boolean isMobFired() {
        return this.entityData.get(DATA_MOB_FIRED);
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!super.canHitEntity(target)) return false;
        Entity owner = this.getOwner();
        if (owner != null && isMobFired()) {
            if (target == owner) return false;
            if (owner.getClass() == target.getClass()) return false;
        }
        return true;
    }

    public PlsVariant getVariant() {
        return PlsVariant.byOrdinal(this.entityData.get(DATA_VARIANT));
    }

    public boolean isCharged() {
        return this.entityData.get(DATA_CHARGED);
    }

    public boolean bypassesTimeDilation() {
        return this.entityData.get(DATA_SANDEVISTAN_BYPASS);
    }

    @Override
    protected double getDefaultGravity() {
        return getVariant() == PlsVariant.MAINE ? 0.004 : 0.024;
    }

    @Override
    protected float getAirDrag() {
        return getVariant() == PlsVariant.MAINE ? 0.998F : 0.992F;
    }

    @Override
    public void tick() {
        super.tick();
        lifeTicks++;

        Vec3 vel = this.getDeltaMovement();
        if (vel.lengthSqr() > 1.0E-5) {
            double horiz = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
            this.setYRot((float) (Mth.atan2(vel.x, vel.z) * (180.0 / Math.PI)));
            this.setXRot((float) (Mth.atan2(vel.y, horiz) * (180.0 / Math.PI)));
        }

        if (this.level().isClientSide()) {
            spawnTrailParticles();
        } else if (lifeTicks >= 95) {
            detonate(this.position(), null);
        }
    }

    private void spawnTrailParticles() {
        PlsVariant v = getVariant();
        boolean charged = isCharged();
        double px = this.getX();
        double py = this.getY();
        double pz = this.getZ();

        this.level().addParticle(ParticleTypes.SMOKE, px, py, pz, 0.0, 0.01, 0.0);
        switch (v) {
            case PHYSICAL -> {
                this.level().addParticle(ParticleTypes.FLAME, px, py, pz, 0.0, 0.0, 0.0);
                if (charged) this.level().addParticle(ParticleTypes.CRIT, px, py, pz, 0.0, 0.0, 0.0);
            }
            case THERMAL -> {
                this.level().addParticle(ParticleTypes.FLAME, px, py, pz, 0.0, 0.01, 0.0);
                if (charged) this.level().addParticle(ParticleTypes.LAVA, px, py, pz, 0.0, 0.0, 0.0);
            }
            case ELECTRIC -> {
                this.level().addParticle(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 0.0, 0.0, 0.0);
                if (charged) this.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, 0.0, 0.0, 0.0);
            }
            case MAINE -> {
                this.level().addParticle(ParticleTypes.FLAME, px, py, pz, 0.0, 0.01, 0.0);
                this.level().addParticle(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 0.0, 0.0, 0.0);
                if (charged) this.level().addParticle(ParticleTypes.LARGE_SMOKE, px, py, pz, 0.0, 0.02, 0.0);
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!this.level().isClientSide()) {
            detonate(hit.getLocation(), hit.getEntity());
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (!this.level().isClientSide()) {
            detonate(hit.getLocation(), null);
        }
    }

    /** Полноценный взрыв с разрушением блоков (Level.ExplosionInteraction.TNT) + стихийные эффекты и перки. */
    private void detonate(Vec3 center, Entity directHit) {
        if (detonated || !(this.level() instanceof ServerLevel level)) return;
        detonated = true;

        PlsVariant variant = getVariant();
        boolean charged = isCharged();
        boolean mobFired = isMobFired();
        Entity owner = this.getOwner();
        ServerPlayer caster = (owner instanceof ServerPlayer sp) ? sp : null;

        float pyroMult = PerkManager.explosionPowerMult(caster); // +20% от перка «Пиромания»
        float tierMult = caster != null ? CyberwareUpgradeHelper.statMultiplier(PlsServer.getEquippedStack(caster)) : 1.0F;
        float explosionPower = mobFired
                ? (variant == PlsVariant.MAINE ? (charged ? 2.4F : 1.9F) : (charged ? 1.8F : 1.4F))
                : (variant.explosionPower(charged) * pyroMult * tierMult);
        boolean createFire = (variant == PlsVariant.THERMAL) && !mobFired;

        // 1. Взрыв мира (для игрока — полноценный TNT с разрушением блоков; для мобов — без грифа базы игрока)
        level.explode(
                this,
                level.damageSources().explosion(this, owner),
                null,
                center.x, center.y, center.z,
                explosionPower,
                createFire,
                mobFired ? Level.ExplosionInteraction.NONE : Level.ExplosionInteraction.TNT
        );

        // 2. Стихийные эффекты, бронебойный/ЭМИ-бонус, ударная волна и рокет-джамп (перк «Закалённый корпус»)
        double effectRadius = mobFired ? Math.max(2.6, explosionPower * 1.55) : explosionPower * 1.45;
        AABB area = new AABB(center.x - effectRadius, center.y - effectRadius, center.z - effectRadius,
                center.x + effectRadius, center.y + effectRadius, center.z + effectRadius);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e.isAlive() && !e.isSpectator());

        float statusChance = mobFired
                ? (variant == PlsVariant.ELECTRIC ? 0.90F : 0.65F)
                : ((charged ? 0.60F : 0.30F) + PerkManager.extraStatusChance(caster));
        float durMult = PerkManager.statusDurationMult(caster);
        boolean hardenedFrame = PerkManager.hasHardenedFrame(caster);

        for (LivingEntity target : targets) {
            double dist = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0).distanceTo(center);
            if (dist > effectRadius && target != directHit) continue;
            float falloff = (target == directHit) ? 1.0F : Mth.clamp(1.0F - (float) (dist / (effectRadius * 1.15)), 0.35F, 1.0F);

            if (target == owner) {
                if (caster != null && hardenedFrame && dist <= 3.5) {
                    // Рокет-джамп / тактический отскок с защищённым корпусом
                    Vec3 away = caster.position().add(0.0, 0.5, 0.0).subtract(center);
                    if (away.lengthSqr() < 0.02) away = caster.getLookAngle().scale(-1.0);
                    away = away.normalize();
                    double boost = variant == PlsVariant.MAINE ? 1.55 : 1.30;
                    caster.setDeltaMovement(away.x * boost, Math.max(0.72, away.y * boost + 0.45), away.z * boost);
                    caster.hurtMarked = true;
                    caster.fallDistance = 0.0F;
                }
                continue;
            }

            if (mobFired && owner != null && owner.getClass() == target.getClass()) continue;
            if (caster != null && caster.isAlliedTo(target)) continue;

            float extraDmg = mobFired
                    ? (variant == PlsVariant.MAINE ? (charged ? 9.5F : 7.0F) : (charged ? 7.5F : 5.5F)) * falloff
                    : variant.bonusDamage(charged) * 0.45F * pyroMult * falloff;
            switch (variant) {
                case PHYSICAL -> {
                    if (charged || mobFired) {
                        if (!mobFired) target.invulnerableTime = 0;
                        target.hurtServer(level, level.damageSources().mobProjectile(this, owner instanceof LivingEntity le ? le : null), extraDmg * (mobFired ? 0.65F : 0.85F));
                        if (level.getRandom().nextFloat() < statusChance) {
                            PlsServer.applyBleeding(level, target, caster, Math.round((mobFired ? 60 : 80) * durMult));
                        }
                    }
                    applyKnockback(target, center, mobFired ? 0.65 : (charged ? 1.45 : 1.05), mobFired ? 0.28 : 0.42);
                }
                case THERMAL -> {
                    target.igniteForSeconds((mobFired ? 3.5F : 5.0F) * durMult);
                    if (!mobFired) target.invulnerableTime = 0;
                    target.hurtServer(level, level.damageSources().inFire(), extraDmg * 0.55F);
                    applyKnockback(target, center, mobFired ? 0.50 : (charged ? 0.90 : 0.65), 0.28);
                }
                case ELECTRIC -> {
                    float empDmg = isMechanicalOrCyborg(target) ? (extraDmg * (mobFired ? 0.95F : 1.5F)) : (extraDmg * 0.60F);
                    if (!mobFired) target.invulnerableTime = 0;
                    target.hurtServer(level, level.damageSources().magic(), empDmg);
                    if (level.getRandom().nextFloat() < statusChance) {
                        int stunTicks = Math.round((mobFired ? 45 : 50) * durMult);
                        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, stunTicks, mobFired ? 2 : 4, false, true));
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, stunTicks, mobFired ? 0 : 1, false, true));
                        if (!mobFired) {
                            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, stunTicks, 0, false, true));
                        }
                    }
                    applyKnockback(target, center, mobFired ? 0.45 : (charged ? 0.85 : 0.60), 0.24);
                }
                case MAINE -> {
                    // Ударная бронебойная волна Ручной пушки Мейна
                    if (!mobFired) target.invulnerableTime = 0;
                    target.hurtServer(level, level.damageSources().magic(), extraDmg * (mobFired ? 0.70F : 1.0F));
                    if (charged && level.getRandom().nextFloat() < statusChance) {
                        PlsServer.applyBleeding(level, target, caster, Math.round((mobFired ? 60 : 80) * durMult));
                    }
                    applyKnockback(target, center, mobFired ? 0.95 : (charged ? 1.95 : 1.45), mobFired ? 0.40 : 0.56);
                }
            }
        }

        spawnExplosionVisuals(level, center, variant, (float) effectRadius, charged);
        this.discard();
    }

    private static void applyKnockback(LivingEntity target, Vec3 center, double strength, double lift) {
        Vec3 push = target.position().subtract(center);
        Vec3 horiz = new Vec3(push.x, 0.0, push.z);
        horiz = horiz.lengthSqr() > 1.0E-4 ? horiz.normalize() : new Vec3(0.0, 0.0, 1.0);
        target.setDeltaMovement(target.getDeltaMovement().add(horiz.x * strength, lift, horiz.z * strength));
        target.hurtMarked = true;
    }

    private static boolean isMechanicalOrCyborg(LivingEntity target) {
        if (ModAttachments.hasMech(target)) return true;
        if (target instanceof Player p && CyberwareCapacity.totalLoad(p) > 0) return true;
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
        return path.contains("golem") || path.equals("guardian") || path.equals("elder_guardian")
                || path.equals("breeze") || target.getArmorValue() >= 8;
    }

    private static void spawnExplosionVisuals(ServerLevel level, Vec3 c, PlsVariant variant, float radius, boolean charged) {
        switch (variant) {
            case PHYSICAL -> level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 26, radius * 0.35, 0.4, radius * 0.35, 0.16);
            case THERMAL -> {
                level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 46, radius * 0.4, 0.45, radius * 0.4, 0.16);
                level.sendParticles(ParticleTypes.LAVA, c.x, c.y, c.z, 16, radius * 0.3, 0.35, radius * 0.3, 0.08);
            }
            case ELECTRIC -> {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 52, radius * 0.42, 0.45, radius * 0.42, 0.22);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y, c.z, 18, radius * 0.3, 0.35, radius * 0.3, 0.08);
            }
            case MAINE -> {
                level.sendParticles(ParticleTypes.FLAME, c.x, c.y, c.z, 52, radius * 0.45, 0.5, radius * 0.45, 0.22);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 46, radius * 0.45, 0.5, radius * 0.45, 0.25);
            }
        }
        int fxKind = (variant == PlsVariant.MAINE)
                ? QuickhackFxPayload.KIND_BLACKWALL_ARC
                : QuickhackFxPayload.KIND_THERMAL_DETONATION;
        CyberdeckServer.broadcastFx(level, new QuickhackFxPayload(
                fxKind, variant.primaryColor, c.x, c.y, c.z, c.x, c.y, c.z, radius));
        if (variant == PlsVariant.ELECTRIC || variant == PlsVariant.MAINE) {
            level.playSound(null, c.x, c.y, c.z, ModSounds.BOOM_ZAP,
                    SoundSource.PLAYERS, 1.0F, variant == PlsVariant.MAINE ? 0.72F : 1.45F);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("pls_variant", getVariant().ordinal());
        output.putBoolean("pls_charged", isCharged());
        output.putBoolean("pls_bypass", bypassesTimeDilation());
        output.putBoolean("pls_mob_fired", isMobFired());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(DATA_VARIANT, input.getIntOr("pls_variant", 0));
        this.entityData.set(DATA_CHARGED, input.getBooleanOr("pls_charged", false));
        this.entityData.set(DATA_SANDEVISTAN_BYPASS, input.getBooleanOr("pls_bypass", false));
        this.entityData.set(DATA_MOB_FIRED, input.getBooleanOr("pls_mob_fired", false));
    }
}
