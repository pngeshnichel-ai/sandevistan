package com.smi7i.sandevistan;

import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Реестр рецептов сборки базовых киберимплантов (строго Уровня 1) на вкладке «Крафты» Станции Рипердока.
 * СТРОГОЕ ИСКЛЮЧЕНИЕ: ни один культовый имплант Edgerunners (SANDEVISTAN_DAVID, PLS_MAINE)
 * и ИИ-чип Капри (CYBERDECK_CAPRI) НЕ крафтятся — их можно только найти в мире в единственном экземпляре.
 */
public final class RipperdocRecipes {
    public record Ingredient(Item item, int count) {}

    public record Recipe(String id, String categoryKey, Item result, int resultCount, List<Ingredient> ingredients) {
        public Recipe(String id, String categoryKey, Item result, List<Ingredient> ingredients) {
            this(id, categoryKey, result, 1, ingredients);
        }

        public String localizedBadge() {
            return net.minecraft.network.chat.Component.translatable(this.categoryKey).getString();
        }

        /** Высокоуровневые чертежи (использующие Компоненты Ур. 3) требуют 20 Репутации; базовые Ур. 1–2 — без требований. */
        public int requiredReputation() {
            for (Ingredient ing : ingredients) {
                if (ing.item() == ModItems.ITEM_COMPONENT_TIER3) return 20;
            }
            return 0;
        }

        public ItemStack createTier1Result() {
            ItemStack stack = new ItemStack(result, Math.max(1, resultCount));
            if (CyberwareUpgradeHelper.hasTierSystem(stack)) {
                CyberwareUpgradeData data = CyberwareUpgradeHelper.buildData(stack, CyberwareTier.TIER_1, false);
                stack.set(ModDataComponents.CYBERWARE_UPGRADE, data);
            }
            return stack;
        }
    }

