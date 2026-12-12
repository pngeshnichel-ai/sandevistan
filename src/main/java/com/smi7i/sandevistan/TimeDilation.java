package com.smi7i.sandevistan;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Зона Сандевистана (радиус ZONE_RADIUS = 30 блоков):
 * - Мобы, снаряды, TNT и предметы живут в SLOWDOWN раз медленнее (1 шаг раз в 20 тиков через TickRateManagerMixin).
 * - Другие игроки в зоне НЕ замораживаются намертво, а получают сильное плавное замедление (0.15x–0.25x
 *   в зависимости от тира Сандевистана) через синхронизированные атрибуты скорости, атаки, гравитации и FreezePayload.
 * - Если второй игрок в радиусе сам активировал свой Сандевистан, замедления взаимно компенсируются (1.0x).
 */
public final class TimeDilation {
    /** Во сколько раз замедляется мир в зоне (мобы и снаряды). */
    public static final int SLOWDOWN = 20;
    /** Радиус зоны в блоках. */
    public static final double ZONE_RADIUS = 30.0;

    private static final Identifier SLOW_MOVE_ID = Sandevistan.id("sandevistan_victim_move");
    private static final Identifier SLOW_ATK_ID = Sandevistan.id("sandevistan_victim_attack_speed");
    private static final Identifier SLOW_MINE_ID = Sandevistan.id("sandevistan_victim_mine");
    private static final Identifier SLOW_GRAVITY_ID = Sandevistan.id("sandevistan_victim_gravity");
    private static final Identifier SLOW_JUMP_ID = Sandevistan.id("sandevistan_victim_jump");

    /** Клиентская проверка (заполняет клиент): заморожена ли сущность прямо сейчас. */
    public static Predicate<Entity> clientFrozen = e -> false;
    /** Клиентская проверка: в зоне ли сущность (без учёта шага). */
    public static Predicate<Entity> clientInZone = e -> false;

    private static final List<ServerPlayer> USERS = new ArrayList<>();
    private static final Map<UUID, Float> PLAYER_TIME_SCALES = new HashMap<>();
    private static List<Integer> lastActive = List.of(), lastPsychosis = List.of();
    private static long counter;
    private static boolean stepTick = true;

    private TimeDilation() {}

