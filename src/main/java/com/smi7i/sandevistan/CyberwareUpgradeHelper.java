package com.smi7i.sandevistan;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Единый помощник системы тиров, культового статуса, бонусных характеристик,
 * динамической нагрузки киберпсихоза и списания компонентов предметов.
 *
 * Правила:
 * - Чип Капри (CYBERDECK_CAPRI): уникальный, без уровней, фиксированная нагрузка 44.
 * - Культовые импланты (Сандевистан Дэвида, Ручная пушка Мейна): всегда создаются на максимальном ранге
 *   «УРОВЕНЬ 5++ / КУЛЬТОВОЕ», НЕ подлежат улучшению (canUpgrade = false) и имеют штраф нагрузки (+4/+6).
 * - Обычные импланты: стартуют с Уровня 1 (0.5x нагрузки) и улучшаются у Рипера до Уровня 5++ (2.0x нагрузки).
 */
public final class CyberwareUpgradeHelper {
    private CyberwareUpgradeHelper() {}

    public static boolean isCapri(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.CYBERDECK_CAPRI);
    }

    public static boolean isKatana(@Nullable ItemStack stack) {
        return KatanaType.fromStack(stack) != null;
    }

    /** Является ли имплант или катана культовым (Iconic) по умолчанию или по Data Component. */
    public static boolean isIconic(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.is(ModItems.SANDEVISTAN_DAVID) || stack.is(ModItems.PLS_MAINE)) {
            return true;
        }
        KatanaType kt = KatanaType.fromStack(stack);
        if (kt != null && kt.iconic) {
            return true;
        }
        CyberwareUpgradeData data = stack.get(ModDataComponents.CYBERWARE_UPGRADE);
        return data != null && data.iconic();
    }

    /** Имеет ли предмет систему тиров (все импланты, кроме Капри, а также все катаны). */
    public static boolean hasTierSystem(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (isCapri(stack)) return false;
        return ImplantSlot.isAnyImplant(stack) || isKatana(stack);
    }

    /** Можно ли улучшить предмет у Рипера (культовые катаны улучшаются до 5++; культовые импланты и Капри — нет). */
    public static boolean canUpgrade(@Nullable ItemStack stack) {
        if (!hasTierSystem(stack)) return false;
        if (isKatana(stack)) {
            return !getTier(stack).isMax();
        }
        if (isIconic(stack)) return false;
        return !getTier(stack).isMax();
    }

    /** Актуальный тир импланта/катаны: культовые импланты всегда на 5++, обычные и все катаны стартуют с TIER_1. */
    public static CyberwareTier getTier(@Nullable ItemStack stack) {
        if (!hasTierSystem(stack)) return CyberwareTier.TIER_3;
        if (!isKatana(stack) && isIconic(stack)) return CyberwareTier.TIER_5_PLUS_PLUS;
        CyberwareUpgradeData data = stack.get(ModDataComponents.CYBERWARE_UPGRADE);
        return data != null ? data.tier() : CyberwareTier.TIER_1;
    }

    /** Возвращает актуальные данные улучшения/бонусов (синтезирует дефолтные, если DataComponent ещё не записан). */
    @Nullable
    public static CyberwareUpgradeData getData(@Nullable ItemStack stack) {
        if (!hasTierSystem(stack)) return null;
        boolean iconic = isIconic(stack);
        boolean katana = isKatana(stack);
        CyberwareUpgradeData stored = stack.get(ModDataComponents.CYBERWARE_UPGRADE);
        if (stored != null) {
            if (!katana && iconic && (stored.tierOrdinal() != CyberwareTier.TIER_5_PLUS_PLUS.ordinal() || !stored.iconic())) {
                return buildData(stack, CyberwareTier.TIER_5_PLUS_PLUS, true);
            }
            return stored;
        }
        return buildData(stack, (!katana && iconic) ? CyberwareTier.TIER_5_PLUS_PLUS : CyberwareTier.TIER_1, iconic);
    }

    /** Множитель базовых характеристик импланта/катаны. */
    public static float statMultiplier(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !hasTierSystem(stack)) return 1.0F;
        if (isKatana(stack)) {
            return getTier(stack).statMult;
        }
        if (isIconic(stack)) return 1.15F;
        return getTier(stack).statMult;
    }

    /**
     * Базовая нагрузка импланта на Уровне 3 (1.0x стандарт).
     * На Уровне 1 занимает 0.5x (урезанный хром), на Уровне 5++ — 2.0x.
     */
    public static int baseCapacityOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || isKatana(stack)) return 0;

        if (stack.is(ModItems.CYBERDECK_CAPRI)) return 44; // фиксированная нагрузка без масштабирования
        if (stack.is(ModItems.SANDEVISTAN)) return 24;
        if (stack.is(ModItems.SANDEVISTAN_DAVID)) return 34; // на 5++ (2.0x) + 6 iconic = 74

        CyberdeckTier deck = CyberdeckTier.fromStack(stack);
        if (deck != null) {
            return switch (deck) {
                case PARALINE -> 18;
                case RIPPLER -> 24;
                case CAPRI -> 44;
            };
        }

        KiroshiType kiroshi = KiroshiType.fromStack(stack);
        if (kiroshi != null) {
            return kiroshi == KiroshiType.BASIC ? 8 : 12;
        }

        MantisVariant mantis = MantisVariant.fromStack(stack);
        if (mantis != null) return mantis == MantisVariant.PHYSICAL ? 16 : 18;

        GorillaVariant gorilla = GorillaVariant.fromStack(stack);
        if (gorilla != null) return gorilla == GorillaVariant.PHYSICAL ? 16 : 18;

        MonowireVariant wire = MonowireVariant.fromStack(stack);
        if (wire != null) return wire == MonowireVariant.PHYSICAL ? 14 : 16;

        PlsVariant pls = PlsVariant.fromStack(stack);
        if (pls != null) {
            return switch (pls) {
                case PHYSICAL -> 10;
                case THERMAL -> 12;
                case ELECTRIC -> 14;
                case MAINE -> 12; // на 5++ (2.0x) + 4 iconic = 28
            };
        }

        if (stack.is(ModItems.FORTIFIED_ANKLES)) return 12;
        if (stack.is(ModItems.LEEROY_LIGAMENT_SYSTEM)) return 14;

        SkinImplantType skin = SkinImplantType.fromStack(stack);
        if (skin != null) {
            return switch (skin) {
                case COGNITIVE_MESH -> 10;
                case NANO_PLATING -> 12;
                case CARAPACE -> 14;
            };
        }

        SkeletonImplantType skel = SkeletonImplantType.fromStack(stack);
        if (skel != null) {
            return skel.capacityAtTier(CyberwareTier.TIER_3);
        }

        return ImplantSlot.isAnyImplant(stack) ? 10 : 0;
    }

    /** Фиксированный культовый штраф нагрузки (+4 или +6 ед.). */
    public static int iconicCapacityPenalty(@Nullable ItemStack stack) {
        if (!isIconic(stack)) return 0;
        if (stack.is(ModItems.SANDEVISTAN_DAVID)) return 6;
        return 4;
    }

    /** Актуальная динамическая нагрузка импланта с учётом текущего тира и культового штрафа (без скидок перков). */
    public static int dynamicCapacityOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        if (isCapri(stack)) return 44;
        SkeletonImplantType skel = SkeletonImplantType.fromStack(stack);
        if (skel != null) {
            return skel.capacityAtTier(getTier(stack)) + iconicCapacityPenalty(stack);
        }
        int base = baseCapacityOf(stack);
        if (base <= 0) return 0;
        if (!hasTierSystem(stack)) return base;
        CyberwareTier tier = getTier(stack);
        int scaled = Math.max(1, Math.round(base * tier.capacityMult));
        return scaled + iconicCapacityPenalty(stack);
    }

    /** Прогнозируемая нагрузка импланта на целевом тире (для превью в GUI Рипердока). */
    public static int capacityAtTier(@Nullable ItemStack stack, CyberwareTier tier) {
        if (stack == null || stack.isEmpty()) return 0;
        if (isCapri(stack)) return 44;
        SkeletonImplantType skel = SkeletonImplantType.fromStack(stack);
        if (skel != null) {
            return skel.capacityAtTier(tier) + iconicCapacityPenalty(stack);
        }
        int base = baseCapacityOf(stack);
        if (base <= 0) return 0;
        int scaled = Math.max(1, Math.round(base * tier.capacityMult));
        return scaled + iconicCapacityPenalty(stack);
    }

    /** Строит детерминированные бонусные статы для импланта на конкретном тире (в стиле Cyberpunk 2077). */
    public static CyberwareUpgradeData buildData(ItemStack stack, CyberwareTier tier, boolean iconic) {
        int lvl = tier.ordinal(); // 0..6
        float factor = (lvl + 1) / 7.0F; // 0.14 .. 1.00
        if (iconic) factor = 1.15F;

        float hp = 0.0F;
        float blastRes = 0.0F;
        float meleeDmg = 0.0F;
        float meleeRes = 0.0F;

        if (stack.is(ImplantSlot.SKIN_IMPLANTS)) {
            hp = round1(0.6F + 3.4F * factor);
            blastRes = round1(1.0F + 6.5F * factor);
            meleeRes = round1(1.2F + 5.8F * factor);
        } else if (stack.is(ImplantSlot.ARMS_IMPLANTS)) {
            meleeDmg = round1(1.5F + 8.5F * factor);
            if (PlsVariant.fromStack(stack) != null) {
                blastRes = round1(1.5F + 7.5F * factor);
            } else {
                meleeRes = round1(0.8F + 4.2F * factor);
            }
            hp = round1(0.4F + 1.8F * factor);
        } else if (stack.is(ImplantSlot.IMPLANTS)) { // BACK (Sandevistan / Cyberdeck)
            hp = round1(0.8F + 3.2F * factor);
            meleeDmg = round1(1.0F + 6.0F * factor);
            blastRes = round1(0.8F + 4.2F * factor);
        } else if (stack.is(ImplantSlot.LEGS_IMPLANTS)) {
            hp = round1(0.5F + 2.5F * factor);
            blastRes = round1(1.0F + 5.0F * factor);
            meleeRes = round1(0.8F + 4.0F * factor);
        } else if (stack.is(ImplantSlot.HEAD_IMPLANTS)) {
            meleeDmg = round1(1.0F + 5.5F * factor);
            blastRes = round1(0.5F + 3.5F * factor);
            hp = round1(0.4F + 1.6F * factor);
        } else if (stack.is(ImplantSlot.SKELETON_IMPLANTS)) {
            SkeletonImplantType skel = SkeletonImplantType.fromStack(stack);
            if (skel == SkeletonImplantType.DENSE_MARROW) {
                meleeDmg = round1(1.2F + 6.8F * factor);
                hp = round1(0.4F + 2.0F * factor);
            } else if (skel == SkeletonImplantType.EPIMORPHIC_SKELETON) {
                hp = round1(1.0F + 4.0F * factor);
                meleeRes = round1(1.2F + 5.8F * factor);
                blastRes = round1(1.0F + 5.0F * factor);
            } else {
                hp = round1(0.5F + 2.0F * factor);
                blastRes = round1(0.8F + 4.2F * factor);
            }
        } else {
            hp = round1(0.5F + 2.0F * factor);
        }

        return new CyberwareUpgradeData(tier.ordinal(), iconic, hp, blastRes, meleeDmg, meleeRes);
    }

    private static float round1(float v) {
        return Math.round(v * 10.0F) / 10.0F;
    }

    /** Подсчитывает количество компонентов указанного уровня (1..5) в инвентаре игрока. */
    public static int countComponents(@Nullable Player player, int componentTier) {
        if (player == null) return 0;
        Item target = CyberwareTier.componentItemForTier(componentTier);
        if (target == null) return 0;
        Inventory inv = player.getInventory();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(target)) {
                total += st.getCount();
            }
        }
        return total;
    }

    /** Эффективная стоимость апгрейда с учётом скидки Репутации (50+ -> -1, 80+ -> -2, минимум 1 шт.). */
    public static int effectiveUpgradeCost(@Nullable Player player, CyberwareTier curTier) {
        if (curTier.isMax() || curTier.upgradeCost <= 0) return 0;
        int discount = PerkManager.reputationUpgradeDiscount(player);
        return Math.max(1, curTier.upgradeCost - discount);
    }

    /** Хватает ли игроку репутации и компонентов для следующего апгрейда импланта (в креативе — всегда true для улучшаемых). */
    public static boolean hasEnoughComponents(@Nullable Player player, @Nullable ItemStack implant) {
        if (player == null || !canUpgrade(implant)) return false;
        if (player.getAbilities().instabuild) return true;
        CyberwareTier cur = getTier(implant);
        CyberwareTier next = cur.next();
        if (cur.isMax() || next == null || cur.upgradeCost <= 0) return false;
        if (PerkManager.reputation(player) < PerkManager.requiredReputationForTier(next)) return false;
        return countComponents(player, cur.requiredComponentTier) >= effectiveUpgradeCost(player, cur);
    }

    /** Списывает нужное количество компонентов из инвентаря игрока (в креативе бесплатно). */
    public static boolean consumeComponents(ServerPlayer player, int componentTier, int count) {
        if (player.getAbilities().instabuild) return true;
        if (countComponents(player, componentTier) < count) return false;
        Item target = CyberwareTier.componentItemForTier(componentTier);
        if (target == null) return false;

        int remaining = count;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(target)) {
                int take = Math.min(remaining, st.getCount());
                st.shrink(take);
                remaining -= take;
            }
        }
        inv.setChanged();
        return remaining <= 0;
    }
}
