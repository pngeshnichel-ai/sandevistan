package com.smi7i.sandevistan;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceKey;
import org.jetbrains.annotations.Nullable;

/**
 * Серверный менеджер объединённого древа прокачки персонажа (44 узла: 31 классический + 19 новых с объединением дублей):
 * - Автоматическое начисление +1 очка навыков каждые 5 ванильных уровней XP, за повышение Репутации и убийство боссов;
 * - Все классические киберпанк-эффекты (Ярость Edgerunner, Сейсмический удар, Импульсный шаг, Уклонение в рывке,
 *   Сбор данных, Протокол ликвидатора, Меткий глаз, Хладнокровный расчёт, Гидравлика, Титановый каркас, Несокрушимость и др.);
 * - Все новые ванильные и гибридные эффекты (Стальной хват, Тяжёлая рука, Свинцовый желудок, Лёгкий шаг, Соколиный глаз,
 *   Акробат Air Dash, Адреналиновый выброс, Рудокоп-геолог, Бережливый инженер, Алхимик, Эрудит, Хакер протоколов, Призрак, Охотник за головами).
 */
public final class PerkManager {
    public static final int XP_LEVELS_PER_POINT = 5;
    private static final int ACROBAT_DASH_COOLDOWN_TICKS = 80; // 4 секунды
    private static final int OUT_OF_COMBAT_TICKS = 160;        // 8 секунд
    private static final int EDGERUNNER_FURY_DURATION = 120;   // 6 секунд Ярости
    private static final int DASH_SPEED_DURATION = 60;         // 3 секунды скорости после рывка
    private static final int DASH_MITIGATION_DURATION = 30;    // 1.5 секунды снижения урона после рывка

    private static final Identifier BODY_MINING_SPEED_ID = Sandevistan.id("perk_body_mining_speed");
    private static final Identifier BODY_MELEE_DMG_ID = Sandevistan.id("perk_body_melee_dmg");
    private static final Identifier BODY_MAX_HP_ID = Sandevistan.id("perk_body_max_hp");
    private static final Identifier BODY_POISE_ID = Sandevistan.id("perk_body_poise");
    private static final Identifier REFLEX_MOVE_SPEED_ID = Sandevistan.id("perk_reflex_move_speed");
    private static final Identifier REFLEX_STEP_HEIGHT_ID = Sandevistan.id("perk_reflex_step_height");
    private static final Identifier REFLEX_SAFE_FALL_ID = Sandevistan.id("perk_reflex_safe_fall");
    private static final Identifier REFLEX_DASH_SPEED_ID = Sandevistan.id("perk_reflex_dash_speed");
    private static final Identifier COOL_SNEAK_SPEED_ID = Sandevistan.id("perk_cool_sneak_speed");

    private static final Map<UUID, RuntimeState> STATES = new HashMap<>();

    private static final class RuntimeState {
        long acrobatDashCooldownUntil = 0L;
        long lastCombatTick = -10000L;
        long dashSpeedUntil = 0L;
        long dashMitigationUntil = 0L;
        int furyTicks = 0;
    }

