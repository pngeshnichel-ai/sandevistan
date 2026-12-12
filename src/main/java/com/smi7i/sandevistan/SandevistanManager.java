package com.smi7i.sandevistan;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Серверная логика Сандевистана:
 * - Классический «Сандевистан»: 10 секунд работы, перегрев и кулдаун 5с;
 * - Экспериментальный «Сандевистан» Дэвида (Cyberpunk: Edgerunners):
 *   переключаемый режим без таймера (КД 0.5с), усиленная скорость атаки и бега,
 *   постепенно накапливает киберпсихоз каждую секунду работы; на максимальной стадии
 *   наносит периодический урон (1–2 HP раз в 2с — «кровотечение из носа») до выключения или укола Иммуноблокатора.
 */
public class SandevistanManager {
    public static final int DURATION = 200;               // 10 секунд (классический)
    public static final int DAVID_DURATION = 2400;        // 120 секунд (автоподдержка в переключаемом режиме)
    public static final int DAVID_COOLDOWN = 10;          // 0.5 секунды после ручного выключения Дэвида
    public static final int OVERHEAT_TICKS = 200;         // 10 секунд штрафа после перегрева
    public static final int MANUAL_COOLDOWN = 100;        // 5 секунд после ручного выключения
    public static final int PSYCHOSIS_STREAK = 3;         // стадий до киберпсихоза
    public static final int PSYCHOSIS_TICKS = 300;        // 15 секунд приступа
    public static final int IMMUNOBLOCKER_DURATION = 1200; // 60 секунд баффа -50% накопления киберпсихоза

    private static final float DAVID_NEURAL_LOAD_PER_SEC = 0.065F; // ~15.4с на 1 стадию (~30.8с под иммуноблокатором)
    private static final int DAVID_BLEED_INTERVAL = 40;           // раз в 2 секунды
    private static final float DAVID_BLEED_DAMAGE = 1.5F;         // 1–2 HP («кровотечение из носа»)
    private static final int CALM_STAGE_DECAY_TICKS = 900;        // 45с спокойствия после готовности дефрага -> авто-спад стадии

    public static final Identifier SPEED_BOOST_ID = Identifier.fromNamespaceAndPath("sandevistan", "speed_boost");
    public static final double SPEED_BOOST = 0.5;
    public static final double DAVID_SPEED_BOOST = 0.65;
    public static final Identifier ATTACK_SPEED_BOOST_ID = Identifier.fromNamespaceAndPath("sandevistan", "attack_speed_boost");
    public static final double ATTACK_SPEED_BOOST = 1.0;
    public static final double DAVID_ATTACK_SPEED_BOOST = 1.45;
    public static final Identifier MINING_BOOST_ID = Identifier.fromNamespaceAndPath("sandevistan", "mining_boost");
    public static final double MINING_BOOST = 1.0;

    public static final Identifier OVERHEAT_SLOW_ID = Identifier.fromNamespaceAndPath("sandevistan", "overheat_slow");
    public static final double OVERHEAT_SLOW = -0.35;
    public static final Identifier OVERHEAT_WEAK_ID = Identifier.fromNamespaceAndPath("sandevistan", "overheat_weak");
    public static final double OVERHEAT_WEAK = -0.5;

    private static final DustParticleOptions BLOOD_DUST = new DustParticleOptions(0xD81224, 1.15F);
    private static final DustParticleOptions IMMUNO_DUST = new DustParticleOptions(0x2CE8F5, 1.0F);

    private static final Map<UUID, State> STATES = new HashMap<>();

    private static class State {
        boolean active;
        int ticksLeft;
        int cooldown;
        int streak;
        int overheatTicks;
        int psychosisTicks;
        int defragTicks;
        boolean forced;
        float neuralLoad;
        /** Остаток баффа Иммуноблокатора (тики): замедляет накопление киберпсихоза на 50%. */
        int immunoblockerTicks;
        /** Счётчик тиков непрерывной работы Экспериментального Сандевистана Дэвида. */
        int davidActiveTicks;
        /** Таймер периодического урона («кровотечение из носа») на пике киберпсихоза. */
        int davidBleedTicks;
        /** Флаг перегрузки Дэвида (активен на максимальной стадии киберпсихоза). */
        boolean davidOverload;
        /** Приступ вызван вражеским скриптом «Киберпсихоз» (без заморозки мира Сандевистаном и без штрафа перегрева после). */
        boolean inducedByHack;
        /** Таймер пассивного спада стадии киберпсихоза вне боя после готовности дефрагментации. */
        int calmDecayTicks;
    }

