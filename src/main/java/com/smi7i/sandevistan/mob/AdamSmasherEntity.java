package com.smi7i.sandevistan.mob;

import com.smi7i.sandevistan.CyberwareTier;
import com.smi7i.sandevistan.CyberwareUpgradeHelper;
import com.smi7i.sandevistan.CyberwareWorldState;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.ModDataComponents;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.ModSounds;
import com.smi7i.sandevistan.PerkManager;
import com.smi7i.sandevistan.TimeDilation;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Финальный эндгейм-босс «Адам Смэшер» (Adam Smasher):
 * - 600 HP, высокая броня (22 / твёрдость 10), полный иммунитет к отбрасыванию, красный BossBar Арасаки;
 * - 9 полноценных анимаций из .bbmodel: idle, walk, run, punch, shoulder_fire, ground_slam_press,
 *   ground_slam_step_ram, ground_slam_knee_drop, breakdown;
 * - Контр-Сандевистан: если игрок включает Сандевистан в радиусе 25 блоков, Смэшер игнорирует замедление,
 *   включает красный Сандевистан (красные силуэты), переходит в run и проводит серию punch;
 * - Фаза 1 (100%–45% HP, smash1.bbmodel): shoulder_fire, punch, ground_slam_press, ground_slam_step_ram;
 * - Переход (< 45% HP): breakdown (неуязвим на 2.2с клипа, искрит) -> переключение на destroyed.bbmodel;
 * - Фаза 2 (< 45% HP, destroyed.bbmodel): дымится и искрит, ускоренные кулдауны, частый ground_slam_knee_drop.
 */
public class AdamSmasherEntity extends Monster {
    public static final double COUNTER_SANDY_RANGE = 25.0;
    public static final double SLAUGHTER_RANGE = 32.0;
    public static final float PHASE2_THRESHOLD = 0.45F;
    private static final double BOSSBAR_RANGE = 56.0;

    private static final DustParticleOptions RED_SPARK = new DustParticleOptions(0xFF1A2A, 1.35F);
    private static final DustParticleOptions DARK_SMOKE = new DustParticleOptions(0x282428, 1.45F);

    private static final EntityDataAccessor<Integer> DATA_ANIM_CLIP =
            SynchedEntityData.defineId(AdamSmasherEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ANIM_TICKS =
            SynchedEntityData.defineId(AdamSmasherEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_PHASE2 =
            SynchedEntityData.defineId(AdamSmasherEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_BREAKDOWN =
            SynchedEntityData.defineId(AdamSmasherEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_COUNTER_SANDY =
            SynchedEntityData.defineId(AdamSmasherEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_SLAUGHTERING =
            SynchedEntityData.defineId(AdamSmasherEntity.class, EntityDataSerializers.BOOLEAN);

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            this.getUUID(),
            Component.translatable("entity.sandevistan.adam_smasher"),
            BossEvent.BossBarColor.RED,
            BossEvent.BossBarOverlay.NOTCHED_10
    );

    private int globalAttackCd = 20;
    private int shoulderFireCd = 70;
    private int slamPressCd = 85;
    private int stepRamCd = 65;
    private int kneeDropCd = 55;
    private int punchCd = 16;
    private int sandyCooldown = 160; // первый автономный Сандевистан через ~8с боя, затем 12–15с (Ф1) / 7–9с (Ф2)
    private int sandyFlankDashCd = 0;
    private int lastAttackPattern = -1;
    private boolean actionHitApplied = false;
    private boolean kneeDropLaunched = false;

    // Состояние культовых диалогов боя
    private boolean introLineSpoken = false;
    private boolean sandevistanDialoguePlayed = false;
    private int smasherTauntCd = 120;
    private int slaughterTauntCd = 80;
    private int slaughterSignalTicks = 0;
    private int davidQuipCd = 160;
    private int combatTicks = 0;

    // Глобальная очередь отложенных реплик (работает даже после смерти Смэшера или игрока)
    private static final class ScheduledLine {
        final ServerLevel level;
        final Vec3 origin;
        final Component message;
        int ticksLeft;

        ScheduledLine(ServerLevel level, Vec3 origin, Component message, int ticksLeft) {
            this.level = level;
            this.origin = origin;
            this.message = message;
            this.ticksLeft = ticksLeft;
        }
    }

    private static final List<ScheduledLine> PENDING_LINES = new ArrayList<>();
    private static boolean eventsRegistered = false;

    /** Регистрация серверного планировщика диалогов и события смерти игрока от рук Адама Смэшера. */
    public static void initEvents() {
        if (eventsRegistered) return;
        eventsRegistered = true;

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (PENDING_LINES.isEmpty()) return;
            Iterator<ScheduledLine> it = PENDING_LINES.iterator();
            while (it.hasNext()) {
                ScheduledLine line = it.next();
                line.ticksLeft--;
                if (line.ticksLeft <= 0) {
                    it.remove();
                    sendToNearbyPlayers(line.level, line.origin, line.message);
                }
            }
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof ServerPlayer deadPlayer)) return;
            if (!(deadPlayer.level() instanceof ServerLevel sl)) return;

            boolean killedBySmasher = source.getEntity() instanceof AdamSmasherEntity
                    || source.getDirectEntity() instanceof SmasherMissileEntity;
            if (!killedBySmasher) {
                // Если игрок погиб от падения/взрыва рядом с живым Смэшером в бою
                killedBySmasher = !sl.getEntitiesOfClass(AdamSmasherEntity.class,
                        deadPlayer.getBoundingBox().inflate(22.0), AdamSmasherEntity::isAlive).isEmpty();
            }
            if (!killedBySmasher) return;

            Vec3 origin = deadPlayer.position();
            int killIdx = 1 + sl.getRandom().nextInt(3);
            sendToNearbyPlayers(sl, origin, formatSmasherLine("dialogue.sandevistan.smasher.kill_player." + killIdx));

            // Если у погибшего игрока был Сандевистан или киберскелет Дэвида — последняя усмешка через 10 тиков!
            if (hasDavidChrome(deadPlayer)) {
                scheduleLine(sl, origin,
                        formatPlayerLine(deadPlayer.getName().getString(), "dialogue.sandevistan.smasher.player_last_words"),
                        10);
            }
        });
    }

