package com.smi7i.sandevistan;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Серверный менеджер улучшений киберимплантов:
 * - Обрабатывает C2S-запросы улучшения у Рипердока (проверка компонентов, культового запрета, жёсткого лимита нагрузки);
 * - Мгновенно обновляет Data Component и пересчитывает нагрузку/атрибуты игрока;
 * - Применяет суммарные бонусные характеристики всех 5 надетых имплантов (+HP, +% урон ближнего боя,
 *   +% сопротивление взрывам и +% сопротивление в ближнем бою).
 */
public final class CyberwareUpgradeManager {
    private static final Identifier BONUS_HP_ID = Sandevistan.id("cyberware_tier_bonus_hp");
    private static final Identifier BONUS_MELEE_DMG_ID = Sandevistan.id("cyberware_tier_bonus_melee_dmg");
    private static final Identifier BONUS_ATK_SPEED_ID = Sandevistan.id("cyberware_attunement_atk_speed");

    private CyberwareUpgradeManager() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(CyberwareUpgradeManager::tick);
    }

    /** Обработка нажатия кнопки «УЛУЧШИТЬ» на станции Рипердока. */
    public static void onUpgradeRequest(ServerPlayer player, boolean equipped, int slotIndex) {
        if (player == null || !player.isAlive() || player.isSpectator()) return;

        ItemStack stack;
        ImplantSlot.Kind equippedKind = null;
        if (equipped) {
            ImplantSlot.Kind[] kinds = ImplantSlot.Kind.values();
            if (slotIndex < 0 || slotIndex >= kinds.length) return;
            equippedKind = kinds[slotIndex];
            stack = CyberwareCapacity.getSlotItem(player, equippedKind);
        } else {
            if (slotIndex < 0 || slotIndex >= player.getInventory().getContainerSize()) return;
            stack = player.getInventory().getItem(slotIndex);
        }

        if (stack.isEmpty() || !CyberwareUpgradeHelper.canUpgrade(stack)) {
            failSound(player);
            return;
        }

        CyberwareTier current = CyberwareUpgradeHelper.getTier(stack);
        CyberwareTier next = current.next();
        if (next == null) {
            failSound(player);
            return;
        }

        // Проверка требования Репутации для целевого тира (Ур.3: 20, Ур.4: 50, Ур.5/5++: 80)
        int reqRep = PerkManager.requiredReputationForTier(next);
        if (!player.getAbilities().instabuild && PerkManager.reputation(player) < reqRep) {
            failSound(player);
            return;
        }

        // Если имплант надет: проверяем жёсткий кап нагрузки киберпсихоза после апгрейда
        if (equipped && equippedKind != null) {
            int projectedTotal = projectedTotalLoadAfterUpgrade(player, equippedKind, stack, next);
            if (projectedTotal > CyberwareCapacity.maxCapacity(player)) {
                failSound(player);
                return;
            }
        }

        // Списание компонентов из инвентаря игрока (со скидкой за высокую Репутацию 50+ / 80+)
        int cost = CyberwareUpgradeHelper.effectiveUpgradeCost(player, current);
        if (!CyberwareUpgradeHelper.consumeComponents(player, current.requiredComponentTier, cost)) {
            failSound(player);
            return;
        }

        // Записываем новый тир и пересчитанные бонусные характеристики в Data Component
        CyberwareUpgradeData nextData = CyberwareUpgradeHelper.buildData(stack, next, CyberwareUpgradeHelper.isIconic(stack));
        stack.set(ModDataComponents.CYBERWARE_UPGRADE, nextData);

        if (equipped && equippedKind != null) {
            // Записываем обновлённую копию в Attachment -> мгновенная синхронизация клиенту и всем игрокам
            setEquippedSlot(player, equippedKind, stack.copy());
        } else {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }

        // Мгновенно пересчитываем бонусные атрибуты и нагрузку перегрузки киберпсихоза
        applyPlayerModifiers(player);
        CyberwareCapacity.refreshPlayer(player);
        SkeletonImplantServer.refreshPlayer(player);

        ServerLevel level = player.level();
        level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.55F, 1.45F);
        level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.70F, 1.35F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                player.getX(), player.getY() + 1.15, player.getZ(),
                14, 0.35, 0.30, 0.35, 0.08);
    }

    /** Прогнозируемая суммарная нагрузка игрока после улучшения надетого импланта до nextTier (с учётом перков). */
    public static int projectedTotalLoadAfterUpgrade(Player player, ImplantSlot.Kind kind, ItemStack stack, CyberwareTier nextTier) {
        int currentTotal = CyberwareCapacity.totalLoad(player);
        int oldW = CyberwareCapacity.weightOf(player, stack);
        int newRaw = CyberwareUpgradeHelper.capacityAtTier(stack, nextTier);
        int newW = CyberwareCapacity.applyPerkWeightDiscount(player, stack, newRaw);
        return Math.max(0, currentTotal - oldW + newW);
    }

    private static void setEquippedSlot(ServerPlayer player, ImplantSlot.Kind kind, ItemStack stack) {
        switch (kind) {
            case BACK -> player.setAttached(ModAttachments.IMPLANT, stack);
            case HEAD -> player.setAttached(ModAttachments.HEAD_IMPLANT, stack);
            case ARMS -> player.setAttached(ModAttachments.ARMS_IMPLANT, stack);
            case LEGS -> player.setAttached(ModAttachments.LEGS_IMPLANT, stack);
            case SKIN -> player.setAttached(ModAttachments.SKIN_IMPLANT, stack);
            case SKELETON -> player.setAttached(ModAttachments.SKELETON_IMPLANT, stack);
        }
    }

    private static void failSound(ServerPlayer player) {
        player.level().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                ModSounds.QUICKHACK_FAIL, SoundSource.PLAYERS, 0.65F, 0.85F);
    }

    /** Суммарное сопротивление взрывам (0.0 .. 0.45) от бонусных статов надетых имплантов. */
    public static float totalBlastResistance(@Nullable Player player) {
        if (player == null || ModAttachments.hasMech(player)) return 0.0F;
        float pct = 0.0F;
        for (ImplantSlot.Kind k : ImplantSlot.Kind.values()) {
            ItemStack st = CyberwareCapacity.getSlotItem(player, k);
            CyberwareUpgradeData d = CyberwareUpgradeHelper.getData(st);
            if (d != null) pct += d.bonusBlastRes();
            if (CyberwareAttunement.of(st) == CyberwareAttunement.TECH) {
                pct += CyberwareAttunement.TECH.currentBonus(player);
            }
        }
        return Math.min(0.55F, pct / 100.0F);
    }

    /** Суммарное сопротивление урону в ближнем бою (0.0 .. 0.40) от бонусных статов надетых имплантов. */
    public static float totalMeleeResistance(@Nullable Player player) {
        if (player == null || ModAttachments.hasMech(player)) return 0.0F;
        float pct = 0.0F;
        for (ImplantSlot.Kind k : ImplantSlot.Kind.values()) {
            CyberwareUpgradeData d = CyberwareUpgradeHelper.getData(CyberwareCapacity.getSlotItem(player, k));
            if (d != null) pct += d.bonusMeleeRes();
        }
        return Math.min(0.40F, pct / 100.0F);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            applyPlayerModifiers(player);
        }
    }

    public static void applyPlayerModifiers(ServerPlayer player) {
        boolean inMech = ModAttachments.hasMech(player);
        double bonusHp = 0.0;
        double bonusMeleeDmgPct = 0.0;
        double bonusAtkSpeedPct = 0.0;
        if (!inMech) {
            for (ImplantSlot.Kind k : ImplantSlot.Kind.values()) {
                ItemStack st = CyberwareCapacity.getSlotItem(player, k);
                CyberwareUpgradeData d = CyberwareUpgradeHelper.getData(st);
                if (d != null) {
                    bonusHp += d.bonusHealth();
                    bonusMeleeDmgPct += d.bonusMeleeDmg();
                }
                CyberwareAttunement att = CyberwareAttunement.of(st);
                if (att != null) {
                    switch (att) {
                        case BODY -> bonusHp += att.currentBonus(player);
                        case REFLEX -> bonusAtkSpeedPct += att.currentBonus(player);
                        case COOL -> bonusMeleeDmgPct += att.currentBonus(player);
                        default -> {}
                    }
                }
            }
        }
        setModifier(player.getAttribute(Attributes.MAX_HEALTH), BONUS_HP_ID,
                bonusHp, AttributeModifier.Operation.ADD_VALUE, bonusHp > 0.05);
        setModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), BONUS_MELEE_DMG_ID,
                bonusMeleeDmgPct / 100.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, bonusMeleeDmgPct > 0.05);
        setModifier(player.getAttribute(Attributes.ATTACK_SPEED), BONUS_ATK_SPEED_ID,
                bonusAtkSpeedPct / 100.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, bonusAtkSpeedPct > 0.05);
    }

    private static void setModifier(@Nullable AttributeInstance attr, Identifier id, double amount,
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