    public static boolean isAnySandevistan(@Nullable ItemStack stack) {
        return stack != null && (stack.is(ModItems.SANDEVISTAN) || stack.is(ModItems.SANDEVISTAN_DAVID));
    }

    public static boolean isDavidSandevistan(@Nullable ItemStack stack) {
        return stack != null && stack.is(ModItems.SANDEVISTAN_DAVID);
    }

    public static boolean hasAnySandevistan(@Nullable Player player) {
        return player != null && isAnySandevistan(player.getAttachedOrCreate(ModAttachments.IMPLANT));
    }

    public static boolean hasDavidSandevistan(@Nullable Player player) {
        return player != null && isDavidSandevistan(player.getAttachedOrCreate(ModAttachments.IMPLANT));
    }

    /**
     * Добавляет нейронагрузку в общую шкалу киберпсихоза (от скриптов, красной зоны нагрузки, Сандевистана Дэвида).
     * Под действием Иммуноблокатора накопление замедлено на 50%.
     */
    public static void addNeuralLoad(ServerPlayer player, float load) {
        if (load <= 0.0F) return;
        State s = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        if (s.psychosisTicks > 0) return;

        float effective = s.immunoblockerTicks > 0 ? load * 0.50F : load;
        effective *= PerkManager.psychosisBuildupMult(player);
        s.neuralLoad += effective;
        boolean changed = false;
        boolean davidRunning = s.active && !s.forced && hasDavidSandevistan(player);

        while (s.neuralLoad >= 1.0F) {
            s.neuralLoad -= 1.0F;
            changed = true;
            if (davidRunning) {
                // Сандевистан Дэвида НЕ выключается принудительно на 3/3 — переходит в перегрузку с кровотечением
                if (s.streak < PSYCHOSIS_STREAK) {
                    s.streak++;
                    s.defragTicks = DEFRAG_WAIT;
                }
                if (s.streak >= PSYCHOSIS_STREAK) {
                    s.neuralLoad = 0.0F;
                    if (!s.davidOverload) {
                        s.davidOverload = true;
                        s.davidBleedTicks = 20;
                        player.setAttached(ModAttachments.DAVID_OVERLOAD, true);
                        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                ModSounds.PSYCHOSIS_START, SoundSource.PLAYERS, 0.75F, 1.15F);
                    }
                    break;
                }
            } else {
                if (s.streak + 1 >= PSYCHOSIS_STREAK) {
                    startPsychosis(player, s);
                    return;
                }
                s.streak++;
                s.defragTicks = DEFRAG_WAIT;
            }
        }
        if (changed) {
            sync(player, s);
        }
    }

    /**
     * Применение Иммуноблокатора (Cyberpunk: Edgerunners):
     * - Снимает 1.5–2 уровня киберпсихоза, мгновенно гасит красные помехи перегрева и перегрузку Дэвида;
     * - Даёт 60с защиты (-50% накопления киберпсихоза);
     * - Повторный укол во время действия баффа вызывает тошноту на 5 секунд.
     */
    public static void applyImmunoblocker(ServerPlayer player) {
        State s = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        boolean overdose = s.immunoblockerTicks > 0;

        // Снимаем до 2 уровней киберпсихоза (1.75–2.0 с учётом дробной нагрузки) и очищаем красные глитчи
        if (s.psychosisTicks > 0) {
            s.psychosisTicks = 0;
            s.inducedByHack = false;
            s.streak = Math.max(0, PSYCHOSIS_STREAK - 2);
            s.neuralLoad = 0.0F;
            s.cooldown = 0;
            if (!s.active) {
                setSpeedBoost(player, false);
            }
        } else {
            float total = s.streak + s.neuralLoad;
            float reduced = Math.max(0.0F, total - 1.85F);
            s.streak = (int) Math.floor(reduced);
            s.neuralLoad = reduced - s.streak;
        }
        s.calmDecayTicks = 0;
        if (s.streak == 0) {
            s.defragTicks = 0;
        }
        s.overheatTicks = 0;
        setOverheatPenalty(player, false);
        if (s.davidOverload && s.streak < PSYCHOSIS_STREAK) {
            s.davidOverload = false;
            s.davidBleedTicks = 0;
            player.setAttached(ModAttachments.DAVID_OVERLOAD, false);
        }

        s.immunoblockerTicks = Math.round(IMMUNOBLOCKER_DURATION * PerkManager.immunoblockerDurationMult(player));
        player.setAttached(ModAttachments.IMMUNOBLOCKER_TICKS, s.immunoblockerTicks);

        // Перк «Медблок»: лечение 2 / 4 HP при использовании Иммуноблокатора
        float heal = PerkManager.immunoblockerHealAmount(player);
        if (heal > 0.0F) {
            player.heal(heal);
        }

        ServerLevel level = player.level();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.MECH_INJECT, SoundSource.PLAYERS, 0.85F, 1.28F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.40F, 1.55F);
        level.sendParticles(IMMUNO_DUST,
                player.getX(), player.getY() + 1.15, player.getZ(),
                18, 0.35, 0.45, 0.35, 0.04);

        if (overdose) {
            player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 100, 0, false, true));
        }
        sync(player, s);
    }

    /** Сокращает текущую перезарядку Сандевистана на долю pct (перк Реакции «Адреналиновый выброс»). */
    public static void reduceCooldownPct(ServerPlayer player, float pct) {
        State s = STATES.get(player.getUUID());
        if (s == null || s.cooldown <= 0 || pct <= 0.0F) return;
        s.cooldown = Math.max(0, Math.round(s.cooldown * (1.0F - pct)));
        sync(player, s);
    }

    /** Включить Сандевистан на ticks тиков «извне» (способность костюма-меха). */
    public static void forceActive(ServerPlayer player, int ticks) {
        State s = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        s.active = true;
        s.forced = true;
        s.ticksLeft = ticks;
        setSpeedBoost(player, true);
        sync(player, s);
    }

    /** Насильно запускает приступ киберпсихоза на игроке от быстрого скрипта «Киберпсихоз» (Кибердека). */
    public static void inflictCyberpsychosis(ServerPlayer victim, int durationTicks) {
        if (victim == null || !victim.isAlive() || victim.isSpectator()) return;
        State s = STATES.computeIfAbsent(victim.getUUID(), id -> new State());
        s.active = false;
        s.forced = false;
        s.overheatTicks = 0;
        s.davidOverload = false;
        s.davidBleedTicks = 0;
        s.calmDecayTicks = 0;
        s.inducedByHack = true;
        s.psychosisTicks = Math.max(s.psychosisTicks, durationTicks);
        victim.setAttached(ModAttachments.DAVID_OVERLOAD, false);
        setSpeedBoost(victim, false);
        setOverheatPenalty(victim, false);

        if (CyberdeckServer.hasCyberdeck(victim)) {
            CyberdeckServer.drainAllRam(victim);
            CyberdeckServer.tickPsychosisGlitch(victim, s.psychosisTicks);
        } else {
            victim.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 80, 0, false, false));
        }
        sync(victim, s);
    }

    public static final int DEFRAG_WAIT = 1800;
    private static final int DEFRAG_SLACK = 100;

    public static void init() {
        TimeDilation.init();
        ServerTickEvents.END_SERVER_TICK.register(SandevistanManager::tick);
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> STATES.remove(handler.getPlayer().getUUID()));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer player) {
                forceOff(player);
            }
        });
    }

    public static void onAction(ServerPlayer player, int action) {
        State s = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        boolean david = hasDavidSandevistan(player);
        if (action == 0) {
            if (s.active) return;
            if (!hasImplant(player)) return;
            if (s.cooldown > 0) {
                sync(player, s);
                return;
            }
            s.active = true;
            float sandyTierMult = CyberwareUpgradeHelper.statMultiplier(player.getAttachedOrCreate(ModAttachments.IMPLANT));
            int scaledDuration = Math.max(80, Math.round(DURATION * sandyTierMult));
            s.ticksLeft = david ? DAVID_DURATION : (scaledDuration + PerkManager.extraSandevistanTicks(player));
            s.davidActiveTicks = 0;
            if (david && s.streak >= PSYCHOSIS_STREAK) {
                s.davidOverload = true;
                s.davidBleedTicks = 25;
                player.setAttached(ModAttachments.DAVID_OVERLOAD, true);
            }
            setSpeedBoost(player, true);
            if (!david) {
                CyberwareCapacity.onActiveAbilityUse(player, 0.25F);
            }
            sync(player, s);
        } else if (action == 1) {
            if (!s.active || s.psychosisTicks > 0 || s.forced) return;
            s.active = false;
            int baseCd = david ? DAVID_COOLDOWN : MANUAL_COOLDOWN;
            s.cooldown = Math.max(5, Math.round(baseCd * PerkManager.implantCooldownMult(player)));
            if (s.davidOverload) {
                s.davidOverload = false;
                s.davidBleedTicks = 0;
                player.setAttached(ModAttachments.DAVID_OVERLOAD, false);
            }
            setSpeedBoost(player, false);
            sync(player, s);
        } else if (action == 2) {
            if (s.streak <= 0 || s.defragTicks > DEFRAG_SLACK || s.active || s.psychosisTicks > 0) {
                sync(player, s);
                return;
            }
            s.streak--;
            s.defragTicks = s.streak > 0 ? DEFRAG_WAIT : 0;
            sync(player, s);
        }
    }

    /** Включает или снимает бонусы Сандевистана (у Дэвида скорость передвижения и атаки выше). */
    private static void setSpeedBoost(ServerPlayer player, boolean on) {
        boolean david = hasDavidSandevistan(player);
        setModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_BOOST_ID,
                david ? DAVID_SPEED_BOOST : SPEED_BOOST, on);
        setModifier(player.getAttribute(Attributes.ATTACK_SPEED), ATTACK_SPEED_BOOST_ID,
                david ? DAVID_ATTACK_SPEED_BOOST : ATTACK_SPEED_BOOST, on);
        setModifier(player.getAttribute(Attributes.BLOCK_BREAK_SPEED), MINING_BOOST_ID, MINING_BOOST, on);
    }

    private static void setOverheatPenalty(ServerPlayer player, boolean on) {
        setModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), OVERHEAT_SLOW_ID, OVERHEAT_SLOW, on);
        setModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), OVERHEAT_WEAK_ID, OVERHEAT_WEAK, on);
    }

    private static void setModifier(AttributeInstance attribute, Identifier id, double amount, boolean on) {
        if (attribute == null) return;
        attribute.removeModifier(id);
        if (on) {
            attribute.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    public static final float DAMAGE_DIVISOR = 2.5F;

    public static boolean isDamageReduced(ServerPlayer player) {
        State s = STATES.get(player.getUUID());
        return s != null && (s.active || (s.psychosisTicks > 0 && !s.inducedByHack && hasImplant(player)));
    }

    public static boolean isInPsychosis(ServerPlayer player) {
        State s = STATES.get(player.getUUID());
        return s != null && s.psychosisTicks > 0;
    }

    public static boolean isActive(ServerPlayer player) {
        State s = STATES.get(player.getUUID());
        return s != null && s.active;
    }

    private static boolean hasImplant(ServerPlayer player) {
        return hasAnySandevistan(player);
    }

    private static void forceOff(ServerPlayer player) {
        State s = STATES.get(player.getUUID());
        if (s == null) return;
        s.active = false;
        s.forced = false;
        s.cooldown = 0;
        s.streak = 0;
        s.neuralLoad = 0.0F;
        s.defragTicks = 0;
        s.overheatTicks = 0;
        s.psychosisTicks = 0;
        s.immunoblockerTicks = 0;
        s.davidActiveTicks = 0;
        s.davidBleedTicks = 0;
        s.davidOverload = false;
        s.inducedByHack = false;
        s.calmDecayTicks = 0;
        player.setAttached(ModAttachments.IMMUNOBLOCKER_TICKS, 0);
        player.setAttached(ModAttachments.DAVID_OVERLOAD, false);
        setSpeedBoost(player, false);
        setOverheatPenalty(player, false);
        sync(player, s);
    }

    private static void sync(ServerPlayer player, State s) {
        ServerPlayNetworking.send(player, new StatePayload(s.active, s.ticksLeft, s.streak, s.overheatTicks, s.psychosisTicks,
                s.defragTicks));
    }

    private static void tick(MinecraftServer server) {
        tickPlayers(server);
        List<ServerPlayer> active = new ArrayList<>();
        List<ServerPlayer> psychosis = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            State s = STATES.get(player.getUUID());
            if (s == null) continue;
            boolean sandyPsychosis = s.psychosisTicks > 0 && !s.inducedByHack && hasImplant(player);
            if (s.active || sandyPsychosis) active.add(player);
            if (sandyPsychosis) psychosis.add(player);
        }
        TimeDilation.tick(server, active, psychosis);
    }

    private static void tickPlayers(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            State s = STATES.get(player.getUUID());
            if (s == null) continue;

            // Тик баффа Иммуноблокатора
            if (s.immunoblockerTicks > 0) {
                s.immunoblockerTicks--;
                if (s.immunoblockerTicks == 0 || s.immunoblockerTicks % 10 == 0) {
                    player.setAttached(ModAttachments.IMMUNOBLOCKER_TICKS, s.immunoblockerTicks);
                }
            }

            if (s.psychosisTicks > 0) {
                tickPsychosis(player, s);
                continue;
            }

            if (!s.active) {
                if (s.davidOverload) {
                    s.davidOverload = false;
                    s.davidBleedTicks = 0;
                    player.setAttached(ModAttachments.DAVID_OVERLOAD, false);
                }
                if (s.cooldown > 0) s.cooldown--;
                boolean outOfCombat = PerkManager.isOutOfCombat(player);
                boolean fastCalm = PerkManager.has(player, PerkNode.TECH_NEURO_REGEN) || s.immunoblockerTicks > 0;
                // Пассивное остывание дробной нейронагрузки вне боя, чтобы она не копилась бесконечно между боями
                if (outOfCombat && s.neuralLoad > 0.0F && player.tickCount % 20 == 0) {
                    s.neuralLoad = Math.max(0.0F, s.neuralLoad - (fastCalm ? 0.06F : 0.03F));
                }
                if (s.streak > 0 && s.defragTicks > 0) {
                    int step = (fastCalm && outOfCombat) ? 2 : 1;
                    s.defragTicks = Math.max(0, s.defragTicks - step);
                    s.calmDecayTicks = 0;
                    if (s.defragTicks == 0 || s.defragTicks % 200 == 0) sync(player, s);
                } else if (s.streak > 0 && s.defragTicks == 0 && outOfCombat) {
                    // Мягкий авто-спад стадии киберпсихоза после длительного отдыха вне боя
                    s.calmDecayTicks += fastCalm ? 2 : 1;
                    if (s.calmDecayTicks >= CALM_STAGE_DECAY_TICKS) {
                        s.calmDecayTicks = 0;
                        s.streak--;
                        s.defragTicks = s.streak > 0 ? DEFRAG_WAIT : 0;
                        sync(player, s);
                    }
                } else {
                    s.calmDecayTicks = 0;
                }
                if (s.overheatTicks > 0) {
                    s.overheatTicks--;
                    if (s.overheatTicks == 0) {
                        setOverheatPenalty(player, false);
                        sync(player, s);
                    }
                }
                continue;
            }

            if (!s.forced && !hasImplant(player)) {
                s.active = false;
                s.cooldown = MANUAL_COOLDOWN;
                s.davidOverload = false;
                player.setAttached(ModAttachments.DAVID_OVERLOAD, false);
                setSpeedBoost(player, false);
                sync(player, s);
                continue;
            }

            // ===== Экспериментальный «Сандевистан» Дэвида: без таймера, но копит киберпсихоз и вызывает кровотечение =====
            if (!s.forced && hasDavidSandevistan(player)) {
                s.ticksLeft = DAVID_DURATION;
                s.davidActiveTicks++;

                // Раз в секунду начисляем очки киберпсихоза (под иммуноблокатором -50%)
                if (s.davidActiveTicks % 20 == 0) {
                    addNeuralLoad(player, DAVID_NEURAL_LOAD_PER_SEC);
                }

                // На максимальной стадии (3/3): нейроперегрузка -> периодический урон 1–2 HP раз в 2с + красные частицы
                if (s.streak >= PSYCHOSIS_STREAK) {
                    if (!s.davidOverload) {
                        s.davidOverload = true;
                        player.setAttached(ModAttachments.DAVID_OVERLOAD, true);
                    }
                    tickDavidOverloadBleed(player, s);
                } else if (s.davidOverload) {
                    s.davidOverload = false;
                    player.setAttached(ModAttachments.DAVID_OVERLOAD, false);
                }

                if (s.davidActiveTicks % 40 == 0) {
                    sync(player, s);
                }
                continue;
            }

            // ===== Обычный «Сандевистан» или «Последний бой» меха =====
            s.ticksLeft--;
            if (s.ticksLeft <= 0 && s.forced) {
                s.active = false;
                s.forced = false;
                setSpeedBoost(player, false);
                sync(player, s);
            } else if (s.ticksLeft <= 0) {
                overheat(player, s);
            } else if (s.ticksLeft % 20 == 0) {
                sync(player, s);
            }
        }
    }

    /** Перегрузка организма Дэвида на пике киберпсихоза: «кровотечение из носа» (1.5 HP раз в 2с) + алые частицы. */
    private static void tickDavidOverloadBleed(ServerPlayer player, State s) {
        ServerLevel level = player.level();
        // Алые капли/искры у лица и корпуса
        if (s.davidActiveTicks % 5 == 0) {
            Vec3 face = player.getEyePosition().add(player.getLookAngle().scale(0.28)).add(0.0, -0.14, 0.0);
            level.sendParticles(BLOOD_DUST, face.x, face.y, face.z, 3, 0.12, 0.10, 0.12, 0.01);
        }
        if (--s.davidBleedTicks <= 0) {
            s.davidBleedTicks = DAVID_BLEED_INTERVAL;
            // Урон 1–2 HP (1.5F — ощутимое кровотечение из носа, но не мгновенная смерть)
            float dmg = DAVID_BLEED_DAMAGE + (player.getRandom().nextBoolean() ? 0.5F : -0.5F);
            player.hurtServer(level, player.damageSources().wither(), dmg);
            Vec3 face = player.getEyePosition().add(player.getLookAngle().scale(0.25)).add(0.0, -0.12, 0.0);
            level.sendParticles(BLOOD_DUST, face.x, face.y, face.z, 12, 0.18, 0.15, 0.18, 0.03);
            level.sendParticles(ParticleTypes.DAMAGE_INDICATOR,
                    player.getX(), player.getY() + 1.4, player.getZ(), 2, 0.2, 0.1, 0.2, 0.05);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.PSYCHOSIS_DISTORTION, SoundSource.PLAYERS, 0.35F, 1.15F);
        }
    }

    private static void startPsychosis(ServerPlayer player, State s) {
        s.active = false;
        s.streak = 0;
        s.neuralLoad = 0.0F;
        s.defragTicks = 0;
        s.psychosisTicks = PSYCHOSIS_TICKS;
        s.cooldown = PSYCHOSIS_TICKS + OVERHEAT_TICKS;
        s.overheatTicks = 0;
        s.davidOverload = false;
        s.inducedByHack = false;
        s.calmDecayTicks = 0;
        player.setAttached(ModAttachments.DAVID_OVERLOAD, false);
        setOverheatPenalty(player, false);

        if (hasImplant(player)) {
            setSpeedBoost(player, true);
        } else {
            setSpeedBoost(player, false);
            if (CyberdeckServer.hasCyberdeck(player)) {
                CyberdeckServer.drainAllRam(player);
                CyberdeckServer.tickPsychosisGlitch(player, s.psychosisTicks);
                if (CyberdeckServer.hasCapri(player)) {
                    CyberdeckServer.sendCapriVoice(player, CapriCue.GLITCH, true);
                }
            } else {
                player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0, false, false));
            }
        }
        sync(player, s);
    }

    private static void tickPsychosis(ServerPlayer player, State s) {
        int age = Math.max(0, PSYCHOSIS_TICKS - s.psychosisTicks);
        boolean hasSandy = !s.inducedByHack && hasImplant(player);
        boolean hasDeck = !hasSandy && CyberdeckServer.hasCyberdeck(player);

        if (!hasSandy) {
            setSpeedBoost(player, false);
            if (hasDeck) {
                CyberdeckServer.tickPsychosisGlitch(player, s.psychosisTicks);
            } else {
                tickGeneralPsychosisSymptoms(player, age);
            }
        }

        s.psychosisTicks--;
        if (s.psychosisTicks <= 0) {
            setSpeedBoost(player, false);
            if (s.inducedByHack) {
                s.inducedByHack = false;
                s.overheatTicks = 0;
                s.cooldown = Math.min(s.cooldown, 40);
                setOverheatPenalty(player, false);
            } else {
                s.overheatTicks = OVERHEAT_TICKS;
                s.cooldown = OVERHEAT_TICKS;
                setOverheatPenalty(player, true);
            }
            sync(player, s);
        } else if (s.psychosisTicks % 20 == 0) {
            sync(player, s);
        }
    }

    private static void tickGeneralPsychosisSymptoms(ServerPlayer player, int age) {
        if (age % 35 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 80, 0, false, false));
        }
        if (age % 65 == 20) {
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 24, 0, false, false));
        }
        if (age % 40 == 15) {
            if (!player.getAttachedOrCreate(ModAttachments.ARMS_IMPLANT).isEmpty()) {
                player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
            }
            if (!player.getAttachedOrCreate(ModAttachments.LEGS_IMPLANT).isEmpty() && player.onGround()) {
                var look = player.getLookAngle();
                player.setDeltaMovement(player.getDeltaMovement().add(look.x * 0.45, 0.18, look.z * 0.45));
                player.hurtMarked = true;
            }
        }
    }

    private static void overheat(ServerPlayer player, State s) {
        if (s.streak + 1 >= PSYCHOSIS_STREAK) {
            startPsychosis(player, s);
            return;
        }
        s.active = false;
        s.streak++;
        s.defragTicks = DEFRAG_WAIT;
        s.cooldown = OVERHEAT_TICKS;
        s.overheatTicks = OVERHEAT_TICKS;
        setSpeedBoost(player, false);
        setOverheatPenalty(player, true);
        sync(player, s);
    }

    /** «Компенсатор памяти» (Скелет): срезает активный кулдаун / перегрев Сандевистана на долю fraction (0.15..0.35). */
    public static boolean reduceCooldownByFraction(ServerPlayer player, float fraction) {
        State s = STATES.get(player.getUUID());
        if (s == null || fraction <= 0.0F) return false;
        boolean changed = false;
        if (s.cooldown > 1) {
            int cut = Math.max(1, Math.round(s.cooldown * fraction));
            s.cooldown = Math.max(0, s.cooldown - cut);
            changed = true;
        }
        if (s.overheatTicks > 1) {
            int cut = Math.max(1, Math.round(s.overheatTicks * fraction));
            s.overheatTicks = Math.max(0, s.overheatTicks - cut);
            if (s.overheatTicks == 0) {
                setOverheatPenalty(player, false);
            }
            changed = true;
        }
        if (changed) {
            sync(player, s);
        }
        return changed;
    }
}