    private static void scheduleLine(ServerLevel level, Vec3 origin, Component message, int delayTicks) {
        PENDING_LINES.add(new ScheduledLine(level, origin, message, Math.max(1, delayTicks)));
    }

    private static void sendToNearbyPlayers(ServerLevel level, Vec3 origin, Component message) {
        AABB box = new AABB(origin.x - 56.0, origin.y - 56.0, origin.z - 56.0,
                origin.x + 56.0, origin.y + 56.0, origin.z + 56.0);
        for (ServerPlayer sp : level.getEntitiesOfClass(ServerPlayer.class, box)) {
            sp.sendSystemMessage(message);
        }
    }

    private static Component formatSmasherLine(String translationKey) {
        return Component.empty()
                .append(Component.literal("[Adam Smasher] ").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD))
                .append(Component.translatable(translationKey).withStyle(ChatFormatting.RED));
    }

    private static Component formatPlayerLine(String playerName, String translationKey) {
        return Component.empty()
                .append(Component.literal("<" + playerName + "> ").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
                .append(Component.translatable(translationKey).withStyle(ChatFormatting.WHITE));
    }

    public AdamSmasherEntity(EntityType<? extends AdamSmasherEntity> type, Level level) {
        super(type, level);
        this.xpReward = 250;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 600.0)
                .add(Attributes.ARMOR, 22.0)
                .add(Attributes.ARMOR_TOUGHNESS, 10.0)
                .add(Attributes.MOVEMENT_SPEED, 0.31)
                .add(Attributes.ATTACK_DAMAGE, 15.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.SAFE_FALL_DISTANCE, 24.0)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.STEP_HEIGHT, 1.5);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ANIM_CLIP, SmasherAnimClip.IDLE.ordinal());
        builder.define(DATA_ANIM_TICKS, 0);
        builder.define(DATA_PHASE2, false);
        builder.define(DATA_BREAKDOWN, false);
        builder.define(DATA_COUNTER_SANDY, 0);
        builder.define(DATA_SLAUGHTERING, false);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.72));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        // Тотальная зачистка: атакует абсолютно любых живых существ в радиусе 32 блоков, кроме самого себя
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
                this, LivingEntity.class, 10, false, false,
                (entity, lvl) -> entity != this
                        && entity.isAlive()
                        && !entity.isSpectator()
                        && !(entity instanceof ArmorStand)
                        && !(entity instanceof Player p && (p.isCreative() || p.isSpectator()))
                        && entity.distanceToSqr(this) <= SLAUGHTER_RANGE * SLAUGHTER_RANGE));
    }

    public SmasherAnimClip getAnimClip() {
        return SmasherAnimClip.byOrdinal(this.entityData.get(DATA_ANIM_CLIP));
    }

    public int getAnimTicks() {
        return this.entityData.get(DATA_ANIM_TICKS);
    }

    public boolean isPhase2Model() {
        return this.entityData.get(DATA_PHASE2);
    }

    public boolean isBreakdownActive() {
        return this.entityData.get(DATA_BREAKDOWN);
    }

    public int getCounterSandevistanTicks() {
        return this.entityData.get(DATA_COUNTER_SANDY);
    }

    public boolean isCounterSandevistanActive() {
        return getCounterSandevistanTicks() > 0;
    }

    /** Идёт ли сейчас резня окружающих существ (синхронизировано клиенту для реакций Капри). */
    public boolean isSlaughteringOthers() {
        return this.entityData.get(DATA_SLAUGHTERING);
    }

    private void startClip(SmasherAnimClip clip) {
        this.entityData.set(DATA_ANIM_CLIP, clip.ordinal());
        this.entityData.set(DATA_ANIM_TICKS, 0);
        this.actionHitApplied = false;
        this.kneeDropLaunched = false;
    }

    private void setLocomotionClip(SmasherAnimClip clip) {
        if (getAnimClip() != clip) {
            this.entityData.set(DATA_ANIM_CLIP, clip.ordinal());
            this.entityData.set(DATA_ANIM_TICKS, 0);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // Неуязвим на время анимации breakdown
        if (isBreakdownActive()) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    this.getX(), this.getY() + 1.8, this.getZ(),
                    8, 0.5, 0.6, 0.5, 0.12);
            level.playSound(null, this.getX(), this.getY() + 1.5, this.getZ(),
                    SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 0.85F, 0.65F);
            return false;
        }

        // Не даём одному удару в Фазе 1 убить босса в обход breakdown и Фазы 2
        if (!isPhase2Model()) {
            float thresholdHp = this.getMaxHealth() * PHASE2_THRESHOLD;
            float projected = this.getHealth() - amount;
            if (projected <= thresholdHp) {
                boolean res = super.hurtServer(level, source, Math.max(0.5F, this.getHealth() - thresholdHp));
                if (this.getHealth() <= thresholdHp + 1.0F && !isBreakdownActive() && !isPhase2Model()) {
                    this.setHealth(Math.max(thresholdHp, 1.0F));
                    beginBreakdown(level);
                }
                return res;
            }
        }
        return super.hurtServer(level, source, amount);
    }

    private void beginBreakdown(ServerLevel level) {
        this.entityData.set(DATA_BREAKDOWN, true);
        this.entityData.set(DATA_COUNTER_SANDY, 0);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        startClip(SmasherAnimClip.BREAKDOWN);

        broadcastSmasherLine(level, "dialogue.sandevistan.smasher.breakdown");

        level.playSound(null, this.getX(), this.getY() + 1.6, this.getZ(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.5F, 0.58F);
        level.playSound(null, this.getX(), this.getY() + 1.6, this.getZ(),
                SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.35F, 0.45F);
        level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 1.9, this.getZ(), 5, 0.9, 0.8, 0.9, 0.0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.9, this.getZ(), 45, 0.9, 1.0, 0.9, 0.18);
    }

    private void finishBreakdown(ServerLevel level) {
        this.entityData.set(DATA_BREAKDOWN, false);
        this.entityData.set(DATA_PHASE2, true);
        this.bossEvent.setName(Component.translatable("entity.sandevistan.adam_smasher.phase2"));
        this.globalAttackCd = 10;
        this.kneeDropCd = 15;
        this.sandyCooldown = 80; // быстро включает красный Сандевистан в Фазе 2
        startClip(SmasherAnimClip.IDLE);

        // Взрыв ярости при переходе в Фазу 2
        unleashAoeSlam(level, 7.0, 12.0F, 1.05, 0.65);
        level.playSound(null, this.getX(), this.getY() + 1.6, this.getZ(),
                SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.25F, 0.62F);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);

        // Обновляем красный BossBar Арасаки
        this.bossEvent.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0F, 1.0F));
        updateBossBarPlayers(level);

        // Проверяем порог 45% на случай непрямого урона
        if (!isPhase2Model() && !isBreakdownActive() && this.getHealth() <= this.getMaxHealth() * PHASE2_THRESHOLD) {
            beginBreakdown(level);
        }

        // Инкремент тиков текущей анимации
        int nextTick = getAnimTicks() + 1;
        this.entityData.set(DATA_ANIM_TICKS, nextTick);

        // 1) Клип breakdown: босс замирает, искрит и по окончании 2.2с переключается на destroyed.bbmodel
        if (isBreakdownActive()) {
            this.getNavigation().stop();
            this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
            if (nextTick % 4 == 0) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        this.getX(), this.getY() + 1.7, this.getZ(), 14, 0.75, 0.85, 0.75, 0.15);
                level.sendParticles(RED_SPARK,
                        this.getX(), this.getY() + 1.8, this.getZ(), 10, 0.85, 0.90, 0.85, 0.08);
                level.sendParticles(ParticleTypes.LARGE_SMOKE,
                        this.getX(), this.getY() + 2.0, this.getZ(), 5, 0.6, 0.6, 0.6, 0.04);
            }
            if (nextTick == 16 || nextTick == 30) {
                level.playSound(null, this.getX(), this.getY() + 1.5, this.getZ(),
                        SoundEvents.IRON_GOLEM_DAMAGE, SoundSource.HOSTILE, 1.3F, 0.55F);
            }
            if (nextTick >= SmasherAnimClip.BREAKDOWN.lengthTicks) {
                finishBreakdown(level);
            }
            return;
        }

        // Уменьшаем кулдауны
        if (globalAttackCd > 0) globalAttackCd--;
        if (shoulderFireCd > 0) shoulderFireCd--;
        if (slamPressCd > 0) slamPressCd--;
        if (stepRamCd > 0) stepRamCd--;
        if (kneeDropCd > 0) kneeDropCd--;
        if (punchCd > 0) punchCd--;
        if (sandyCooldown > 0) sandyCooldown--;
        if (sandyFlankDashCd > 0) sandyFlankDashCd--;
        if (smasherTauntCd > 0) smasherTauntCd--;
        if (slaughterTauntCd > 0) slaughterTauntCd--;
        if (davidQuipCd > 0) davidQuipCd--;

        LivingEntity target = this.getTarget();
        if (target != null && (!target.isAlive() || target.isSpectator()
                || (target instanceof Player p && p.isCreative()))) {
            this.setTarget(null);
            target = null;
        }

        // Отслеживание резни не-игроков (для реплики Смэшера и синхронизации Капри)
        if (target != null && !(target instanceof Player)) {
            slaughterSignalTicks = Math.max(slaughterSignalTicks, 100);
            trySmasherSlaughterTaunt(level);
        }
        if (slaughterSignalTicks > 0) {
            slaughterSignalTicks--;
        }
        boolean slaughteringNow = slaughterSignalTicks > 0;
        if (this.entityData.get(DATA_SLAUGHTERING) != slaughteringNow) {
            this.entityData.set(DATA_SLAUGHTERING, slaughteringNow);
        }

        // Реплика при появлении / начале боя (1 раз)
        if (!introLineSpoken && (target instanceof Player || !level.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(36.0), Player::isAlive).isEmpty())) {
            introLineSpoken = true;
            int idx = 1 + this.random.nextInt(2);
            broadcastSmasherLine(level, "dialogue.sandevistan.smasher.intro." + idx);
        }

        // Затяжной бой с игроком в Сандевистане/киберскелете Дэвида
        if (target instanceof ServerPlayer sp) {
            combatTicks++;
            if (combatTicks >= 260 && davidQuipCd <= 0 && hasDavidChrome(sp)) {
                tryTriggerDavidQuote(level, sp, false);
            }
        }

        // 2) Автономный + Реактивный военный красный Сандевистан Смэшера
        ServerPlayer sandyPlayer = findActiveSandevistanPlayer(level);
        int counterTicks = getCounterSandevistanTicks();
        boolean p2 = isPhase2Model();
        if (sandyPlayer != null) {
            boolean wasInactive = counterTicks <= 0;
            // Мгновенно сбрасывает кулдаун и отвечает своим красным Сандевистаном (3.5–4.0с)
            sandyCooldown = 0;
            if (wasInactive) {
                activateRedSandevistan(level, sandyPlayer, true);
            } else {
                this.entityData.set(DATA_COUNTER_SANDY, Math.max(counterTicks, 50));
            }
            this.setTarget(sandyPlayer);
            target = sandyPlayer;

            // Каноничный диалог при первой встрече Сандевистанов (1 раз за бой)
            if (!sandevistanDialoguePlayed) {
                sandevistanDialoguePlayed = true;
                broadcastPlayerLine(level, sandyPlayer, "dialogue.sandevistan.smasher.player_sandy_shock");
                scheduleLine(level, this.position(), formatSmasherLine("dialogue.sandevistan.smasher.rudimentary"), 12);
            }
        } else if (counterTicks > 0) {
            this.entityData.set(DATA_COUNTER_SANDY, counterTicks - 1);
            if (counterTicks == 1) {
                // По завершении Сандевистана запускаем автономный кулдаун: 12–15с (Ф1) / 7–9с (Ф2)
                sandyCooldown = p2 ? (140 + this.random.nextInt(41)) : (240 + this.random.nextInt(61));
            }
        } else if (sandyCooldown <= 0 && target != null && this.distanceTo(target) <= SLAUGHTER_RANGE) {
            // Автономный запуск красного Сандевистана по кулдауну (3.5–4.0с)
            activateRedSandevistan(level, target, false);
        }

        boolean redSandyActive = isCounterSandevistanActive();
        SmasherAnimClip curClip = getAnimClip();

        // При включённом красном Сандевистане прерываем медленный ракетный залп ради ближнего штурма
        if (redSandyActive && curClip == SmasherAnimClip.SHOULDER_FIRE) {
            startClip(SmasherAnimClip.RUN);
            curClip = SmasherAnimClip.RUN;
        }

        // 3) Исполнение активного боевого клипа
        if (curClip.isActionAttack()) {
            tickActiveAttack(level, curClip, nextTick, target);
            return;
        }

        // 4) Выбор новой атаки или сближения с целью
        if (target != null) {
            faceTarget(target, 22.0F);
            double dist = this.distanceTo(target);

            // Режим военного красного Сандевистана: мгновенные рывки за спину/вбок + run + серия punch / step_ram!
            if (redSandyActive) {
                if (sandyFlankDashCd <= 0 && dist >= 3.2 && dist <= 22.0) {
                    performFlankBlinkDash(level, target);
                    sandyFlankDashCd = p2 ? 24 : 30;
                    dist = this.distanceTo(target);
                }
                if (dist <= 4.5 && punchCd <= 0) {
                    startClip(SmasherAnimClip.PUNCH);
                    punchCd = p2 ? 15 : 19;
                    globalAttackCd = 4;
                    return;
                }
                if (dist > 4.2 && dist <= 10.5 && stepRamCd <= 0) {
                    startClip(SmasherAnimClip.GROUND_SLAM_STEP_RAM);
                    stepRamCd = p2 ? 32 : 42;
                    globalAttackCd = 5;
                    return;
                }
                this.getNavigation().moveTo(target, 1.64);
                setLocomotionClip(SmasherAnimClip.RUN);
                return;
            }

            if (globalAttackCd <= 0) {
                SmasherAnimClip chosen = chooseAttack(dist, p2);
                if (chosen != null) {
                    this.getNavigation().stop();
                    startClip(chosen);
                    applyCooldownFor(chosen, p2);
                    return;
                }
            }

            // Движение к цели: бег на дальней дистанции / в Фазе 2, тяжёлый шаг на ближней
            boolean shouldRun = p2 ? (dist > 4.8) : (dist > 8.5);
            double moveSpeed = shouldRun ? (p2 ? 1.38 : 1.25) : (p2 ? 1.05 : 0.92);
            this.getNavigation().moveTo(target, moveSpeed);
            double horizSpeed = this.getDeltaMovement().horizontalDistanceSqr();
            if (horizSpeed > 0.0025) {
                setLocomotionClip(shouldRun ? SmasherAnimClip.RUN : SmasherAnimClip.WALK);
            } else {
                setLocomotionClip(SmasherAnimClip.IDLE);
            }
        } else {
            double horizSpeed = this.getDeltaMovement().horizontalDistanceSqr();
            setLocomotionClip(horizSpeed > 0.0025 ? SmasherAnimClip.WALK : SmasherAnimClip.IDLE);
        }
    }

    @Nullable
    private SmasherAnimClip chooseAttack(double dist, boolean phase2) {
        // Фаза 2: часто прыгаем с ground_slam_knee_drop со средней дистанции!
        if (phase2 && dist >= 5.5 && dist <= 18.0 && kneeDropCd <= 0 && this.onGround()) {
            if (this.random.nextFloat() < 0.65F) {
                lastAttackPattern = 4;
                return SmasherAnimClip.GROUND_SLAM_KNEE_DROP;
            }
        }

        // Средняя / дальняя дистанция: залп микроракет shoulder_fire или таран step_ram
        if (dist >= 9.0 && dist <= 32.0 && shoulderFireCd <= 0) {
            lastAttackPattern = 1;
            return SmasherAnimClip.SHOULDER_FIRE;
        }
        if (dist >= 4.5 && dist <= 10.5 && stepRamCd <= 0 && lastAttackPattern != 3) {
            lastAttackPattern = 3;
            return SmasherAnimClip.GROUND_SLAM_STEP_RAM;
        }
        // Редкий knee_drop в Фазе 1, если цель на средней дистанции
        if (!phase2 && dist >= 7.0 && dist <= 15.0 && kneeDropCd <= 0 && this.onGround() && this.random.nextFloat() < 0.25F) {
            lastAttackPattern = 4;
            return SmasherAnimClip.GROUND_SLAM_KNEE_DROP;
        }

        // Ближняя дистанция: чередуем punch и ground_slam_press (и step_ram)
        if (dist <= 5.2 && slamPressCd <= 0 && (lastAttackPattern == 0 || this.random.nextFloat() < 0.45F)) {
            lastAttackPattern = 2;
            return SmasherAnimClip.GROUND_SLAM_PRESS;
        }
        if (dist <= 4.3 && punchCd <= 0) {
            lastAttackPattern = 0;
            return SmasherAnimClip.PUNCH;
        }
        if (dist <= 24.0 && shoulderFireCd <= 0) {
            lastAttackPattern = 1;
            return SmasherAnimClip.SHOULDER_FIRE;
        }
        return null;
    }

    private void applyCooldownFor(SmasherAnimClip clip, boolean phase2) {
        float mult = phase2 ? 0.62F : 1.0F;
        switch (clip) {
            case PUNCH -> {
                punchCd = Math.round(28 * mult);
                globalAttackCd = Math.round(12 * mult);
            }
            case SHOULDER_FIRE -> {
                shoulderFireCd = Math.round(130 * mult);
                globalAttackCd = Math.round(18 * mult);
            }
            case GROUND_SLAM_PRESS -> {
                slamPressCd = Math.round(110 * mult);
                globalAttackCd = Math.round(20 * mult);
            }
            case GROUND_SLAM_STEP_RAM -> {
                stepRamCd = Math.round(95 * mult);
                globalAttackCd = Math.round(16 * mult);
            }
            case GROUND_SLAM_KNEE_DROP -> {
                kneeDropCd = Math.round((phase2 ? 78 : 135) * mult);
                globalAttackCd = Math.round(18 * mult);
            }
            default -> globalAttackCd = 10;
        }
    }

    private void tickActiveAttack(ServerLevel level, SmasherAnimClip clip, int tick, @Nullable LivingEntity target) {
        if (target != null) {
            faceTarget(target, clip == SmasherAnimClip.GROUND_SLAM_STEP_RAM ? 12.0F : 22.0F);
        }

        switch (clip) {
            case PUNCH -> {
                // Подшаг к цели при ударе
                if (tick >= 6 && tick <= 10 && target != null) {
                    Vec3 to = target.position().subtract(this.position());
                    Vec3 horiz = new Vec3(to.x, 0.0, to.z);
                    if (horiz.lengthSqr() > 1.0E-4 && horiz.length() > 2.2) {
                        Vec3 dir = horiz.normalize();
                        double dash = isCounterSandevistanActive() ? 0.42 : 0.24;
                        this.setDeltaMovement(dir.x * dash, this.getDeltaMovement().y, dir.z * dash);
                    }
                }
                if (tick == 10 && !actionHitApplied) {
                    actionHitApplied = true;
                    performPunchHit(level);
                }
            }
            case SHOULDER_FIRE -> {
                this.getNavigation().stop();
                // Веер из 5 ракет в Фазе 1 (тики 10, 13, 16, 19, 22) и 6 ракет в Фазе 2 (+ тик 25)
                int maxSalvo = isPhase2Model() ? 6 : 5;
                if (tick >= 10 && (tick - 10) % 3 == 0) {
                    int idx = (tick - 10) / 3;
                    if (idx >= 0 && idx < maxSalvo) {
                        fireShoulderMissile(level, target, idx, maxSalvo);
                    }
                }
            }
            case GROUND_SLAM_PRESS -> {
                this.getNavigation().stop();
                if (tick == 13 && !actionHitApplied) {
                    actionHitApplied = true;
                    unleashAoeSlam(level, 6.5, isPhase2Model() ? 18.0F : 15.0F, 0.95, 0.62);
                }
            }
            case GROUND_SLAM_STEP_RAM -> {
                if (tick >= 3 && tick <= 8) {
                    Vec3 forward = target != null
                            ? new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ())
                            : Vec3.directionFromRotation(0.0F, this.yBodyRot);
                    if (forward.lengthSqr() > 1.0E-4) {
                        Vec3 dir = forward.normalize();
                        double spd = isPhase2Model() ? 0.78 : 0.64;
                        this.setDeltaMovement(dir.x * spd, this.getDeltaMovement().y, dir.z * spd);
                    }
                }
                if (tick == 9 && !actionHitApplied) {
                    actionHitApplied = true;
                    unleashAoeSlam(level, 4.8, isPhase2Model() ? 19.0F : 16.0F, 1.25, 0.55);
                }
            }
            case GROUND_SLAM_KNEE_DROP -> {
                // Прыжок в цель на тике 5
                if (tick == 5 && !kneeDropLaunched) {
                    kneeDropLaunched = true;
                    Vec3 dir = target != null
                            ? new Vec3(target.getX() - this.getX(), 0.0, target.getZ() - this.getZ())
                            : Vec3.directionFromRotation(0.0F, this.yBodyRot);
                    double dist = Math.min(14.0, Math.max(4.0, dir.length()));
                    Vec3 norm = dir.lengthSqr() > 1.0E-4 ? dir.normalize() : Vec3.directionFromRotation(0.0F, this.yBodyRot);
                    double horizSpeed = Mth.clamp(dist * 0.115, 0.65, 1.42);
                    this.setDeltaMovement(norm.x * horizSpeed, 0.88, norm.z * horizSpeed);
                    this.hurtMarked = true;
                    level.playSound(null, this.getX(), this.getY(), this.getZ(),
                            ModSounds.BOOM_TAKEOFF, SoundSource.HOSTILE, 1.35F, 0.72F);
                }
                // Приземление или тик 19 -> сокрушительная ударная волна коленом!
                if (!actionHitApplied && ((tick >= 12 && this.onGround()) || tick == 19)) {
                    actionHitApplied = true;
                    unleashAoeSlam(level, 8.0, isPhase2Model() ? 20.0F : 17.0F, 1.20, 0.78);
                }
            }
            default -> {}
        }

        if (tick >= clip.lengthTicks) {
            startClip(SmasherAnimClip.IDLE);
        }
    }

    private void performPunchHit(ServerLevel level) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.yBodyRot).normalize();
        Vec3 impact = this.position().add(forward.scale(2.1)).add(0.0, 1.35, 0.0);
        AABB hitBox = new AABB(impact.x - 2.3, this.getY() - 0.5, impact.z - 2.3,
                impact.x + 2.3, this.getY() + 3.2, impact.z + 2.3);

        float dmg = (isPhase2Model() || isCounterSandevistanActive()) ? 17.0F : 14.5F;
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, hitBox,
                e -> e != this && e.isAlive() && !e.isSpectator() && !(e instanceof ArmorStand));
        for (LivingEntity e : victims) {
            e.hurtServer(level, this.damageSources().mobAttack(this), dmg);
            e.setDeltaMovement(e.getDeltaMovement().add(forward.x * 0.95, 0.38, forward.z * 0.95));
            e.hurtMarked = true;
            if (e instanceof ServerPlayer sp && dmg >= 6.0F) {
                trySmasherHitTaunt(level);
                tryTriggerDavidQuote(level, sp, true);
            } else if (!(e instanceof Player)) {
                slaughterSignalTicks = Math.max(slaughterSignalTicks, 120);
                trySmasherSlaughterTaunt(level);
            }
        }
        level.sendParticles(ParticleTypes.CRIT, impact.x, impact.y, impact.z, 14, 0.6, 0.5, 0.6, 0.12);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, impact.x, impact.y, impact.z, 10, 0.5, 0.4, 0.5, 0.14);
        level.playSound(null, impact.x, impact.y, impact.z,
                ModSounds.BOOM_PUNCH, SoundSource.HOSTILE, 1.15F, 0.76F);
    }

    private void fireShoulderMissile(ServerLevel level, @Nullable LivingEntity target, int idx, int total) {
        // Левое плечо Смэшера в мировых координатах (origin [-11.36, 45.61, 0.18] -> ~2.75 блока в высоту, 0.72 влево)
        float rad = (float) Math.toRadians(this.yBodyRot);
        double fwdX = -Math.sin(rad);
        double fwdZ = Math.cos(rad);
        double leftX = Math.cos(rad);
        double leftZ = Math.sin(rad);

        double sx = this.getX() + leftX * 0.78 + fwdX * 0.35;
        double sy = this.getY() + 2.75;
        double sz = this.getZ() + leftZ * 0.78 + fwdZ * 0.35;

        Vec3 baseDir;
        if (target != null && target.isAlive()) {
            baseDir = target.position().add(0.0, target.getBbHeight() * 0.55, 0.0)
                    .subtract(sx, sy, sz).normalize();
        } else {
            baseDir = new Vec3(fwdX, -0.05, fwdZ).normalize();
        }

        // Веерный разброс углов по горизонтали и лёгкий подъём вверх для красивой дуги
        double spreadNorm = (total <= 1) ? 0.0 : ((idx / (double) (total - 1)) - 0.5) * 2.0; // -1..+1
        double yawOffset = spreadNorm * Math.toRadians(28.0);
        double cos = Math.cos(yawOffset);
        double sin = Math.sin(yawOffset);
        double vx = baseDir.x * cos - baseDir.z * sin;
        double vz = baseDir.x * sin + baseDir.z * cos;
        double vy = Mth.clamp(baseDir.y + 0.24 + (0.06 * (1.0 - Math.abs(spreadNorm))), -0.2, 0.65);

        Vec3 vel = new Vec3(vx, vy, vz).normalize().scale(0.84);
        SmasherMissileEntity missile = new SmasherMissileEntity(level, this, target, sx, sy, sz, vel);
        level.addFreshEntity(missile);

        level.sendParticles(ParticleTypes.FLAME, sx, sy, sz, 10, 0.18, 0.18, 0.18, 0.06);
        level.sendParticles(ParticleTypes.SMOKE, sx, sy, sz, 8, 0.15, 0.15, 0.15, 0.04);
        level.playSound(null, sx, sy, sz, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 1.1F, 0.72F + idx * 0.05F);
    }

    private void unleashAoeSlam(ServerLevel level, double radius, float maxDamage, double horizKnock, double upKnock) {
        Vec3 center = this.position();
        AABB box = new AABB(center.x - radius, center.y - 2.0, center.z - radius,
                center.x + radius, center.y + 4.0, center.z + radius);
        List<LivingEntity> victims = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != this && e.isAlive() && !e.isSpectator() && !(e instanceof ArmorStand));

        for (LivingEntity e : victims) {
            double d = Math.sqrt(e.distanceToSqr(center));
            if (d > radius) continue;
            double falloff = Math.max(0.35, 1.0 - (d / (radius + 1.0)) * 0.65);
            float dealt = (float) (maxDamage * falloff);
            e.hurtServer(level, this.damageSources().mobAttack(this), dealt);

            Vec3 away = e.position().subtract(center);
            Vec3 horiz = new Vec3(away.x, 0.0, away.z);
            if (horiz.lengthSqr() > 1.0E-4) horiz = horiz.normalize();
            e.setDeltaMovement(e.getDeltaMovement().add(
                    horiz.x * horizKnock * falloff,
                    upKnock * falloff,
                    horiz.z * horizKnock * falloff));
            e.hurtMarked = true;
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1, false, true));
            if (e instanceof ServerPlayer sp && dealt >= 6.0F) {
                trySmasherHitTaunt(level);
                tryTriggerDavidQuote(level, sp, true);
            } else if (!(e instanceof Player)) {
                slaughterSignalTicks = Math.max(slaughterSignalTicks, 120);
                trySmasherSlaughterTaunt(level);
            }
        }

        // Кольцо пыли, обломков и красных искр
        int ring = 36;
        for (int i = 0; i < ring; i++) {
            double a = (i / (double) ring) * Math.PI * 2.0;
            double rx = center.x + Math.cos(a) * (radius * 0.60);
            double rz = center.z + Math.sin(a) * (radius * 0.60);
            level.sendParticles(ParticleTypes.POOF, rx, center.y + 0.25, rz, 2, 0.25, 0.15, 0.25, 0.06);
            if ((i & 1) == 0) {
                level.sendParticles(RED_SPARK, rx, center.y + 0.45, rz, 2, 0.18, 0.15, 0.18, 0.05);
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.5, center.z, 4, 1.4, 0.3, 1.4, 0.0);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y + 0.8, center.z, 32, 2.2, 0.6, 2.2, 0.18);
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.45F, 0.56F);
        level.playSound(null, center.x, center.y, center.z,
                ModSounds.BOOM_PUNCH, SoundSource.HOSTILE, 1.25F, 0.68F);
    }

    private void activateRedSandevistan(ServerLevel level, LivingEntity target, boolean reactive) {
        int duration = 70 + this.random.nextInt(11); // 3.5–4.0 секунды
        this.entityData.set(DATA_COUNTER_SANDY, duration);
        this.sandyFlankDashCd = reactive ? 6 : 8;
        this.punchCd = Math.min(this.punchCd, 6);
        this.stepRamCd = Math.min(this.stepRamCd, 16);

        level.playSound(null, this.getX(), this.getY() + 1.8, this.getZ(),
                ModSounds.START, SoundSource.HOSTILE, 1.45F, 0.68F);
        level.sendParticles(RED_SPARK, this.getX(), this.getY() + 1.6, this.getZ(),
                34, 1.0, 1.2, 1.0, 0.14);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.6, this.getZ(),
                18, 0.8, 1.0, 0.8, 0.16);
    }

    /** Мгновенный рывок за спину или с фланга от цели во время красного Сандевистана. */
    private void performFlankBlinkDash(ServerLevel level, LivingEntity target) {
        Vec3 from = this.position();
        Vec3 look = target.getLookAngle();
        Vec3 horizLook = new Vec3(look.x, 0.0, look.z);
        if (horizLook.lengthSqr() < 1.0E-4) {
            horizLook = target.position().subtract(from);
            horizLook = new Vec3(horizLook.x, 0.0, horizLook.z);
        }
        if (horizLook.lengthSqr() < 1.0E-4) return;
        horizLook = horizLook.normalize();
        Vec3 right = new Vec3(-horizLook.z, 0.0, horizLook.x);

        // Выбираем заход за спину (-horizLook * 2.8) или резкий фланговый выход влево/вправо
        int mode = this.random.nextInt(3);
        Vec3 offset = switch (mode) {
            case 0 -> horizLook.scale(-2.9);
            case 1 -> right.scale(2.8).add(horizLook.scale(-1.0));
            default -> right.scale(-2.8).add(horizLook.scale(-1.0));
        };

        Vec3 dest = target.position().add(offset);
        BlockPos feet = BlockPos.containing(dest.x, dest.y, dest.z);
        // Проверяем проходимость 3 блоков по высоте (иначе пробуем на 1 блок выше или делаем просто мощный рывок)
        boolean canTeleport = isPassableForSmasher(level, feet);
        if (!canTeleport && isPassableForSmasher(level, feet.above())) {
            dest = dest.add(0.0, 1.0, 0.0);
            canTeleport = true;
        }

        if (canTeleport) {
            // Плотная красная линия частиц от старта до точки рывка
            for (int i = 0; i <= 10; i++) {
                double frac = i / 10.0;
                double px = Mth.lerp(frac, from.x, dest.x);
                double py = Mth.lerp(frac, from.y, dest.y) + 1.3;
                double pz = Mth.lerp(frac, from.z, dest.z);
                level.sendParticles(RED_SPARK, px, py, pz, 5, 0.35, 0.65, 0.35, 0.04);
            }
            this.setPos(dest.x, dest.y, dest.z);
            faceTarget(target, 180.0F);
        } else {
            // Если за спиной стена — мощный ускоренный рывок напрямую к цели
            Vec3 to = target.position().subtract(from);
            Vec3 dir = new Vec3(to.x, 0.0, to.z).normalize();
            this.setDeltaMovement(dir.x * 1.15, Math.max(0.12, this.getDeltaMovement().y), dir.z * 1.15);
            this.hurtMarked = true;
        }

        level.playSound(null, this.getX(), this.getY() + 1.5, this.getZ(),
                ModSounds.BOOM_WHOOSH, SoundSource.HOSTILE, 1.25F, 0.78F);
        level.sendParticles(RED_SPARK, this.getX(), this.getY() + 1.5, this.getZ(),
                22, 0.7, 0.9, 0.7, 0.10);
    }

    private static boolean isPassableForSmasher(ServerLevel level, BlockPos feet) {
        return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                && level.getBlockState(feet.above(2)).getCollisionShape(level, feet.above(2)).isEmpty();
    }

    public static boolean hasDavidChrome(Player player) {
        if (player == null) return false;
        if (ModAttachments.hasMech(player)) return true;
        ItemStack os = player.getAttachedOrCreate(ModAttachments.IMPLANT);
        return !os.isEmpty() && os.is(ModItems.SANDEVISTAN_DAVID);
    }

    /** Реплика при резне окружающих существ (с кулдауном 22–30 с, только если рядом есть игрок). */
    public void trySmasherSlaughterTaunt(ServerLevel level) {
        if (slaughterTauntCd > 0) return;
        if (level.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(48.0), Player::isAlive).isEmpty()) {
            return;
        }
        slaughterTauntCd = 440 + this.random.nextInt(160);
        broadcastSmasherLine(level, "dialogue.sandevistan.smasher.slaughter");
    }

    /** Боевой выкрик Смэшера при сильном ударе / отбрасывании игрока (с кулдауном 12–16 с). */
    public void trySmasherHitTaunt(ServerLevel level) {
        if (smasherTauntCd > 0) return;
        if (this.random.nextFloat() > 0.60F) return;
        smasherTauntCd = 240 + this.random.nextInt(100);
        int idx = 1 + this.random.nextInt(2);
        broadcastSmasherLine(level, "dialogue.sandevistan.smasher.hit." + idx);
    }

    /** Отправляет в чат фразу Дэвида Мартинеса от имени игрока (с защитой от спама). */
    public void tryTriggerDavidQuote(ServerLevel level, ServerPlayer player, boolean onHeavyHit) {
        if (davidQuipCd > 0 || !hasDavidChrome(player)) return;
        if (onHeavyHit && this.random.nextFloat() > 0.55F) return;
        davidQuipCd = 340 + this.random.nextInt(140); // 17–24 сек
        int idx = 1 + this.random.nextInt(2);
        broadcastPlayerLine(level, player, "dialogue.sandevistan.smasher.david." + idx);
    }

    private void broadcastSmasherLine(ServerLevel level, String translationKey) {
        sendToNearbyPlayers(level, this.position(), formatSmasherLine(translationKey));
    }

    private void broadcastPlayerLine(ServerLevel level, ServerPlayer speaker, String translationKey) {
        sendToNearbyPlayers(level, this.position(), formatPlayerLine(speaker.getName().getString(), translationKey));
    }

    @Nullable
    private ServerPlayer findActiveSandevistanPlayer(ServerLevel level) {
        double r2 = COUNTER_SANDY_RANGE * COUNTER_SANDY_RANGE;
        ServerPlayer nearest = null;
        double bestD2 = r2;
        for (ServerPlayer user : TimeDilation.users()) {
            if (user.level() == level && user.isAlive() && !user.isSpectator()) {
                double d2 = user.distanceToSqr(this);
                if (d2 <= bestD2) {
                    bestD2 = d2;
                    nearest = user;
                }
            }
        }
        return nearest;
    }

    private void faceTarget(LivingEntity target, float maxTurn) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float desiredYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        float nextYaw = Mth.approachDegrees(this.getYRot(), desiredYaw, maxTurn);
        this.setYRot(nextYaw);
        this.yBodyRot = nextYaw;
        this.yHeadRot = nextYaw;
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);
    }

    private void updateBossBarPlayers(ServerLevel level) {
        AABB box = this.getBoundingBox().inflate(BOSSBAR_RANGE);
        List<ServerPlayer> nearby = level.getEntitiesOfClass(ServerPlayer.class, box,
                p -> p.isAlive() && !p.isSpectator());
        Set<ServerPlayer> wanted = new HashSet<>(nearby);
        for (ServerPlayer p : wanted) {
            this.bossEvent.addPlayer(p);
        }
        List<ServerPlayer> current = List.copyOf(this.bossEvent.getPlayers());
        for (ServerPlayer p : current) {
            if (!wanted.contains(p)) {
                this.bossEvent.removePlayer(p);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            // В Фазе 2 Смэшер постоянно дымится и искрит красными частицами
            if (isPhase2Model() && this.isAlive()) {
                if (this.tickCount % 2 == 0) {
                    double px = this.getX() + (this.random.nextDouble() - 0.5) * 1.1;
                    double py = this.getY() + 1.0 + this.random.nextDouble() * 1.6;
                    double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.1;
                    this.level().addParticle(ParticleTypes.LARGE_SMOKE, px, py, pz, 0.0, 0.05, 0.0);
                    this.level().addParticle(RED_SPARK, px, py, pz, 0.0, 0.03, 0.0);
                }
                if (this.tickCount % 4 == 0) {
                    double px = this.getX() + (this.random.nextDouble() - 0.5) * 1.2;
                    double py = this.getY() + 1.2 + this.random.nextDouble() * 1.4;
                    double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.2;
                    this.level().addParticle(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 0.0, 0.04, 0.0);
                }
            }
            if (isCounterSandevistanActive() && this.isAlive()) {
                for (int i = 0; i < 3; i++) {
                    double px = this.getX() + (this.random.nextDouble() - 0.5) * 1.3;
                    double py = this.getY() + 0.4 + this.random.nextDouble() * 2.4;
                    double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.3;
                    this.level().addParticle(RED_SPARK, px, py, pz, 0.0, 0.02, 0.0);
                }
            }
            if (isBreakdownActive()) {
                double px = this.getX() + (this.random.nextDouble() - 0.5) * 1.2;
                double py = this.getY() + 1.2 + this.random.nextDouble() * 1.5;
                double pz = this.getZ() + (this.random.nextDouble() - 0.5) * 1.2;
                this.level().addParticle(DARK_SMOKE, px, py, pz, 0.0, 0.05, 0.0);
            }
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
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.6, this.getZ(), 1, 0, 0, 0, 0);
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.6, this.getZ(), 60, 1.2, 1.2, 1.2, 0.22);
            sl.playSound(null, this.getX(), this.getY() + 1.6, this.getZ(),
                    SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 1.3F, 0.65F);

            // Предсмертный хрип Адама Смэшера
            int deathIdx = 1 + this.random.nextInt(2);
            sendToNearbyPlayers(sl, this.position(), formatSmasherLine("dialogue.sandevistan.smasher.death." + deathIdx));

            // Победная фраза игрока через 15 тиков
            ServerPlayer killer = null;
            if (source.getEntity() instanceof ServerPlayer sp) {
                killer = sp;
            } else {
                List<ServerPlayer> near = sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(48.0), Player::isAlive);
                if (!near.isEmpty()) killer = near.get(0);
            }
            if (killer != null) {
                scheduleLine(sl, this.position(),
                        formatPlayerLine(killer.getName().getString(), "dialogue.sandevistan.smasher.player_victory"),
                        15);
            }

            // Репутация и Street Cred всем игрокам в радиусе 48 блоков
            for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, this.getBoundingBox().inflate(48.0), Player::isAlive)) {
                PerkManager.addReputation(sp, 40);
                PerkManager.addStreetCred(sp, 100);
            }
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        // 1) Гарантированное Ядро киберскелета Смэшера
        this.spawnAtLocation(level, new ItemStack(ModItems.SMASHER_CYBER_CORE, 1));
        // 2) Компоненты Tier 5 (6–10 шт. для улучшений Tier 5++)
        this.spawnAtLocation(level, new ItemStack(ModItems.ITEM_COMPONENT_TIER5, 6 + this.random.nextInt(5)));
        // 3) Культовая катана Уровня 5++ (Сатори / Бякко / Термокатана)
        Item[] iconicKatanas = {ModItems.KATANA_SATORI, ModItems.KATANA_BYAKKO, ModItems.KATANA_THERMAL};
        ItemStack katana = new ItemStack(iconicKatanas[this.random.nextInt(iconicKatanas.length)]);
        katana.set(ModDataComponents.CYBERWARE_UPGRADE,
                CyberwareUpgradeHelper.buildData(katana, CyberwareTier.TIER_5_PLUS_PLUS, true));
        this.spawnAtLocation(level, katana);
        // 4) Не найденный культовый имплант Edgerunners (если в мире ещё остались) + ингаляторы T3
        ItemStack unique = CyberwareWorldState.get(level.getServer()).claimNextUniqueEdgerunner(this.random);
        if (!unique.isEmpty()) {
            this.spawnAtLocation(level, unique);
        }
        this.spawnAtLocation(level, new ItemStack(ModItems.MAXDOC_T3, 2));
        this.spawnAtLocation(level, new ItemStack(ModItems.BOUNCE_BACK_T3, 2));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.IRON_GOLEM_STEP;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.45F + this.random.nextFloat() * 0.12F;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("SmasherPhase2", isPhase2Model());
        output.putBoolean("SmasherBreakdown", isBreakdownActive());
        output.putBoolean("SmasherSandyDialogue", this.sandevistanDialoguePlayed);
        output.putBoolean("SmasherIntroSpoken", this.introLineSpoken);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        boolean p2 = input.getBooleanOr("SmasherPhase2", false);
        this.entityData.set(DATA_PHASE2, p2);
        this.entityData.set(DATA_BREAKDOWN, input.getBooleanOr("SmasherBreakdown", false));
        this.sandevistanDialoguePlayed = input.getBooleanOr("SmasherSandyDialogue", false);
        this.introLineSpoken = input.getBooleanOr("SmasherIntroSpoken", false);
        if (p2) {
            this.bossEvent.setName(Component.translatable("entity.sandevistan.adam_smasher.phase2"));
        }
    }
}
