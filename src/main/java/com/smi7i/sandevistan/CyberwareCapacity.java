package com.smi7i.sandevistan;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Система нагрузки киберимплантов (Cyberware Capacity — шкала «НАГРУЗКА» 0..100%):
 * - 0..80%: нормальная работа нейросети;
 * - 81..100% (красная зона перегрузки): +10% к урону и скорости атаки, но повышенный риск
 *   накопления нейронагрузки / киберпсихоза при использовании активных способностей имплантов;
 * - >100%: установка импланта, превышающего лимит, заблокирована.
 */
public final class CyberwareCapacity {
    public static final int MAX_CAPACITY = 100;
    public static final int OVERLOAD_THRESHOLD = 81;

    private static final Identifier OVERLOAD_DAMAGE_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "capacity_overload_damage");
    private static final Identifier OVERLOAD_SPEED_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "capacity_overload_speed");
    private static final double OVERLOAD_BONUS = 0.10; // +10% к урону и скорости атаки
    private static final long OVERLOAD_PROC_COOLDOWN_TICKS = 100L; // не чаще раза в 5с, чтобы не спамить психозом в бою
    private static final Map<UUID, Long> LAST_OVERLOAD_PROC = new HashMap<>();

    private CyberwareCapacity() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(CyberwareCapacity::tick);
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> LAST_OVERLOAD_PROC.remove(handler.getPlayer().getUUID()));
    }

    /** Актуальный вес нагрузки импланта с учётом текущего тира из Data Component и культового штрафа. */
    public static int weightOf(@Nullable ItemStack stack) {
        return CyberwareUpgradeHelper.dynamicCapacityOf(stack);
    }

    /** Текущий предмет игрока в указанном слоте имплантов. */
    public static ItemStack getSlotItem(@Nullable Player player, ImplantSlot.Kind kind) {
        if (player == null) return ItemStack.EMPTY;
        return switch (kind) {
            case BACK -> player.getAttachedOrCreate(ModAttachments.IMPLANT);
            case HEAD -> player.getAttachedOrCreate(ModAttachments.HEAD_IMPLANT);
            case ARMS -> player.getAttachedOrCreate(ModAttachments.ARMS_IMPLANT);
            case LEGS -> player.getAttachedOrCreate(ModAttachments.LEGS_IMPLANT);
            case SKIN -> player.getAttachedOrCreate(ModAttachments.SKIN_IMPLANT);
            case SKELETON -> player.getAttachedOrCreate(ModAttachments.SKELETON_IMPLANT);
        };
    }

    /** Максимальный лимит нагрузки игрока (базово 100%, расширяется перками ветки «Техника» и Ядром Смэшера). */
    public static int maxCapacity(@Nullable Player player) {
        return MAX_CAPACITY + PerkManager.extraCapacityLimit(player) + ModAttachments.smasherCoreBonus(player);
    }

    /** Вес нагрузки одного импланта с учётом тира и скидок перков игрока (экономия веса Кожи и Рук). */
    public static int weightOf(@Nullable Player player, @Nullable ItemStack stack) {
        int base = weightOf(stack);
        return applyPerkWeightDiscount(player, stack, base);
    }

    /** Применяет скидки перков ветки «Техника» к сырому весу импланта. */
    public static int applyPerkWeightDiscount(@Nullable Player player, @Nullable ItemStack stack, int rawWeight) {
        if (rawWeight <= 0 || player == null || stack == null) return rawWeight;
        if (SkinImplantType.fromStack(stack) != null) {
            return Math.max(1, Math.round(rawWeight * PerkManager.skinWeightMultiplier(player)));
        }
        if (MantisVariant.fromStack(stack) != null || GorillaVariant.fromStack(stack) != null
                || MonowireVariant.fromStack(stack) != null || PlsVariant.fromStack(stack) != null) {
            return Math.max(1, Math.round(rawWeight * PerkManager.armsWeightMultiplier(player)));
        }
        return rawWeight;
    }

    /** Суммарная текущая нагрузка всех 5 слотов имплантов игрока с учётом перков. */
    public static int totalLoad(@Nullable Player player) {
        if (player == null) return 0;
        int sum = 0;
        for (ImplantSlot.Kind k : ImplantSlot.Kind.values()) {
            sum += weightOf(player, getSlotItem(player, k));
        }
        return sum;
    }

    /** Прогнозируемая нагрузка, если заменить слот kind предметом candidate. */
    public static int projectedLoad(@Nullable Player player, ImplantSlot.Kind kind, ItemStack candidate) {
        if (player == null) return weightOf(candidate);
        int current = totalLoad(player);
        int oldWeight = weightOf(player, getSlotItem(player, kind));
        return current - oldWeight + weightOf(player, candidate);
    }

    /** Можно ли установить предмет candidate в слот kind без превышения лимита игрока. */
    public static boolean canEquipInSlot(@Nullable Player player, ImplantSlot.Kind kind, ItemStack candidate) {
        if (candidate == null || candidate.isEmpty()) return true;
        return projectedLoad(player, kind, candidate) <= maxCapacity(player);
    }

    /** Находится ли игрок в красной зоне перегрузки (81% .. maxCapacity). */
    public static boolean isOverloaded(@Nullable Player player) {
        int load = totalLoad(player);
        return load >= OVERLOAD_THRESHOLD && load <= maxCapacity(player);
    }

    /** Текущий бонус к урону/скорости от перегрузки (+10% в 81..100%, +1.5% за каждый 1% сверх 100% с «Бегущим по краю»). */
    public static double overloadBonusOf(@Nullable Player player) {
        if (player == null) return 0.0;
        int load = totalLoad(player);
        int limit = maxCapacity(player);
        if (load < OVERLOAD_THRESHOLD || load > limit) return 0.0;
        double bonus = OVERLOAD_BONUS;
        if (load > MAX_CAPACITY && PerkManager.has(player, PerkNode.TECH_EDGERUNNER)) {
            bonus += (load - MAX_CAPACITY) * 0.015;
        }
        return bonus;
    }

    /**
     * Вызывается при активации способностей имплантов (рывки, Lunge, Power Slam, Сандевистан, скрипты, Моноструна).
     * В красной зоне перегрузки (81..maxCapacity%) повышает риск накопления киберпсихоза!
     */
    public static void onActiveAbilityUse(ServerPlayer player, float baseRisk) {
        int load = totalLoad(player);
        if (load < OVERLOAD_THRESHOLD) return;
        long now = player.level().getGameTime();
        Long last = LAST_OVERLOAD_PROC.get(player.getUUID());
        if (last != null && now - last < OVERLOAD_PROC_COOLDOWN_TICKS) return;

        float intensity = Math.min(1.35F, (load - OVERLOAD_THRESHOLD + 4) / 23.0F);
        float chance = Math.min(0.45F, baseRisk * (0.35F + 0.45F * intensity));
        if (player.getRandom().nextFloat() < chance) {
            LAST_OVERLOAD_PROC.put(player.getUUID(), now);
            SandevistanManager.addNeuralLoad(player, 0.09F + 0.09F * intensity);
        }
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            refreshPlayer(player);
        }
    }

    /** Мгновенный пересчёт модификаторов перегрузки киберпсихоза игрока (вызывается в тике и сразу после апгрейда). */
    public static void refreshPlayer(ServerPlayer player) {
        double bonus = !ModAttachments.hasMech(player) ? overloadBonusOf(player) : 0.0;
        boolean on = bonus > 1.0E-4;
        setModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), OVERLOAD_DAMAGE_ID, bonus, on);
        setModifier(player.getAttribute(Attributes.ATTACK_SPEED), OVERLOAD_SPEED_ID, bonus, on);
    }

    private static void setModifier(@Nullable AttributeInstance attr, Identifier id, double amount, boolean on) {
        if (attr == null) return;
        AttributeModifier existing = attr.getModifier(id);
        if (on) {
            if (existing == null || Math.abs(existing.amount() - amount) > 1.0E-4) {
                if (existing != null) attr.removeModifier(id);
                attr.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
        } else if (existing != null) {
            attr.removeModifier(id);
        }
    }
}