    public static final List<Recipe> ALL = List.of(
            // ===== ОПЕРАЦИОННАЯ СИСТЕМА (СПИНА) — без Дэвида и без Капри! =====
            new Recipe("sandevistan", "ui.sandevistan.slot.short.os", ModItems.SANDEVISTAN, List.of(
                    new Ingredient(Items.NETHERITE_INGOT, 1),
                    new Ingredient(Items.DIAMOND, 4),
                    new Ingredient(Items.REDSTONE, 16),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 12)
            )),
            new Recipe("cyberdeck_paraline", "ui.sandevistan.slot.short.os", ModItems.CYBERDECK_PARALINE, List.of(
                    new Ingredient(Items.IRON_INGOT, 8),
                    new Ingredient(Items.COPPER_INGOT, 8),
                    new Ingredient(Items.REDSTONE, 12),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER1, 10)
            )),
            new Recipe("cyberdeck_rippler", "ui.sandevistan.slot.short.os", ModItems.CYBERDECK_RIPPLER, List.of(
                    new Ingredient(Items.DIAMOND, 3),
                    new Ingredient(Items.GOLD_INGOT, 6),
                    new Ingredient(Items.REDSTONE, 16),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 10)
            )),

            // ===== ОПТИКА (ГОЛОВА) =====
            new Recipe("kiroshi_optics", "ui.sandevistan.slot.short.optics", ModItems.KIROSHI_OPTICS, List.of(
                    new Ingredient(Items.GLASS, 4),
                    new Ingredient(Items.COPPER_INGOT, 6),
                    new Ingredient(Items.REDSTONE, 8),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER1, 8)
            )),
            new Recipe("kiroshi_sentry", "ui.sandevistan.slot.short.optics", ModItems.KIROSHI_SENTRY, List.of(
                    new Ingredient(Items.AMETHYST_SHARD, 4),
                    new Ingredient(Items.GOLD_INGOT, 4),
                    new Ingredient(Items.REDSTONE, 12),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 10)
            )),
            new Recipe("kiroshi_oracle", "ui.sandevistan.slot.short.optics", ModItems.KIROSHI_ORACLE, List.of(
                    new Ingredient(Items.ENDER_PEARL, 2),
                    new Ingredient(Items.GOLD_INGOT, 6),
                    new Ingredient(Items.REDSTONE, 12),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 10)
            )),
            new Recipe("kiroshi_basilisk", "ui.sandevistan.slot.short.optics", ModItems.KIROSHI_BASILISK, List.of(
                    new Ingredient(Items.DIAMOND, 2),
                    new Ingredient(Items.GOLD_INGOT, 6),
                    new Ingredient(Items.REDSTONE, 12),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 8)
            )),

            // ===== КОЖА =====
            new Recipe("cognitive_mesh", "ui.sandevistan.slot.short.skin", ModItems.COGNITIVE_MESH, List.of(
                    new Ingredient(Items.COPPER_INGOT, 8),
                    new Ingredient(Items.LAPIS_LAZULI, 8),
                    new Ingredient(Items.REDSTONE, 10),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 8)
            )),
            new Recipe("carapace", "ui.sandevistan.slot.short.skin", ModItems.CARAPACE, List.of(
                    new Ingredient(Items.IRON_INGOT, 14),
                    new Ingredient(Items.DIAMOND, 2),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 10)
            )),
            new Recipe("nano_plating", "ui.sandevistan.slot.short.skin", ModItems.NANO_PLATING, List.of(
                    new Ingredient(Items.IRON_INGOT, 10),
                    new Ingredient(Items.GOLD_INGOT, 6),
                    new Ingredient(Items.REDSTONE, 8),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 10)
            )),

            // ===== СКЕЛЕТ =====
            new Recipe("ram_recoup", "ui.sandevistan.slot.short.skeleton", ModItems.RAM_RECOUP, List.of(
                    new Ingredient(Items.COPPER_INGOT, 10),
                    new Ingredient(Items.EMERALD, 2),
                    new Ingredient(Items.REDSTONE, 12),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER1, 10)
            )),
            new Recipe("dense_marrow", "ui.sandevistan.slot.short.skeleton", ModItems.DENSE_MARROW, List.of(
                    new Ingredient(Items.BONE, 12),
                    new Ingredient(Items.IRON_INGOT, 10),
                    new Ingredient(Items.REDSTONE, 10),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 10)
            )),
            new Recipe("epimorphic_skeleton", "ui.sandevistan.slot.short.skeleton", ModItems.EPIMORPHIC_SKELETON, List.of(
                    new Ingredient(Items.IRON_INGOT, 16),
                    new Ingredient(Items.DIAMOND, 3),
                    new Ingredient(Items.BONE_BLOCK, 4),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 10)
            )),

            // ===== НОГИ =====
            new Recipe("fortified_ankles", "ui.sandevistan.slot.short.legs", ModItems.FORTIFIED_ANKLES, List.of(
                    new Ingredient(Items.IRON_INGOT, 10),
                    new Ingredient(Items.COPPER_INGOT, 6),
                    new Ingredient(Items.PISTON, 2),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER1, 10)
            )),
            new Recipe("leeroy_ligament_system", "ui.sandevistan.slot.short.legs", ModItems.LEEROY_LIGAMENT_SYSTEM, List.of(
                    new Ingredient(Items.GOLD_INGOT, 6),
                    new Ingredient(Items.COPPER_INGOT, 8),
                    new Ingredient(Items.REDSTONE, 12),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 10)
            )),

            // ===== РУКИ — КЛИНКИ БОГОМОЛА =====
            new Recipe("mantis_blades", "ui.sandevistan.slot.short.arms", ModItems.MANTIS_BLADES, List.of(
                    new Ingredient(Items.IRON_INGOT, 12),
                    new Ingredient(Items.DIAMOND, 2),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 10)
            )),
            new Recipe("mantis_blades_thermal", "ui.sandevistan.slot.short.arms", ModItems.MANTIS_BLADES_THERMAL, List.of(
                    new Ingredient(Items.IRON_INGOT, 10),
                    new Ingredient(Items.BLAZE_POWDER, 6),
                    new Ingredient(Items.GOLD_INGOT, 4),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 8)
            )),
            new Recipe("mantis_blades_electric", "ui.sandevistan.slot.short.arms", ModItems.MANTIS_BLADES_ELECTRIC, List.of(
                    new Ingredient(Items.IRON_INGOT, 10),
                    new Ingredient(Items.COPPER_INGOT, 10),
                    new Ingredient(Items.REDSTONE, 12),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 8)
            )),

            // ===== РУКИ — РУКИ ГОРИЛЛЫ =====
            new Recipe("gorilla_arms", "ui.sandevistan.slot.short.arms", ModItems.GORILLA_ARMS, List.of(
                    new Ingredient(Items.IRON_INGOT, 14),
                    new Ingredient(Items.PISTON, 2),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 10)
            )),
            new Recipe("gorilla_arms_thermal", "ui.sandevistan.slot.short.arms", ModItems.GORILLA_ARMS_THERMAL, List.of(
                    new Ingredient(Items.IRON_INGOT, 12),
                    new Ingredient(Items.BLAZE_POWDER, 6),
                    new Ingredient(Items.GOLD_INGOT, 4),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 8)
            )),
            new Recipe("gorilla_arms_electric", "ui.sandevistan.slot.short.arms", ModItems.GORILLA_ARMS_ELECTRIC, List.of(
                    new Ingredient(Items.IRON_INGOT, 12),
                    new Ingredient(Items.COPPER_INGOT, 10),
                    new Ingredient(Items.REDSTONE, 12),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 8)
            )),

            // ===== РУКИ — МОНОСТРУНА =====
            new Recipe("monowire", "ui.sandevistan.slot.short.arms", ModItems.MONOWIRE, List.of(
                    new Ingredient(Items.COPPER_INGOT, 10),
                    new Ingredient(Items.GOLD_INGOT, 4),
                    new Ingredient(Items.REDSTONE, 10),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 10)
            )),
            new Recipe("monowire_thermal", "ui.sandevistan.slot.short.arms", ModItems.MONOWIRE_THERMAL, List.of(
                    new Ingredient(Items.COPPER_INGOT, 8),
                    new Ingredient(Items.BLAZE_POWDER, 6),
                    new Ingredient(Items.REDSTONE, 10),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 8)
            )),
            new Recipe("monowire_electric", "ui.sandevistan.slot.short.arms", ModItems.MONOWIRE_ELECTRIC, List.of(
                    new Ingredient(Items.COPPER_INGOT, 12),
                    new Ingredient(Items.AMETHYST_SHARD, 4),
                    new Ingredient(Items.REDSTONE, 12),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 8)
            )),

            // ===== РУКИ — СИСТЕМА ЗАПУСКА СНАРЯДОВ (без Пушки Мейна!) =====
            new Recipe("pls_physical", "ui.sandevistan.slot.short.arms", ModItems.PLS_PHYSICAL, List.of(
                    new Ingredient(Items.IRON_INGOT, 12),
                    new Ingredient(Items.TNT, 2),
                    new Ingredient(Items.REDSTONE, 8),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 12)
            )),
            new Recipe("pls_thermal", "ui.sandevistan.slot.short.arms", ModItems.PLS_THERMAL, List.of(
                    new Ingredient(Items.IRON_INGOT, 10),
                    new Ingredient(Items.TNT, 2),
                    new Ingredient(Items.BLAZE_POWDER, 6),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 10)
            )),
            new Recipe("pls_electric", "ui.sandevistan.slot.short.arms", ModItems.PLS_ELECTRIC, List.of(
                    new Ingredient(Items.IRON_INGOT, 10),
                    new Ingredient(Items.TNT, 2),
                    new Ingredient(Items.COPPER_INGOT, 10),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 10)
            )),

            // ===== КЛИНКИ — ОБЫЧНАЯ КАТАНА (Культовые Сатори, Бякко и Термокатана не крафтятся!) =====
            new Recipe("katana", "ui.sandevistan.slot.short.katana", ModItems.KATANA, List.of(
                    new Ingredient(Items.IRON_INGOT, 10),
                    new Ingredient(Items.DIAMOND, 2),
                    new Ingredient(Items.REDSTONE, 6),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER1, 8)
            )),

            // ===== МЕДИКАМЕНТЫ — ИНГАЛЯТОРЫ «МАКСДОК» И «ОТСКОК» (слот [X]) =====
            new Recipe("maxdoc_t1", "ui.sandevistan.slot.short.med", ModItems.MAXDOC_T1, 2, List.of(
                    new Ingredient(Items.IRON_INGOT, 2),
                    new Ingredient(Items.GLISTERING_MELON_SLICE, 1),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER1, 2)
            )),
            new Recipe("maxdoc_t2", "ui.sandevistan.slot.short.med", ModItems.MAXDOC_T2, 2, List.of(
                    new Ingredient(Items.GOLD_INGOT, 2),
                    new Ingredient(Items.GLISTERING_MELON_SLICE, 2),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 3)
            )),
            new Recipe("maxdoc_t3", "ui.sandevistan.slot.short.med", ModItems.MAXDOC_T3, 2, List.of(
                    new Ingredient(Items.GOLDEN_APPLE, 1),
                    new Ingredient(Items.GLISTERING_MELON_SLICE, 2),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 3)
            )),
            new Recipe("bounce_back_t1", "ui.sandevistan.slot.short.med", ModItems.BOUNCE_BACK_T1, 2, List.of(
                    new Ingredient(Items.IRON_INGOT, 2),
                    new Ingredient(Items.SWEET_BERRIES, 3),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER1, 2)
            )),
            new Recipe("bounce_back_t2", "ui.sandevistan.slot.short.med", ModItems.BOUNCE_BACK_T2, 2, List.of(
                    new Ingredient(Items.GOLD_INGOT, 2),
                    new Ingredient(Items.GHAST_TEAR, 1),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER2, 3)
            )),
            new Recipe("bounce_back_t3", "ui.sandevistan.slot.short.med", ModItems.BOUNCE_BACK_T3, 2, List.of(
                    new Ingredient(Items.GOLDEN_CARROT, 2),
                    new Ingredient(Items.GHAST_TEAR, 1),
                    new Ingredient(ModItems.ITEM_COMPONENT_TIER3, 3)
            ))
    );

    private RipperdocRecipes() {}

    @Nullable
    public static Recipe byId(String id) {
        for (Recipe r : ALL) {
            if (r.id().equals(id)) return r;
        }
        return null;
    }

    public static int countItem(@Nullable Player player, Item item) {
        if (player == null) return 0;
        Inventory inv = player.getInventory();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                total += st.getCount();
            }
        }
        return total;
    }

    public static boolean meetsReputation(@Nullable Player player, @Nullable Recipe recipe) {
        if (player == null || recipe == null) return false;
        if (player.getAbilities().instabuild) return true;
        return PerkManager.reputation(player) >= recipe.requiredReputation();
    }

    public static boolean hasIngredients(@Nullable Player player, @Nullable Recipe recipe) {
        if (player == null || recipe == null) return false;
        if (player.getAbilities().instabuild) return true;
        for (Ingredient ing : recipe.ingredients()) {
            if (countItem(player, ing.item()) < ing.count()) {
                return false;
            }
        }
        return true;
    }

    public static boolean canCraft(@Nullable Player player, @Nullable Recipe recipe) {
        return meetsReputation(player, recipe) && hasIngredients(player, recipe);
    }

    /** Серверная обработка запроса крафта импланта Уровня 1 у Рипердока. */
    public static void onCraftRequest(ServerPlayer player, String recipeId) {
        if (player == null || !player.isAlive() || player.isSpectator()) return;
        Recipe recipe = byId(recipeId);
        if (recipe == null || !canCraft(player, recipe)) {
            player.level().playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                    ModSounds.QUICKHACK_FAIL, SoundSource.PLAYERS, 0.65F, 0.85F);
            return;
        }

        // Двойная защита: никогда не допускаем крафт культовых Edgerunners или Капри
        ItemStack preview = recipe.createTier1Result();
        if (CyberwareUpgradeHelper.isIconic(preview) || CyberwareUpgradeHelper.isCapri(preview)) {
            return;
        }

        if (!player.getAbilities().instabuild) {
            for (Ingredient ing : recipe.ingredients()) {
                consumeItem(player, ing.item(), ing.count());
            }
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }

        if (!player.getInventory().add(preview)) {
            player.drop(preview, false);
        }

        ServerLevel level = player.level();
        level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.55F, 1.35F);
        level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.65F, 1.45F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                player.getX(), player.getY() + 1.15, player.getZ(),
                12, 0.35, 0.30, 0.35, 0.08);
    }

    private static void consumeItem(ServerPlayer player, Item item, int count) {
        int remaining = count;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && remaining > 0; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                int take = Math.min(remaining, st.getCount());
                st.shrink(take);
                remaining -= take;
            }
        }
    }
}