    public static void init() {
        // В замедленной зоне неуязвимость моба после удара растянулась бы в 20 раз —
        // сбрасываем её, чтобы каждый удар игрока проходил (но для игроков сохраняем честный PvP-ритм).
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof Player) && source.getEntity() instanceof Player && inServerZone(entity)) {
                if (entity instanceof com.smi7i.sandevistan.mob.AdamSmasherEntity smasher
                        && (smasher.isCounterSandevistanActive() || smasher.isBreakdownActive() || isWithinCounterSandyRange(smasher))) {
                    return true;
                }
                entity.invulnerableTime = 0;
            }
            return true;
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            sender.sendPacket(new ActiveUsersPayload(lastActive, lastPsychosis));
            sender.sendPacket(new FreezePayload(1.0F));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            PLAYER_TIME_SCALES.remove(handler.player.getUUID());
            applyPlayerTimeScaleAttributes(handler.player, 1.0F);
        });
    }

    /**
     * Вызывается каждый тик сервера со списком игроков, у которых работает Сандевистан (и с приступом).
     */
    public static void tick(MinecraftServer server, List<ServerPlayer> active, List<ServerPlayer> psychosis) {
        USERS.clear();
        // Приступ киберпсихоза зону НЕ создаёт: мир вокруг идёт обычно.
        for (ServerPlayer p : active) if (!psychosis.contains(p)) USERS.add(p);
        counter++;
        stepTick = USERS.isEmpty() || counter % SLOWDOWN == 0;

        updateSlowedPlayers(server);

        List<Integer> activeIds = active.stream().map(Entity::getId).toList();
        List<Integer> psychosisIds = psychosis.stream().map(Entity::getId).toList();
        if (!activeIds.equals(lastActive) || !psychosisIds.equals(lastPsychosis)) {
            lastActive = activeIds;
            lastPsychosis = psychosisIds;
            ActiveUsersPayload payload = new ActiveUsersPayload(activeIds, psychosisIds);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                ServerPlayNetworking.send(p, payload);
            }
        }
    }

    /** Коэффициент замедления времени (0.15x–0.25x) для жертв в зоне в зависимости от тира Сандевистана. */
    private static float timeScaleForUser(ServerPlayer user) {
        ItemStack implant = user.getAttachedOrCreate(ModAttachments.IMPLANT);
        if (implant.is(ModItems.SANDEVISTAN_DAVID)) {
            return 0.15F;
        }
        CyberwareTier tier = CyberwareUpgradeHelper.getTier(implant);
        return switch (tier) {
            case TIER_1, TIER_2 -> 0.25F;
            case TIER_3, TIER_4 -> 0.20F;
            case TIER_5, TIER_5_PLUS, TIER_5_PLUS_PLUS -> 0.15F;
        };
    }

    /**
     * Обновляет плавное замедление для других игроков в радиусе 30 блоков от активного Сандевистана:
     * - Если у самого игрока тоже включён Сандевистан (USERS.contains(p)) — замедления взаимно компенсируются (1.0F)!
     * - Иначе применяется сильное замедление (0.15x–0.25x) через синхронизированные атрибуты и FreezePayload.
     */
    private static void updateSlowedPlayers(MinecraftServer server) {
        double r2 = ZONE_RADIUS * ZONE_RADIUS;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            float targetScale = 1.0F;
            if (!USERS.contains(p) && !p.isSpectator()) {
                for (ServerPlayer user : USERS) {
                    if (user != p && user.level() == p.level() && user.distanceToSqr(p) <= r2) {
                        targetScale = Math.min(targetScale, timeScaleForUser(user));
                    }
                }
            }

            applyPlayerTimeScaleAttributes(p, targetScale);

            float prev = PLAYER_TIME_SCALES.getOrDefault(p.getUUID(), 1.0F);
            if (Math.abs(prev - targetScale) > 0.005F) {
                if (targetScale >= 0.995F) {
                    PLAYER_TIME_SCALES.remove(p.getUUID());
                } else {
                    PLAYER_TIME_SCALES.put(p.getUUID(), targetScale);
                }
                ServerPlayNetworking.send(p, new FreezePayload(targetScale));
            }
        }
        PLAYER_TIME_SCALES.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
    }

    /** Применяет/снимает синхронизированные атрибуты замедления времени (без rubberbanding на клиенте). */
    private static void applyPlayerTimeScaleAttributes(ServerPlayer player, float scale) {
        boolean slowed = scale < 0.99F;
        double delta = scale - 1.0; // например -0.80 для 0.20x
        // При сниженной гравитации (g * scale) уменьшаем начальный импульс прыжка на sqrt(scale),
        // чтобы высота прыжка оставалась естественной, но сам прыжок шёл в замедленном времени!
        double jumpDelta = Math.sqrt(Math.max(0.05, scale)) - 1.0;

        setTotalMult(player.getAttribute(Attributes.MOVEMENT_SPEED), SLOW_MOVE_ID, delta, slowed);
        setTotalMult(player.getAttribute(Attributes.ATTACK_SPEED), SLOW_ATK_ID, delta, slowed);
        setTotalMult(player.getAttribute(Attributes.BLOCK_BREAK_SPEED), SLOW_MINE_ID, delta, slowed);
        setTotalMult(player.getAttribute(Attributes.GRAVITY), SLOW_GRAVITY_ID, delta, slowed);
        setTotalMult(player.getAttribute(Attributes.JUMP_STRENGTH), SLOW_JUMP_ID, jumpDelta, slowed);
    }

    private static void setTotalMult(@Nullable AttributeInstance attr, Identifier id, double amount, boolean on) {
        if (attr == null) return;
        AttributeModifier existing = attr.getModifier(id);
        if (on) {
            if (existing == null || Math.abs(existing.amount() - amount) > 1.0E-4) {
                if (existing != null) attr.removeModifier(id);
                attr.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        } else if (existing != null) {
            attr.removeModifier(id);
        }
    }

    /** Текущий коэффициент времени для игрока на сервере (1.0F — норма, 0.15F..0.25F — замедлен). */
    public static float getPlayerTimeScale(@Nullable Player player) {
        if (player == null) return 1.0F;
        return PLAYER_TIME_SCALES.getOrDefault(player.getUUID(), 1.0F);
    }

    /** Заморожена ли сущность прямо сейчас (зона и не шаг). Игроков и Контр-Сандевистан Смэшера не касается. */
    public static boolean isZoneFrozen(Entity entity) {
        if (entity instanceof Player || entity.countPlayerPassengers() > 0) return false;
        if (entity instanceof PlsProjectileEntity pls && pls.bypassesTimeDilation()) return false;
        if (entity instanceof com.smi7i.sandevistan.mob.SmasherMissileEntity) return false;
        if (entity instanceof com.smi7i.sandevistan.mob.AdamSmasherEntity smasher) {
            if (smasher.isCounterSandevistanActive() || smasher.isBreakdownActive()) return false;
            if (!entity.level().isClientSide() && isWithinCounterSandyRange(smasher)) return false;
        }
        if (entity.level().isClientSide()) return clientFrozen.test(entity);
        return !stepTick && inServerZone(entity);
    }

    private static boolean isWithinCounterSandyRange(Entity entity) {
        if (USERS.isEmpty()) return false;
        double r2 = com.smi7i.sandevistan.mob.AdamSmasherEntity.COUNTER_SANDY_RANGE
                * com.smi7i.sandevistan.mob.AdamSmasherEntity.COUNTER_SANDY_RANGE;
        for (ServerPlayer user : USERS) {
            if (user.level() == entity.level() && user.distanceToSqr(entity) <= r2) {
                return true;
            }
        }
        return false;
    }

    /** В зоне ли сущность (на сервере). */
    public static boolean inServerZone(Entity entity) {
        if (USERS.isEmpty() || entity.level().isClientSide()) return false;
        double r2 = ZONE_RADIUS * ZONE_RADIUS;
        for (ServerPlayer user : USERS) {
            if (user.level() == entity.level() && user.distanceToSqr(entity) <= r2) return true;
        }
        return false;
    }

    /** Список игроков с работающим Сандевистаном (на сервере). */
    public static List<ServerPlayer> users() {
        return USERS;
    }
}
