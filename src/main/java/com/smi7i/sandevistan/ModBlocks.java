package com.smi7i.sandevistan;

import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/**
 * «Осколок неба» — из него сложены куски неба, упавшие после сверхновой «Сингулярности»: сверху ночное небо
 * со звёздами, снизу дневное с облаками, по бокам глитч. По ним можно ходить, их можно ломать (кирка, выпадает блок).
 */
public final class ModBlocks {
    public static final ResourceKey<Block> SKY_SHARD_KEY = ResourceKey.create(Registries.BLOCK, Sandevistan.id("sky_shard"));
    public static final Block SKY_SHARD = Registry.register(BuiltInRegistries.BLOCK, SKY_SHARD_KEY,
            new Block(BlockBehaviour.Properties.of().setId(SKY_SHARD_KEY).mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(1.2F, 3.0F).sound(SoundType.GLASS).lightLevel(state -> 7)));

    /** Тот же осколок, но перевёрнутый: сверху день, снизу ночь (кусок упал небом вверх). Выпадает обычный осколок. */
    public static final ResourceKey<Block> SKY_SHARD_FLIP_KEY = ResourceKey.create(Registries.BLOCK, Sandevistan.id("sky_shard_flip"));
    public static final Block SKY_SHARD_FLIP = Registry.register(BuiltInRegistries.BLOCK, SKY_SHARD_FLIP_KEY,
            new Block(BlockBehaviour.Properties.of().setId(SKY_SHARD_FLIP_KEY).mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(1.2F, 3.0F).sound(SoundType.GLASS).lightLevel(state -> 7)));

    public static final ResourceKey<Item> SKY_SHARD_ITEM_KEY = ResourceKey.create(Registries.ITEM, Sandevistan.id("sky_shard"));
    public static final Item SKY_SHARD_ITEM = Registry.register(BuiltInRegistries.ITEM, SKY_SHARD_ITEM_KEY,
            new BlockItem(SKY_SHARD, new Item.Properties().setId(SKY_SHARD_ITEM_KEY).useBlockDescriptionPrefix()));

    /** «Станция рипердока» — верстак для улучшения тиров киберимплантов (Ур. 1 -> 5++). */
    public static final ResourceKey<Block> RIPPERDOC_TABLE_KEY = ResourceKey.create(Registries.BLOCK, Sandevistan.id("ripperdoc_table"));
    public static final Block RIPPERDOC_TABLE = Registry.register(BuiltInRegistries.BLOCK, RIPPERDOC_TABLE_KEY,
            new RipperdocTableBlock(BlockBehaviour.Properties.of().setId(RIPPERDOC_TABLE_KEY)
                    .mapColor(MapColor.METAL).strength(2.5F, 6.0F).sound(SoundType.METAL).lightLevel(state -> 6)));

    public static final ResourceKey<Item> RIPPERDOC_TABLE_ITEM_KEY = ResourceKey.create(Registries.ITEM, Sandevistan.id("ripperdoc_table"));
    public static final Item RIPPERDOC_TABLE_ITEM = Registry.register(BuiltInRegistries.ITEM, RIPPERDOC_TABLE_ITEM_KEY,
            new BlockItem(RIPPERDOC_TABLE, new Item.Properties().setId(RIPPERDOC_TABLE_ITEM_KEY).useBlockDescriptionPrefix()));

    /** «Кейс Арасаки» (Arasaka Case) — плоский бронированный контейнер с анимированной крышкой. */
    public static final ResourceKey<Block> ARASAKA_CASE_KEY = ResourceKey.create(Registries.BLOCK, Sandevistan.id("arasaka_case"));
    public static final Block ARASAKA_CASE = Registry.register(BuiltInRegistries.BLOCK, ARASAKA_CASE_KEY,
            new ArasakaCaseBlock(BlockBehaviour.Properties.of().setId(ARASAKA_CASE_KEY)
                    .mapColor(MapColor.COLOR_BLACK).strength(2.5F, 8.0F).sound(SoundType.METAL).noOcclusion()));

    public static final ResourceKey<Item> ARASAKA_CASE_ITEM_KEY = ResourceKey.create(Registries.ITEM, Sandevistan.id("arasaka_case"));
    public static final Item ARASAKA_CASE_ITEM = Registry.register(BuiltInRegistries.ITEM, ARASAKA_CASE_ITEM_KEY,
            new BlockItem(ARASAKA_CASE, new Item.Properties().setId(ARASAKA_CASE_ITEM_KEY).stacksTo(1).useBlockDescriptionPrefix()));

    public static final BlockEntityType<ArasakaCaseBlockEntity> ARASAKA_CASE_BE = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            Sandevistan.id("arasaka_case"),
            new BlockEntityType<>(ArasakaCaseBlockEntity::new, Set.of(ARASAKA_CASE))
    );

    private ModBlocks() {}

    public static void init() {
        // Триггерит статическую инициализацию блоков; предмет добавлен в ModItems.CYBERWARE_TAB
    }
}
