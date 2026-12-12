package com.smi7i.sandevistan.mob;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Быстрый энергетический импульс/пуля бойцов «Арасаки».
 */
public class ArasakaBoltEntity extends ThrowableProjectile {
    private static final DustParticleOptions BOLT_GLOW = new DustParticleOptions(0xFF2838, 0.75F);
    private int lifeTicks = 0;

    public ArasakaBoltEntity(EntityType<? extends ArasakaBoltEntity> type, Level level) {
        super(type, level);
    }

    public ArasakaBoltEntity(Level level, LivingEntity shooter) {
        super(ModEntities.ARASAKA_BOLT, shooter.getX(), shooter.getEyeY() - 0.14, shooter.getZ(), level);
        this.setOwner(shooter);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected double getDefaultGravity() {
        return 0.002;
    }

    @Override
    protected float getAirDrag() {
        return 0.998F;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!super.canHitEntity(target)) return false;
        // Бойцы Арасаки не подстреливают своих напарников по отряду
        if (this.getOwner() instanceof ArasakaOperativeEntity && target instanceof ArasakaOperativeEntity) {
            return false;
        }
        return true;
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
            this.level().addParticle(BOLT_GLOW, this.getX(), this.getY(), this.getZ(), 0.0, 0.0, 0.0);
        } else if (lifeTicks >= 50) {
            this.discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!(this.level() instanceof ServerLevel level)) return;
        Entity hit = result.getEntity();
        Entity owner = this.getOwner();
        LivingEntity livingOwner = owner instanceof LivingEntity le ? le : null;
        hit.hurtServer(level, this.damageSources().mobProjectile(this, livingOwner), 6.5F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY(), this.getZ(), 6, 0.15, 0.15, 0.15, 0.08);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.HOSTILE, 0.40F, 1.85F);
        this.discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (this.level() instanceof ServerLevel level) {
            level.sendParticles(BOLT_GLOW, this.getX(), this.getY(), this.getZ(), 5, 0.1, 0.1, 0.1, 0.03);
            this.discard();
        }
    }
}