    private PerkManager() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(PerkManager::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                sync(handler.player, PerkSyncPayload.EVENT_SYNC));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                STATES.remove(handler.player.getUUID()));

        // Убийства мобов и боссов: Репутация, +очко за боссов, Адреналиновый выброс, Охотник за головами,
        // Сбор данных (+1 RAM), Протокол ликвидатора (-3с КД PLS + Скорость II), Ярость «Киберпанк»
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source.getEntity() instanceof ServerPlayer killer && entity != killer) {
                onEntityKilled(killer, entity);
            }
        });

        // Техника -> «Рудокоп-геолог»: +30% опыта за добычу руд и 25% шанс удвоить дроп
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer sp)) return;
            if (!has(sp, PerkNode.TECH_GEOLOGIST)) return;
            if (!isOreBlock(state.getBlock())) return;

            sp.giveExperiencePoints(2);
            if (sp.getRandom().nextFloat() < 0.25F) {
                var drops = Block.getDrops(state, level, pos, blockEntity, sp, sp.getMainHandItem());
                for (ItemStack drop : drops) {
                    if (!drop.isEmpty()) {
                        level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, drop.copyWithCount(1)));
                        break;
                    }
                }
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.25, 0.25, 0.25, 0.04);
            }
        });
    }

    private static boolean isOreBlock(Block block) {
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        return path.endsWith("_ore") || block == Blocks.ANCIENT_DEBRIS;
    }

    public static PerkData get(@Nullable Player player) {
        if (player == null) return PerkData.EMPTY;
        return player.getAttachedOrCreate(ModAttachments.PERKS);
    }

    public static int rank(@Nullable Player player, PerkNode node) {
        return get(player).rankOf(node);
    }

    public static boolean has(@Nullable Player player, PerkNode node) {
        return rank(player, node) > 0;
    }

    public static void sync(ServerPlayer player, int eventKind) {
        ServerPlayNetworking.send(player, new PerkSyncPayload(get(player), eventKind));
    }

    /** Обработчик клиентских действий на вкладке «НАВЫКИ». */
    public static void onAction(ServerPlayer player, PerkActionPayload payload) {
        PerkData current = get(player);
        switch (payload.action()) {
            case PerkActionPayload.ACTION_UPGRADE -> {
                PerkNode node = PerkNode.byId(payload.nodeId());
                if (node == null || !current.canUpgrade(node)) {
                    sync(player, PerkSyncPayload.EVENT_SYNC);
                    return;
                }
                PerkData next = current.withUpgrade(node);
                player.setAttached(ModAttachments.PERKS, next);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        node.kind == PerkNode.Kind.ULTIMATE ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.EXPERIENCE_ORB_PICKUP,
                        SoundSource.PLAYERS, 0.65F, node.kind == PerkNode.Kind.ULTIMATE ? 1.15F : 1.45F);
                sync(player, PerkSyncPayload.EVENT_SYNC);
            }
            case PerkActionPayload.ACTION_CONVERT_XP -> {
                if (!player.getAbilities().instabuild && player.experienceLevel < XP_LEVELS_PER_POINT) {
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            ModSounds.QUICKHACK_FAIL, SoundSource.PLAYERS, 0.55F, 0.85F);
                    sync(player, PerkSyncPayload.EVENT_SYNC);
                    return;
                }
                if (!player.getAbilities().instabuild) {
                    player.giveExperienceLevels(-XP_LEVELS_PER_POINT);
                }
                PerkData next = current.withAddedPerkPoints(1);
                player.setAttached(ModAttachments.PERKS, next);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.60F, 1.45F);
                sync(player, PerkSyncPayload.EVENT_SYNC);
            }
            case PerkActionPayload.ACTION_RESPEC -> {
                if (current.totalSpentPoints() <= 0) {
                    sync(player, PerkSyncPayload.EVENT_SYNC);
                    return;
                }
                PerkData next = current.withRespec();
                player.setAttached(ModAttachments.PERKS, next);
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.75F, 0.90F);
                sync(player, PerkSyncPayload.EVENT_SYNC);
            }
            default -> sync(player, PerkSyncPayload.EVENT_SYNC);
        }
    }

    /** Серверная обработка воздушного рывка перка Реакции «Акробат» (КД 4с). */
    public static void onAcrobatAirDash(ServerPlayer player) {
        if (!has(player, PerkNode.REFLEX_ACROBAT) || player.onGround() || player.isPassenger()
                || player.isSpectator() || player.getAbilities().flying || ModAttachments.hasMech(player)) {
            return;
        }
        long now = player.level().getGameTime();
        RuntimeState st = STATES.computeIfAbsent(player.getUUID(), k -> new RuntimeState());
        if (now < st.acrobatDashCooldownUntil) return;
        st.acrobatDashCooldownUntil = now + ACROBAT_DASH_COOLDOWN_TICKS;
        onDashTriggered(player);

        Vec3 look = player.getLookAngle();
        Vec3 horiz = new Vec3(look.x, 0.0, look.z);
        if (horiz.lengthSqr() < 1.0E-4) horiz = look;
        horiz = horiz.normalize();

        player.setDeltaMovement(horiz.x * 0.92, 0.36, horiz.z * 0.92);
        player.hurtMarked = true;
        player.fallDistance = 0.0F;

        ServerLevel level = player.level();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BREEZE_SLIDE, SoundSource.PLAYERS, 0.75F, 1.45F);
        level.sendParticles(ParticleTypes.CLOUD,
                player.getX(), player.getY() + 0.4, player.getZ(), 10, 0.25, 0.15, 0.25, 0.06);
    }

    /** Текущий рейтинг Репутации (0..100) для требований и скидок у Рипердока. */
    public static int reputation(@Nullable Player player) {
        return get(player).reputation();
    }

    /** Требуемая Репутация для улучшения/крафта указанного тира (Ур.1-2: 0, Ур.3: 20, Ур.4: 50, Ур.5/5++: 80). */
    public static int requiredReputationForTier(CyberwareTier targetTier) {
        return switch (targetTier) {
            case TIER_1, TIER_2 -> 0;
            case TIER_3 -> 20;
            case TIER_4 -> 50;
            case TIER_5, TIER_5_PLUS, TIER_5_PLUS_PLUS -> 80;
        };
    }

    /** Скидка в компонентах за высокую Репутацию у Рипердока (50..79 -> -1, 80..100 -> -2). */
    public static int reputationUpgradeDiscount(@Nullable Player player) {
        int rep = reputation(player);
        if (rep >= 80) return 2;
        if (rep >= 50) return 1;
        return 0;
    }

    /** Начисляет рейтинг Репутации (0..100) и синхронизирует клиенту. */
    public static void addReputation(ServerPlayer player, int amount) {
        if (amount <= 0) return;
        PerkData before = get(player);
        PerkData after = before.withAddedReputation(amount);
        if (after.reputation() != before.reputation()) {
            player.setAttached(ModAttachments.PERKS, after);
            sync(player, PerkSyncPayload.EVENT_SYNC);
        }
    }

    /** Админская установка точного значения Репутации (0..100). */
    public static void setReputation(ServerPlayer player, int value) {
        PerkData after = get(player).withReputation(value);
        player.setAttached(ModAttachments.PERKS, after);
        sync(player, PerkSyncPayload.EVENT_SYNC);
    }

    /** Начисление Репутации за зачистку сундуков в структурах и запечатанных кейсов Арасаки. */
    public static void onStructureChestLooted(ServerPlayer player, ResourceKey<LootTable> tableKey) {
        String path = tableKey.identifier().getPath();
        int repGain;
        int credGain;
        if (path.contains("ancient_city") || path.contains("end_city") || path.contains("trial_chambers")) {
            repGain = 10;
            credGain = 25;
        } else if (path.contains("bastion") || path.contains("stronghold") || path.contains("mansion")
                || path.contains("outpost") || path.contains("underwater_ruin") || path.contains("buried_treasure")
                || path.contains("nether_bridge")) {
            repGain = 6;
            credGain = 15;
        } else {
            repGain = 4;
            credGain = 10;
        }
        addReputation(player, repGain);
        addStreetCred(player, credGain);
    }

    /** Начисляет очки Репутации (Street Cred). При повышении уровня выдаёт +1 очко навыков. */
    public static void addStreetCred(ServerPlayer player, int amount) {
        if (amount <= 0) return;
        PerkData before = get(player);
        int oldLvl = before.streetCredLevel();
        PerkData after = before.withAddedCred(amount);
        player.setAttached(ModAttachments.PERKS, after);
        if (after.streetCredLevel() > oldLvl) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.75F, 1.35F);
            sync(player, PerkSyncPayload.EVENT_CRED_LEVEL_UP);
        } else {
            sync(player, PerkSyncPayload.EVENT_SYNC);
        }
    }

    public static boolean hasAnyEquippedImplant(Player player) {
        for (ImplantSlot.Kind k : ImplantSlot.Kind.values()) {
            if (!CyberwareCapacity.getSlotItem(player, k).isEmpty()) return true;
        }
        return false;
    }

    public static void markCombat(ServerPlayer player) {
        STATES.computeIfAbsent(player.getUUID(), k -> new RuntimeState()).lastCombatTick = player.level().getGameTime();
    }

    public static boolean isOutOfCombat(ServerPlayer player) {
        RuntimeState st = STATES.get(player.getUUID());
        if (st == null) return true;
        return player.level().getGameTime() - st.lastCombatTick >= OUT_OF_COMBAT_TICKS;
    }

    /** Вызывается при рывке ногами, Lunge Клинков Богомола или воздушном рывке «Акробат». */
    public static void onDashTriggered(ServerPlayer player) {
        markCombat(player);
        long now = player.level().getGameTime();
        RuntimeState st = STATES.computeIfAbsent(player.getUUID(), k -> new RuntimeState());
        if (has(player, PerkNode.REFLEX_DASH_SPEED)) {
            st.dashSpeedUntil = Math.max(st.dashSpeedUntil, now + DASH_SPEED_DURATION);
        }
        if (has(player, PerkNode.REFLEX_DASH_MITIGATION)) {
            st.dashMitigationUntil = Math.max(st.dashMitigationUntil, now + DASH_MITIGATION_DURATION);
        }
        if (hasAnyEquippedImplant(player)) {
            addStreetCred(player, 2);
        }
    }

    private static void onEntityKilled(ServerPlayer killer, LivingEntity victim) {
        markCombat(killer);

        // 1. Убийство мобов Cyberpunk 2077 (точные награды Репутации), враждебных мобов, элиты и боссов
        if (victim instanceof com.smi7i.sandevistan.mob.CyberpsychoEntity) {
            PerkData next = get(killer).withAddedPerkPoints(1).withAddedReputation(15);
            killer.setAttached(ModAttachments.PERKS, next);
            killer.level().playSound(null, killer.getX(), killer.getY(), killer.getZ(),
                    SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.85F, 1.35F);
            sync(killer, PerkSyncPayload.EVENT_CRED_LEVEL_UP);
            addStreetCred(killer, 45);
        } else if (victim instanceof com.smi7i.sandevistan.mob.ArasakaOperativeEntity) {
            addReputation(killer, 5);
            addStreetCred(killer, 25);
        } else if (victim instanceof com.smi7i.sandevistan.mob.MaelstromGangerEntity) {
            addReputation(killer, 2);
            addStreetCred(killer, 15);
        } else if (victim.getMaxHealth() >= 80.0F) {
            PerkData next = get(killer).withAddedPerkPoints(1).withAddedReputation(15);
            killer.setAttached(ModAttachments.PERKS, next);
            killer.level().playSound(null, killer.getX(), killer.getY(), killer.getZ(),
                    SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.85F, 1.35F);
            sync(killer, PerkSyncPayload.EVENT_CRED_LEVEL_UP);
        } else if (victim instanceof Enemy) {
            int repGain = computeMobReputation(victim);
            addReputation(killer, repGain);
            if (hasAnyEquippedImplant(killer) || victim instanceof Raider || victim.getMaxHealth() >= 30.0F) {
                addStreetCred(killer, victim instanceof Raider || victim.getMaxHealth() >= 30.0F ? 22 : 15);
            }
        } else if (hasAnyEquippedImplant(killer) && victim.getMaxHealth() >= 20.0F) {
            addStreetCred(killer, 8);
        }

        // 2. РЕАКЦИЯ -> «Адреналиновый выброс»: Скорость II + Спешка I на 5с и -15% КД Сандевистана
        if (has(killer, PerkNode.REFLEX_ADRENALINE_RUSH)) {
            killer.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 1, false, true));
            killer.addEffect(new MobEffectInstance(MobEffects.HASTE, 100, 0, false, true));
            SandevistanManager.reduceCooldownPct(killer, 0.15F);
        }

        // 3. ХЛАДНОКРОВИЕ -> «Охотник за головами»: повышенный шанс редких голов с мобов
        if (has(killer, PerkNode.COOL_BOUNTY_HUNTER) && victim instanceof Enemy) {
            if (killer.getRandom().nextFloat() < 0.08F) {
                ItemStack head = headDropFor(victim);
                if (!head.isEmpty()) {
                    killer.level().addFreshEntity(new ItemEntity(killer.level(),
                            victim.getX(), victim.getY() + 0.5, victim.getZ(), head));
                }
            }
        }

        // 4. ИНТЕЛЛЕКТ -> «Сбор данных» (восстановлен): убийство взломанного врага возвращает +1 RAM
        if (has(killer, PerkNode.INT_RAM_SIPHON) && CyberdeckServer.isEntityHacked(victim)) {
            CyberdeckServer.restoreRam(killer, 1.0F);
            killer.level().sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.6, victim.getZ(),
                    8, 0.25, 0.25, 0.25, 0.08);
        }

        // 5. ХЛАДНОКРОВИЕ -> «Протокол ликвидатора» (восстановлен): Скорость II на 4с и -3с КД PLS
        if (has(killer, PerkNode.COOL_ASSASSIN_PROTOCOL)) {
            killer.addEffect(new MobEffectInstance(MobEffects.SPEED, 80, 1, false, true));
            PlsServer.reduceCooldown(killer, 60);
        }

        // 6. ТЕХНИКА -> «Киберпанк» (восстановлен): 25% шанс при убийстве войти в Ярость на 6с (+25% крит)
        if (has(killer, PerkNode.TECH_EDGERUNNER) && killer.getRandom().nextFloat() < 0.25F) {
            RuntimeState st = STATES.computeIfAbsent(killer.getUUID(), k -> new RuntimeState());
            st.furyTicks = EDGERUNNER_FURY_DURATION;
            killer.setAttached(ModAttachments.EDGERUNNER_FURY_TICKS, st.furyTicks);
            killer.level().playSound(null, killer.getX(), killer.getY(), killer.getZ(),
                    ModSounds.PSYCHOSIS_START, SoundSource.PLAYERS, 0.45F, 1.45F);
            sync(killer, PerkSyncPayload.EVENT_EDGERUNNER_FURY);
        }
    }

    private static int computeMobReputation(LivingEntity victim) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).getPath();
        if (id.equals("ravager") || id.equals("evoker") || id.equals("piglin_brute") || id.equals("elder_guardian")) {
            return 5;
        }
        if (victim instanceof Raider || victim.getMaxHealth() >= 30.0F
                || id.equals("enderman") || id.equals("blaze") || id.equals("wither_skeleton")
                || id.equals("guardian") || id.equals("breeze") || id.equals("shulker")) {
            return 3;
        }
        return 1;
    }

    private static ItemStack headDropFor(LivingEntity victim) {
        String type = victim.getType().toString();
        if (type.contains("creeper")) return new ItemStack(Items.CREEPER_HEAD);
        if (type.contains("wither_skeleton")) return new ItemStack(Items.WITHER_SKELETON_SKULL);
        if (type.contains("skeleton")) return new ItemStack(Items.SKELETON_SKULL);
        if (type.contains("zombie")) return new ItemStack(Items.ZOMBIE_HEAD);
        if (type.contains("piglin")) return new ItemStack(Items.PIGLIN_HEAD);
        return ItemStack.EMPTY;
    }

    // ================= Хелперы эффектов всех 5 характеристик (Старые + Новые) =================

    /** СИЛА -> «Стальной хват»: -25% расхода голода при беге/прыжках. */
    public static float hungerExhaustionMult(@Nullable Player player) {
        return has(player, PerkNode.BODY_IRON_GRIP) ? 0.75F : 1.0F;
    }

    /** СИЛА -> «Тяжёлая рука»: крит в прыжке оглушает цель (Замедление IV на 1с); +25% урон топорами. */
    public static boolean hasHeavyHand(@Nullable Player player) {
        return has(player, PerkNode.BODY_HEAVY_HAND);
    }

    /** СИЛА -> «Свинцовый желудок»: +25% к сытости/насыщению от еды и -30% урона от яда/падения. */
    public static boolean hasLeadStomach(@Nullable Player player) {
        return has(player, PerkNode.BODY_LEAD_STOMACH);
    }

    /** СИЛА -> «Закалённый корпус» (объединён): +8 HP и -85% урона от собственных взрывов (рокет-джамп PLS). */
    public static boolean hasHardenedFrame(@Nullable Player player) {
        return has(player, PerkNode.BODY_HARDENED_FRAME);
    }

    /** СИЛА -> «Титановый каркас» (восстановлен): +15% / +25% к броне от имплантов Кожи. */
    public static double skinArmorMultiplier(@Nullable Player player) {
        int r = rank(player, PerkNode.BODY_TITANIUM);
        return r >= 2 ? 1.25 : (r == 1 ? 1.15 : 1.0);
    }

    /** СИЛА -> «Гидравлика» + ТЕХНИКА -> «Быстрый конденсатор»: скорость заряда Рук Гориллы. */
    public static float gorillaChargeSpeedMult(@Nullable Player player) {
        float mult = 1.0F + 0.15F * rank(player, PerkNode.BODY_HYDRAULICS);
        if (has(player, PerkNode.TECH_FAST_CAPACITOR)) {
            mult += 0.35F;
        }
        return mult;
    }

    /** СИЛА -> «Сокрушительный импульс» (восстановлен) + «Тяжёлая рука»: отбрасывание Руками Гориллы. */
    public static float gorillaKnockbackMult(@Nullable Player player) {
        float mult = 1.0F;
        if (has(player, PerkNode.BODY_KNOCKBACK)) mult += 0.20F;
        if (hasHeavyHand(player)) mult += 0.15F;
        return mult;
    }

    /** СИЛА -> «Сейсмический удар» (восстановлен): Power Slam в падении подбрасывает и оглушает врагов в радиусе 5 блоков. */
    public static void triggerSeismicShockwave(ServerPlayer player, ServerLevel level, Vec3 center) {
        if (!has(player, PerkNode.BODY_SEISMIC_SLAM)) return;
        double radius = 5.0;
        AABB box = new AABB(center.x - radius, center.y - 2.0, center.z - radius,
                center.x + radius, center.y + 3.0, center.z + radius);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !e.isSpectator() && !player.isAlliedTo(e));
        for (LivingEntity e : targets) {
            if (e.distanceToSqr(center) > radius * radius) continue;
            Vec3 away = e.position().subtract(center);
            Vec3 horiz = new Vec3(away.x, 0.0, away.z);
            if (horiz.lengthSqr() > 1.0E-4) horiz = horiz.normalize();
            e.setDeltaMovement(e.getDeltaMovement().add(horiz.x * 0.55, 0.62, horiz.z * 0.55));
            e.hurtMarked = true;
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 2, false, true));
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1, false, true));
        }
        level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.2, center.z, 3, 0.8, 0.2, 0.8, 0.0);
        level.sendParticles(ParticleTypes.CLOUD, center.x, center.y + 0.2, center.z, 22, 1.8, 0.25, 1.8, 0.08);
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.85F, 0.72F);
    }

    /** РЕАКЦИЯ -> «Соколиный глаз»: +30% скорость натяжения лука/арбалета и ускорение стрел. */
    public static boolean hasHawkeye(@Nullable Player player) {
        return has(player, PerkNode.REFLEX_HAWKEYE);
    }

    /** РЕАКЦИЯ -> «Акробат»: отмена урона от падения при зажатом Shift. */
    public static boolean hasAcrobatFallNegate(@Nullable Player player) {
        return has(player, PerkNode.REFLEX_ACROBAT);
    }

    /** РЕАКЦИЯ -> «Кошачья грация» (2 ранга): -40% / -75% урона от падения. */
    public static float catGraceFallDamageMult(@Nullable Player player) {
        int r = rank(player, PerkNode.REFLEX_CAT_GRACE);
        return r >= 2 ? 0.25F : (r == 1 ? 0.60F : 1.0F);
    }

    /** РЕАКЦИЯ -> «Кошачья грация» (ранг 2/2): полная отмена урона от падения при зажатом Shift. */
    public static boolean hasCatGraceShiftNegate(@Nullable Player player) {
        return rank(player, PerkNode.REFLEX_CAT_GRACE) >= 2;
    }

    /** Синергия «Кошачьей грации» с «Укреплёнными лодыжками»: -20% / -40% времени зарядки (20 -> 16 / 12 тиков). */
    public static int fortifiedAnklesChargeTicks(@Nullable Player player) {
        int r = rank(player, PerkNode.REFLEX_CAT_GRACE);
        return r >= 2 ? 12 : (r == 1 ? 16 : 20);
    }

    /** Синергия «Кошачьей грации» с «Укреплёнными лодыжками»: -25% / -50% перегрузки/выносливости при высоком прыжке. */
    public static float catGraceAnklesRiskMult(@Nullable Player player) {
        int r = rank(player, PerkNode.REFLEX_CAT_GRACE);
        return r >= 2 ? 0.50F : (r == 1 ? 0.75F : 1.0F);
    }

    /** РЕАКЦИЯ -> «Путь самурая» (восстановлен): +10% / +20% шанс крита клинками. */
    public static float bladeCritChance(@Nullable Player player) {
        return 0.10F * rank(player, PerkNode.REFLEX_SAMURAI);
    }

    /** РЕАКЦИЯ -> «Путь самурая» (восстановлен): +1с / +2с длительность обычного Сандевистана. */
    public static int extraSandevistanTicks(@Nullable Player player) {
        return 20 * rank(player, PerkNode.REFLEX_SAMURAI);
    }

    /** РЕАКЦИЯ -> «Уклонение в рывке» (восстановлен): -35% входящего урона на 1.5с после рывка. */
    public static boolean isDashMitigationActive(ServerPlayer player) {
        RuntimeState st = STATES.get(player.getUUID());
        return st != null && player.level().getGameTime() < st.dashMitigationUntil;
    }

    /** ТЕХНИКА -> «Рудокоп-геолог»: +30% опыта за руду. */
    public static float oreXpMultiplier(@Nullable Player player) {
        return has(player, PerkNode.TECH_GEOLOGIST) ? 1.30F : 1.0F;
    }

    /** ТЕХНИКА -> «Бережливый инженер»: -35% стоимости уровней на наковальне и -20% расхода прочности. */
    public static float anvilCostMultiplier(@Nullable Player player) {
        return has(player, PerkNode.TECH_THRIFTY_ENGINEER) ? 0.65F : 1.0F;
    }

    public static boolean hasToolDurabilitySave(@Nullable Player player) {
        return has(player, PerkNode.TECH_THRIFTY_ENGINEER);
    }

    /** ТЕХНИКА -> «Пиромания» (объединён): +25% к урону и радиусу всех взрывов (TNT и PLS). */
    public static float explosionPowerMult(@Nullable Player player) {
        return has(player, PerkNode.TECH_PYROMANIA) ? 1.25F : 1.0F;
    }

    /** ТЕХНИКА -> «Пиромания» (+1) + «Двойной заряд» (+1): до 3 ракет в кассете PLS. */
    public static int plsMaxCharges(@Nullable Player player) {
        int charges = 1;
        if (has(player, PerkNode.TECH_PYROMANIA)) charges++;
        if (has(player, PerkNode.TECH_DOUBLE_CHARGE)) charges++;
        return charges;
    }

    /** ТЕХНИКА -> «Нейроадаптация» (+10/+20) + «Киберпанк» (+20): расширение лимита нагрузки. */
    public static int extraCapacityLimit(@Nullable Player player) {
        int extra = 10 * rank(player, PerkNode.TECH_NEURAL_ADAPT);
        if (has(player, PerkNode.TECH_EDGERUNNER)) {
            extra += 20;
        }
        return extra;
    }

    /** ТЕХНИКА -> «Нейроадаптация» (2 ранга): -10% / -20% к КД всех имплантов. */
    public static float implantCooldownMult(@Nullable Player player) {
        int r = rank(player, PerkNode.TECH_NEURAL_ADAPT);
        return r >= 2 ? 0.80F : (r == 1 ? 0.90F : 1.0F);
    }

    /** КД PLS: «Нейроадаптация» + «Пиромания» (-20% КД PLS). */
    public static float plsCooldownMult(@Nullable Player player) {
        float mult = implantCooldownMult(player);
        if (has(player, PerkNode.TECH_PYROMANIA)) mult *= 0.80F;
        return mult;
    }

    /** КД рывков ног и Lunge: «Нейроадаптация» + «Синаптический ускоритель» (-10% / -20%). */
    public static float dashAndLungeCooldownMult(@Nullable Player player) {
        float mult = implantCooldownMult(player);
        int syn = rank(player, PerkNode.REFLEX_SYNAPTIC);
        if (syn > 0) mult *= (1.0F - 0.10F * syn);
        return mult;
    }

    /** КД рывка «Связок Лироя»: базовый множитель + синергия «Кошачьей грации» (-12% / -25%). */
    public static float leeroyDashCooldownMult(@Nullable Player player) {
        float mult = dashAndLungeCooldownMult(player);
        int cat = rank(player, PerkNode.REFLEX_CAT_GRACE);
        if (cat >= 2) {
            mult *= 0.75F;
        } else if (cat == 1) {
            mult *= 0.88F;
        }
        return mult;
    }

    /** ТЕХНИКА -> «Быстрый конденсатор» (восстановлен): 2× быстрее зарядка усиленного выстрела PLS. */
    public static boolean hasFastCapacitor(@Nullable Player player) {
        return has(player, PerkNode.TECH_FAST_CAPACITOR);
    }

    /** ТЕХНИКА -> «Подкожная интеграция» (восстановлен): -20% нагрузка имплантов Кожи. */
    public static float skinWeightMultiplier(@Nullable Player player) {
        return has(player, PerkNode.TECH_SKIN_WEIGHT) ? 0.80F : 1.0F;
    }

    /** ТЕХНИКА -> «Калибровка приводов» (восстановлен): -15% нагрузка имплантов Рук. */
    public static float armsWeightMultiplier(@Nullable Player player) {
        return has(player, PerkNode.TECH_ARMS_WEIGHT) ? 0.85F : 1.0F;
    }

    /** ТЕХНИКА -> «Медблок» (+25%/+50%) + ИНТЕЛЛЕКТ -> «Алхимик» (+40%): длительность Иммуноблокатора. */
    public static float immunoblockerDurationMult(@Nullable Player player) {
        float mult = 1.0F + 0.25F * rank(player, PerkNode.TECH_MEDBLOCK);
        if (hasAlchemist(player)) mult *= 1.40F;
        return mult;
    }

    /** ТЕХНИКА -> «Медблок» (восстановлен): лечение 2 / 4 HP при инъекции Иммуноблокатора. */
    public static float immunoblockerHealAmount(@Nullable Player player) {
        return 2.0F * rank(player, PerkNode.TECH_MEDBLOCK);
    }

    /** ТЕХНИКА -> «Киберпанк» (восстановлен): активна ли Ярость (+25% шанс крита). */
    public static boolean isEdgerunnerFuryActive(@Nullable Player player) {
        if (player == null) return false;
        return player.getAttachedOrCreate(ModAttachments.EDGERUNNER_FURY_TICKS) > 0;
    }

    /** ИНТЕЛЛЕКТ -> «Алхимик Найт-Сити»: +40% длительность зелий и 25% шанс не потратить зелье. */
    public static boolean hasAlchemist(@Nullable Player player) {
        return has(player, PerkNode.INT_ALCHEMIST);
    }

    /** ИНТЕЛЛЕКТ -> «Эрудит»: +30% опыта из всех источников и скидка на столе зачарований. */
    public static float globalXpMultiplier(@Nullable Player player) {
        return has(player, PerkNode.INT_ERUDITE) ? 1.30F : 1.0F;
    }

    public static boolean hasErudite(@Nullable Player player) {
        return has(player, PerkNode.INT_ERUDITE);
    }

    /** ИНТЕЛЛЕКТ -> «Хакер протоколов»: +3 RAM за взлом механизма Капри и +50% длительность сканера. */
    public static boolean hasProtocolHacker(@Nullable Player player) {
        return has(player, PerkNode.INT_PROTOCOL_HACKER);
    }

    public static float kiroshiDurationMult(@Nullable Player player) {
        return hasProtocolHacker(player) ? 1.50F : 1.0F;
    }

    /** ИНТЕЛЛЕКТ -> «Буфер памяти» (+1/+2) + «Разгон нейросети» (+6): макс. RAM. */
    public static int extraMaxRam(@Nullable Player player) {
        int extra = rank(player, PerkNode.INT_BUFFER);
        if (has(player, PerkNode.INT_NEURAL_OVERCLOCK)) extra += 6;
        return extra;
    }

    /** ИНТЕЛЛЕКТ -> «Буфер памяти» (+10%/+20%) + «Разгон нейросети» (+35%): реген RAM. */
    public static float ramRegenMultiplier(@Nullable Player player) {
        float mult = 1.0F + 0.10F * rank(player, PerkNode.INT_BUFFER);
        if (has(player, PerkNode.INT_NEURAL_OVERCLOCK)) mult += 0.35F;
        return mult;
    }

    /** ИНТЕЛЛЕКТ -> «Разгон нейросети»: +25% урон скриптов. */
    public static float quickhackDamageMult(@Nullable Player player) {
        return has(player, PerkNode.INT_NEURAL_OVERCLOCK) ? 1.25F : 1.0F;
    }

    /** ИНТЕЛЛЕКТ -> «Быстрая загрузка» (-40%) + «Нейроадаптация»: задержка между скриптами. */
    public static float quickhackCooldownMult(@Nullable Player player) {
        float mult = implantCooldownMult(player);
        if (has(player, PerkNode.INT_FAST_UPLOAD)) mult *= 0.60F;
        return mult;
    }

    /** ИНТЕЛЛЕКТ -> «Вирусный код» (+1) + «Разгон нейросети» (+1): доп. цели «Заражения». */
    public static int extraContagionSpreads(@Nullable Player player) {
        int extra = 0;
        if (has(player, PerkNode.INT_VIRAL_CODE)) extra++;
        if (has(player, PerkNode.INT_NEURAL_OVERCLOCK)) extra++;
        return extra;
    }

    /** ИНТЕЛЛЕКТ -> «Вирусный код» (+15%/+25%) + «Разгон нейросети» (+25%): урон «Замыкания». */
    public static float shortCircuitDamageMult(@Nullable Player player) {
        int viral = rank(player, PerkNode.INT_VIRAL_CODE);
        float mult = viral >= 2 ? 1.25F : (viral == 1 ? 1.15F : 1.0F);
        return mult * quickhackDamageMult(player);
    }

    /** ХЛАДНОКРОВИЕ -> «Призрак»: обнаружение мобами -50% и ×2.0 урон из скрытности. */
    public static float mobDetectionMultiplier(@Nullable Player player) {
        return has(player, PerkNode.COOL_GHOST) ? 0.50F : 1.0F;
    }

    /** ХЛАДНОКРОВИЕ -> «Охотник за головами»: встроенный бонус Добычи +1. */
    public static boolean hasBountyHunter(@Nullable Player player) {
        return has(player, PerkNode.COOL_BOUNTY_HUNTER);
    }

    /** ХЛАДНОКРОВИЕ -> «Холодный расчёт» (объединён с «Мастер стихий»): +50% длительность дебаффов, +20% шанс и -25% психоза. */
    public static float statusDurationMult(@Nullable Player player) {
        return has(player, PerkNode.COOL_COLD_CALCULATION) ? 1.50F : 1.0F;
    }

    public static float extraStatusChance(@Nullable Player player) {
        return has(player, PerkNode.COOL_COLD_CALCULATION) ? 0.20F : 0.0F;
    }

    public static float psychosisBuildupMult(@Nullable Player player) {
        return has(player, PerkNode.COOL_COLD_CALCULATION) ? 0.75F : 1.0F;
    }

    /** ХЛАДНОКРОВИЕ -> «Синхронизация баллистики» (восстановлен): ракеты PLS летят с полной скоростью в Сандевистане. */
    public static boolean hasBallisticSync(@Nullable Player player) {
        return has(player, PerkNode.COOL_BALLISTIC_SYNC);
    }

    /** ХЛАДНОКРОВИЕ -> «Хладнокровный расчёт» (+8%/+16%) + Ярость «Киберпанк» (+25%): общий шанс крита. */
    public static float globalCritChance(@Nullable Player player) {
        float chance = 0.08F * rank(player, PerkNode.COOL_COLD_BLOOD);
        if (isEdgerunnerFuryActive(player)) chance += 0.25F;
        return chance;
    }

    /** ХЛАДНОКРОВИЕ -> «Меткий глаз» (восстановлен): множитель крита 1.45 -> 1.60 / 1.75. */
    public static float critDamageMultiplier(@Nullable Player player) {
        return 1.45F + 0.15F * rank(player, PerkNode.COOL_DEADEYE);
    }

    /** Модифицирует урон ближнего боя: «Тяжёлая рука», «Призрак», «Хладнокровный расчёт», «Меткий глаз», Ярость «Киберпанк». */
    public static float modifyMeleeCritDamage(ServerPlayer attacker, LivingEntity victim, float amount) {
        if (amount <= 0.0F || attacker == victim) return amount;
        markCombat(attacker);

        // Сила -> «Тяжёлая рука»: +25% к урону топорами и оглушение (Замедление IV на 1с) при крите в прыжке
        if (hasHeavyHand(attacker)) {
            if (attacker.getMainHandItem().getItem() instanceof AxeItem) {
                amount *= 1.25F;
            }
            if (attacker.fallDistance > 0.0F && !attacker.onGround() && !attacker.isInWater()) {
                victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 3, false, true));
                attacker.level().sendParticles(ParticleTypes.CRIT,
                        victim.getX(), victim.getY() + victim.getBbHeight() * 0.6, victim.getZ(),
                        10, 0.25, 0.25, 0.25, 0.12);
            }
        }

        // Хладнокровие -> «Призрак»: атака из скрытности (Shift) наносит x2.0 урона
        if (has(attacker, PerkNode.COOL_GHOST) && attacker.isCrouching()) {
            amount *= 2.0F;
            attacker.level().playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                    SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.70F, 1.45F);
        }

        // Хладнокровие -> «Хладнокровный расчёт» + Ярость «Киберпанк» + «Меткий глаз»
        float critChance = globalCritChance(attacker);
        if (critChance > 0.0F && attacker.getRandom().nextFloat() < critChance) {
            amount *= critDamageMultiplier(attacker);
            attacker.level().sendParticles(ParticleTypes.CRIT,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.65, victim.getZ(),
                    8, 0.25, 0.25, 0.25, 0.12);
        }

        return amount;
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            // Автоматическое начисление +1 очка навыков за каждые 5 ванильных уровней опыта
            PerkData data = get(player);
            int curMilestone = (player.experienceLevel / XP_LEVELS_PER_POINT) * XP_LEVELS_PER_POINT;
            if (curMilestone > data.xpMilestone()) {
                int gained = (curMilestone - data.xpMilestone()) / XP_LEVELS_PER_POINT;
                if (gained > 0) {
                    player.setAttached(ModAttachments.PERKS, data.withXpMilestone(curMilestone, gained));
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.70F, 1.35F);
                    sync(player, PerkSyncPayload.EVENT_CRED_LEVEL_UP);
                }
            }

            // Тик Ярости «Киберпанк» (Edgerunner Fury)
            RuntimeState st = STATES.get(player.getUUID());
            if (st != null && st.furyTicks > 0) {
                st.furyTicks--;
                if (st.furyTicks == 0 || st.furyTicks % 5 == 0) {
                    player.setAttached(ModAttachments.EDGERUNNER_FURY_TICKS, st.furyTicks);
                }
            }

            boolean inMech = ModAttachments.hasMech(player);
            long now = player.level().getGameTime();

            // 1. Сила -> «Стальной хват»: +20% к скорости копания
            setAttr(player.getAttribute(Attributes.BLOCK_BREAK_SPEED), BODY_MINING_SPEED_ID, 0.20,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE, !inMech && has(player, PerkNode.BODY_IRON_GRIP));

            // 2. Сила -> «Тяжёлая рука»: +25% к урону в ближнем бою
            setAttr(player.getAttribute(Attributes.ATTACK_DAMAGE), BODY_MELEE_DMG_ID, 0.25,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE, !inMech && hasHeavyHand(player));

            // 3. Сила -> суммарный бонус макс. HP: «Гидравлика» (+2/+4) + «Титановый каркас» (+2/+4) + «Закалённый корпус» (+8)
            double extraHp = 2.0 * rank(player, PerkNode.BODY_HYDRAULICS)
                    + 2.0 * rank(player, PerkNode.BODY_TITANIUM)
                    + (hasHardenedFrame(player) ? 8.0 : 0.0);
            setAttr(player.getAttribute(Attributes.MAX_HEALTH), BODY_MAX_HP_ID, extraHp,
                    AttributeModifier.Operation.ADD_VALUE, !inMech && extraHp > 0.0);

            // 4. Сила -> «Несокрушимость» (восстановлен): +20% постоянное сопротивление отбрасыванию
            setAttr(player.getAttribute(Attributes.KNOCKBACK_RESISTANCE), BODY_POISE_ID, 0.20,
                    AttributeModifier.Operation.ADD_VALUE, !inMech && has(player, PerkNode.BODY_POISE));

            // 5. Реакция -> «Лёгкий шаг»: +15% скорости и автоподъём на 1 блок при беге
            boolean lightStep = !inMech && has(player, PerkNode.REFLEX_LIGHT_STEP);
            setAttr(player.getAttribute(Attributes.MOVEMENT_SPEED), REFLEX_MOVE_SPEED_ID, 0.15,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE, lightStep);
            setAttr(player.getAttribute(Attributes.STEP_HEIGHT), REFLEX_STEP_HEIGHT_ID, 0.50,
                    AttributeModifier.Operation.ADD_VALUE, lightStep && player.isSprinting());

            // 5b. Реакция -> «Кошачья грация» (2 ранга): +3 / +6 блоков безопасной высоты падения
            int catGraceRank = rank(player, PerkNode.REFLEX_CAT_GRACE);
            setAttr(player.getAttribute(Attributes.SAFE_FALL_DISTANCE), REFLEX_SAFE_FALL_ID, 3.0 * catGraceRank,
                    AttributeModifier.Operation.ADD_VALUE, !inMech && catGraceRank > 0);

            // 6. Реакция -> «Импульсный шаг» (восстановлен): +15% скорости на 3с после рывка
            boolean dashSpeed = !inMech && st != null && now < st.dashSpeedUntil;
            setAttr(player.getAttribute(Attributes.MOVEMENT_SPEED), REFLEX_DASH_SPEED_ID, 0.15,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE, dashSpeed);

            // 7. Хладнокровие -> «Призрак»: скорость в приседе равна обычной (1.0)
            boolean ghost = !inMech && has(player, PerkNode.COOL_GHOST);
            setAttr(player.getAttribute(Attributes.SNEAKING_SPEED), COOL_SNEAK_SPEED_ID, 0.70,
                    AttributeModifier.Operation.ADD_VALUE, ghost);
        }
    }

    private static void setAttr(@Nullable AttributeInstance attr, Identifier id, double amount,
                                AttributeModifier.Operation op, boolean on) {
        if (attr == null) return;
        AttributeModifier existing = attr.getModifier(id);
        if (on) {
            if (existing == null || Math.abs(existing.amount() - amount) > 1.0E-4 || existing.operation() != op) {
                if (existing != null) attr.removeModifier(id);
                attr.addTransientModifier(new AttributeModifier(id, amount, op));
            }
        } else if (existing != null) {
            attr.removeModifier(id);
        }
    }
}
