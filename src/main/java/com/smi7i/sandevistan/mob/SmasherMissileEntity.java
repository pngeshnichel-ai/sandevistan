package com.smi7i.sandevistan.mob;

import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Самонаводящаяся микроракета плечевой установки Адама Смэшера:
 * - Вылетает веером (5–6 шт.), затем плавно доворачивает на цель;
 * - Игнорирует замедление времени Сандевистана;
 * - При попадании создаёт взрыв БЕЗ разрушения блоков (ExplosionInteraction.NONE) + AOE-урон.
 */
public class SmasherMissileEntity extends ThrowableProjectile {
    private static final DustParticleOptions RED_TRAIL = new DustParticleOptions(0xFF2838, 0.9F);
    private static final int MAX_LIFE_TICKS = 90;

    private int lifeTicks = 0;
    private int targetEntityId = -1;
    private boolean detonated = false;

    public SmasherMissileEntity(EntityType<? extends SmasherMissileEntity> type, Level level) {
        super(type, level);
    }

    public SmasherMissileEntity(Level level, LivingEntity owner, @Nullable LivingEntity target,
                                double sx, double sy, double sz, Vec3 initialVel) {
        super(ModEntities.SMASHER_MISSILE, sx, sy, sz, level);
        this.setOwner(owner);
        this.targetEntityId = target != null ? target.getId() : -1;
        this.setDeltaMovement(initialVel);
        updateRotationFromVelocity(initialVel);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
    }

    @Override
    protected double getDefaultGravity() {
        return 0.004;
    }

    @Override
    protected float getAirDrag() {
        return 0.995F;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!super.canHitEntity(target)) return false;
        Entity owner = this.getOwner();
        if (owner != null && (target == owner || target instanceof AdamSmasherEntity)) {
            return false;
        }
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        lifeTicks++;

        // Самонаведение после короткого веерного разлёта (4 тика)
        if (!this.level().isClientSide() && lifeTicks >= 4 && lifeTicks <= 65 && targetEntityId >= 0) {
            Entity t = this.level().getEntity(targetEntityId);
            if (t instanceof LivingEntity living && living.isAlive()) {
                Vec3 aim = living.position().add(0.0, living.getBbHeight() * 0.55, 0.0).subtract(this.position());
                double dist = aim.length();
                if (dist > 0.25) {
                    Vec3 curVel = this.getDeltaMovement();
                    double speed = Math.max(0.72, Math.min(1.12, curVel.length() + 0.03));
                    Vec3 curDir = curVel.lengthSqr() > 1.0E-5 ? curVel.normalize() : aim.normalize();
                    Vec3 desiredDir = aim.normalize();
                    double turn = 0.14;
                    Vec3 newDir = curDir.scale(1.0 - turn).add(desiredDir.scale(turn)).normalize();
                    this.setDeltaMovement(newDir.scale(speed));
                }
            }
        }

        Vec3 vel = this.getDeltaMovement();
        updateRotationFromVelocity(vel);

        if (this.level().isClientSide()) {
            double px = this.getX(), py = this.getY(), pz = this.getZ();
            this.level().addParticle(ParticleTypes.SMOKE, px, py, pz, 0.0, 0.01, 0.0);
            this.level().addParticle(ParticleTypes.FLAME, px, py, pz, 0.0, 0.0, 0.0);
            if ((lifeTicks & 1) == 0) {
                this.level().addParticle(RED_TRAIL, px, py, pz, 0.0, 0.0, 0.0);
            }
        } else if (lifeTicks >= MAX_LIFE_TICKS) {
            detonate(this.position(), null);
        }
    }

    private void updateRotationFromVelocity(Vec3 vel) {
        if (vel.lengthSqr() > 1.0E-5) {
            double horiz = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
            this.setYRot((float) (Mth.atan2(vel.x, vel.z) * (180.0 / Math.PI)));
            this.setXRot((float) (Mth.atan2(vel.y, horiz) * (180.0 / Math.PI)));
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

    private void detonate(Vec3 pos, @Nullable Entity directHit) {
        if (detonated || !(this.level() instanceof ServerLevel sl)) return;
        detonated = true;

        Entity owner = this.getOwner();
        // Визуально-звуковой взрыв БЕЗ разрушения блоков
        sl.explode(
                owner != null ? owner : this,
                pos.x, pos.y, pos.z,
                1.8F,
                false,
                Level.ExplosionInteraction.NONE
        );
        sl.sendParticles(ParticleTypes.EXPLOSION, pos.x, pos.y, pos.z, 2, 0.25, 0.25, 0.25, 0.0);
        sl.sendParticles(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 12, 0.45, 0.35, 0.45, 0.08);
        sl.sendParticles(ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 10, 0.40, 0.30, 0.40, 0.05);
        sl.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.HOSTILE, 0.85F, 1.25F);

        double radius = 3.2;
        List<LivingEntity> victims = sl.getEntitiesOfClass(LivingEntity.class,
                new AABB(pos.x - radius, pos.y - radius, pos.z - radius,
                        pos.x + radius, pos.y + radius, pos.z + radius),
                e -> e.isAlive() && e != owner && !(e instanceof AdamSmasherEntity));

        for (LivingEntity victim : victims) {
            double d = victim.position().add(0, victim.getBbHeight() * 0.5, 0).distanceTo(pos);
            if (d > radius) continue;
            float falloff = (float) Math.max(0.35, 1.0 - (d / radius) * 0.65);
            float dmg = (victim == directHit ? 9.5F : 7.0F) * falloff;
            var src = owner instanceof LivingEntity lo
                    ? sl.damageSources().mobAttack(lo)
                    : sl.damageSources().explosion(this, owner);
            victim.hurtServer(sl, src, dmg);
            if (victim instanceof net.minecraft.server.level.ServerPlayer sp
                    && owner instanceof AdamSmasherEntity smasher && dmg >= 6.0F) {
                smasher.trySmasherHitTaunt(sl);
                smasher.tryTriggerDavidQuote(sl, sp, true);
            }
            Vec3 push = victim.position().subtract(pos);
            if (push.lengthSqr() > 1.0E-4) {
                Vec3 dir = push.normalize();
                victim.push(dir.x * 0.38 * falloff, 0.22 * falloff, dir.z * 0.38 * falloff);
                victim.hurtMarked = true;
            }
        }
        this.discard();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("LifeTicks", this.lifeTicks);
        output.putInt("TargetId", this.targetEntityId);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.lifeTicks = input.getIntOr("LifeTicks", 0);
        this.targetEntityId = input.getIntOr("TargetId", -1);
    }
}
