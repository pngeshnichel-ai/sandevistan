package com.smi7i.sandevistan;

import java.util.Set;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetComponentsFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;

/**
 * Настройка генерации лута в ванильных сундуках структур и запечатанных «Кейсах Арасаки»:
 * - Обычные структуры (шахты, данжи, деревни, развалины порталов, храмы): Компоненты Ур. 1 и 2;
 * - Средние структуры (крепости, бастионы, особняки, аванпосты, подводные руины/клады): Компоненты Ур. 3 и 4;
 * - Эндгейм-структуры (Древний город, Города Края, Дворцы испытаний): Компоненты Ур. 5 + запечатанный «Кейс Арасаки»
 *   (при открытии кейса сервер проверяет CyberwareWorldState и может выдать ещё не найденный уникальный имплант Edgerunners).
 */
public final class CyberwareLootManager {
    private static final Set<ResourceKey<LootTable>> EARLY_TABLES = Set.of(
            BuiltInLootTables.ABANDONED_MINESHAFT,
            BuiltInLootTables.SIMPLE_DUNGEON,
            BuiltInLootTables.RUINED_PORTAL,
            BuiltInLootTables.DESERT_PYRAMID,
            BuiltInLootTables.JUNGLE_TEMPLE,
            BuiltInLootTables.SHIPWRECK_TREASURE,
            BuiltInLootTables.SHIPWRECK_SUPPLY,
            BuiltInLootTables.IGLOO_CHEST,
            BuiltInLootTables.VILLAGE_WEAPONSMITH,
            BuiltInLootTables.VILLAGE_TOOLSMITH,
            BuiltInLootTables.VILLAGE_ARMORER,
            BuiltInLootTables.VILLAGE_PLAINS_HOUSE,
            BuiltInLootTables.VILLAGE_DESERT_HOUSE,
            BuiltInLootTables.VILLAGE_SAVANNA_HOUSE,
            BuiltInLootTables.VILLAGE_SNOWY_HOUSE,
            BuiltInLootTables.VILLAGE_TAIGA_HOUSE
    );

    private static final Set<ResourceKey<LootTable>> MID_TABLES = Set.of(
            BuiltInLootTables.STRONGHOLD_CORRIDOR,
            BuiltInLootTables.STRONGHOLD_CROSSING,
            BuiltInLootTables.STRONGHOLD_LIBRARY,
            BuiltInLootTables.NETHER_BRIDGE,
            BuiltInLootTables.BASTION_TREASURE,
            BuiltInLootTables.BASTION_OTHER,
            BuiltInLootTables.BASTION_BRIDGE,
            BuiltInLootTables.BASTION_HOGLIN_STABLE,
            BuiltInLootTables.WOODLAND_MANSION,
            BuiltInLootTables.PILLAGER_OUTPOST,
            BuiltInLootTables.UNDERWATER_RUIN_BIG,
            BuiltInLootTables.UNDERWATER_RUIN_SMALL,
            BuiltInLootTables.BURIED_TREASURE
    );

    private static final Set<ResourceKey<LootTable>> ENDGAME_TABLES = Set.of(
            BuiltInLootTables.ANCIENT_CITY,
            BuiltInLootTables.ANCIENT_CITY_ICE_BOX,
            BuiltInLootTables.END_CITY_TREASURE,
            BuiltInLootTables.TRIAL_CHAMBERS_REWARD,
            BuiltInLootTables.TRIAL_CHAMBERS_REWARD_RARE,
            BuiltInLootTables.TRIAL_CHAMBERS_REWARD_UNIQUE,
            BuiltInLootTables.TRIAL_CHAMBERS_REWARD_OMINOUS,
            BuiltInLootTables.TRIAL_CHAMBERS_REWARD_OMINOUS_RARE,
            BuiltInLootTables.TRIAL_CHAMBERS_REWARD_OMINOUS_UNIQUE,
            BuiltInLootTables.TRIAL_CHAMBERS_SUPPLY,
            BuiltInLootTables.TRIAL_CHAMBERS_CORRIDOR
    );

    private CyberwareLootManager() {}

    public static void init() {
        LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
            if (!source.isBuiltin()) return;

            if (EARLY_TABLES.contains(key)) {
                // Компоненты Ур. 1 и 2
                tableBuilder.withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1.0F))
                        .when(LootItemRandomChanceCondition.randomChance(0.65F))
                        .add(LootItem.lootTableItem(ModItems.ITEM_COMPONENT_TIER1)
                                .setWeight(65)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(2.0F, 6.0F))))
                        .add(LootItem.lootTableItem(ModItems.ITEM_COMPONENT_TIER2)
                                .setWeight(35)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(1.0F, 4.0F)))));
            } else if (MID_TABLES.contains(key)) {
                // Компоненты Ур. 3 и 4 + редкий запечатанный кейс среднего тира
                tableBuilder.withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1.0F))
                        .when(LootItemRandomChanceCondition.randomChance(0.70F))
                        .add(LootItem.lootTableItem(ModItems.ITEM_COMPONENT_TIER3)
                                .setWeight(60)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(2.0F, 5.0F))))
                        .add(LootItem.lootTableItem(ModItems.ITEM_COMPONENT_TIER4)
                                .setWeight(40)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(1.0F, 3.0F)))));

                tableBuilder.withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1.0F))
                        .when(LootItemRandomChanceCondition.randomChance(0.14F))
                        .add(sealedArasakaCaseEntry(2)));
            } else if (ENDGAME_TABLES.contains(key)) {
                // Компоненты Ур. 5 + шанс запечатанного «Кейса Арасаки» с уникальным Edgerunners
                tableBuilder.withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1.0F))
                        .when(LootItemRandomChanceCondition.randomChance(0.75F))
                        .add(LootItem.lootTableItem(ModItems.ITEM_COMPONENT_TIER5)
                                .apply(SetItemCountFunction.setCount(UniformGenerator.between(2.0F, 5.0F)))));

                tableBuilder.withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1.0F))
                        .when(LootItemRandomChanceCondition.randomChance(0.32F))
                        .add(sealedArasakaCaseEntry(3)));
            }
        });
    }

    private static LootItem.Builder<?> sealedArasakaCaseEntry(int tier) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("arasaka_loot_tier", tier);
        return LootItem.lootTableItem(ModBlocks.ARASAKA_CASE_ITEM)
                .apply(SetComponentsFunction.setComponent(DataComponents.CUSTOM_DATA, CustomData.of(tag)));
    }
}
