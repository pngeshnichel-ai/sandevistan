package com.smi7i.sandevistan;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;

public class ModItems {
    public static final ResourceKey<Item> SANDEVISTAN_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("sandevistan"));

    public static final Item SANDEVISTAN = Registry.register(
            BuiltInRegistries.ITEM,
            SANDEVISTAN_KEY,
            new SandevistanItem(false, new Item.Properties().setId(SANDEVISTAN_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> SANDEVISTAN_DAVID_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("sandevistan_david"));

    public static final Item SANDEVISTAN_DAVID = Registry.register(
            BuiltInRegistries.ITEM,
            SANDEVISTAN_DAVID_KEY,
            new SandevistanItem(true, new Item.Properties().setId(SANDEVISTAN_DAVID_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> IMMUNOBLOCKER_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("immunoblocker"));

    public static final Item IMMUNOBLOCKER = Registry.register(
            BuiltInRegistries.ITEM,
            IMMUNOBLOCKER_KEY,
            new ImmunoblockerItem(new Item.Properties().setId(IMMUNOBLOCKER_KEY).stacksTo(16))
    );

    public static final ResourceKey<Item> KIROSHI_OPTICS_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("kiroshi_optics"));

    public static final Item KIROSHI_OPTICS = Registry.register(
            BuiltInRegistries.ITEM,
            KIROSHI_OPTICS_KEY,
            new KiroshiItem(KiroshiType.BASIC, new Item.Properties().setId(KIROSHI_OPTICS_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> KIROSHI_SENTRY_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("kiroshi_sentry"));

    public static final Item KIROSHI_SENTRY = Registry.register(
            BuiltInRegistries.ITEM,
            KIROSHI_SENTRY_KEY,
            new KiroshiItem(KiroshiType.SENTRY, new Item.Properties().setId(KIROSHI_SENTRY_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> KIROSHI_ORACLE_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("kiroshi_oracle"));

    public static final Item KIROSHI_ORACLE = Registry.register(
            BuiltInRegistries.ITEM,
            KIROSHI_ORACLE_KEY,
            new KiroshiItem(KiroshiType.ORACLE, new Item.Properties().setId(KIROSHI_ORACLE_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> KIROSHI_BASILISK_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("kiroshi_basilisk"));

    public static final Item KIROSHI_BASILISK = Registry.register(
            BuiltInRegistries.ITEM,
            KIROSHI_BASILISK_KEY,
            new KiroshiItem(KiroshiType.BASILISK, new Item.Properties().setId(KIROSHI_BASILISK_KEY).stacksTo(1))
    );


    public static void init() {
        // Распределение всех предметов и блоков мода по 3 внутренним подвкладкам творческого режима:
        // 1) «Киберимпланты» — стандартный хром (кроме Edgerunners)
        ModCreativeCategory.assign(SANDEVISTAN, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(CYBERDECK_PARALINE, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(CYBERDECK_RIPPLER, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(KIROSHI_OPTICS, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(KIROSHI_SENTRY, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(KIROSHI_ORACLE, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(KIROSHI_BASILISK, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(COGNITIVE_MESH, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(CARAPACE, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(NANO_PLATING, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(RAM_RECOUP, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(DENSE_MARROW, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(EPIMORPHIC_SKELETON, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(FORTIFIED_ANKLES, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(LEEROY_LIGAMENT_SYSTEM, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(MANTIS_BLADES, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(MANTIS_BLADES_THERMAL, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(MANTIS_BLADES_ELECTRIC, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(GORILLA_ARMS, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(GORILLA_ARMS_THERMAL, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(GORILLA_ARMS_ELECTRIC, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(MONOWIRE, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(MONOWIRE_THERMAL, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(MONOWIRE_ELECTRIC, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(PLS_PHYSICAL, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(PLS_THERMAL, ModCreativeCategory.CYBERWARE);
        ModCreativeCategory.assign(PLS_ELECTRIC, ModCreativeCategory.CYBERWARE);

        // 2) «Edgerunners» — Сандевистан Дэвида, ИИ-чип Капри, Ручная пушка Мейна и музыкальные пластинки по аниме
        ModCreativeCategory.assign(SANDEVISTAN_DAVID, ModCreativeCategory.EDGERUNNERS);
        ModCreativeCategory.assign(CYBERDECK_CAPRI, ModCreativeCategory.EDGERUNNERS);
        ModCreativeCategory.assign(PLS_MAINE, ModCreativeCategory.EDGERUNNERS);
        ModCreativeCategory.assign(MUSIC_DISC_YOU_CANT_RUN_FROM_ME, ModCreativeCategory.EDGERUNNERS);
        ModCreativeCategory.assign(MUSIC_DISC_WHOS_READY_FOR_TOMORROW, ModCreativeCategory.EDGERUNNERS);
        ModCreativeCategory.assign(MUSIC_DISC_I_REALLY_WANT_TO_STAY_AT_YOUR_HOUSE, ModCreativeCategory.EDGERUNNERS);
        ModCreativeCategory.assign(MUSIC_DISC_HIGH_FOREVER, ModCreativeCategory.EDGERUNNERS);
        ModCreativeCategory.assign(MUSIC_DISC_IN_LOVE_WITH_MYSELF, ModCreativeCategory.EDGERUNNERS);
        ModCreativeCategory.assign(MUSIC_DISC_DAJ_MI_JESZCZE_JEDNA_SZANSE, ModCreativeCategory.EDGERUNNERS);

        // 3) «Другое» — 5 уровней компонентов, Станция рипердока, Иммуноблокатор, Осколок неба и материалы
        ModCreativeCategory.assign(ITEM_COMPONENT_TIER1, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(ITEM_COMPONENT_TIER2, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(ITEM_COMPONENT_TIER3, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(ITEM_COMPONENT_TIER4, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(ITEM_COMPONENT_TIER5, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(ModBlocks.RIPPERDOC_TABLE_ITEM, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(ModBlocks.ARASAKA_CASE_ITEM, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(IMMUNOBLOCKER, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(MAXDOC_T1, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(MAXDOC_T2, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(MAXDOC_T3, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(BOUNCE_BACK_T1, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(BOUNCE_BACK_T2, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(BOUNCE_BACK_T3, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(KATANA, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(KATANA_SATORI, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(KATANA_BYAKKO, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(KATANA_THERMAL, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(NICOLA, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(BROSEPH, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(REAL_WATER, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(EEZYBEEF, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(SCOP_BURGER, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(NIGHT_CITY_RAMEN, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(ARASAKA_DISTRESS_BEACON, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(SMASHER_CYBER_CORE, ModCreativeCategory.EDGERUNNERS);
        ModCreativeCategory.assign(ModBlocks.SKY_SHARD_ITEM, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(MAELSTROM_GANGER_SPAWN_EGG, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(ARASAKA_OPERATIVE_SPAWN_EGG, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(CYBERPSYCHO_SPAWN_EGG, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(RIPPERDOC_NPC_SPAWN_EGG, ModCreativeCategory.MISC);
        ModCreativeCategory.assign(ADAM_SMASHER_SPAWN_EGG, ModCreativeCategory.EDGERUNNERS);

        // Добавляем катаны в ванильную вкладку Бой (Combat), а еду/напитки и ингаляторы — в Еду и напитки
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(entries -> {
            entries.accept(KATANA);
            entries.accept(KATANA_SATORI);
            entries.accept(KATANA_BYAKKO);
            entries.accept(KATANA_THERMAL);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> {
            entries.accept(MAXDOC_T1);
            entries.accept(MAXDOC_T2);
            entries.accept(MAXDOC_T3);
            entries.accept(BOUNCE_BACK_T1);
            entries.accept(BOUNCE_BACK_T2);
            entries.accept(BOUNCE_BACK_T3);
            entries.accept(NICOLA);
            entries.accept(BROSEPH);
            entries.accept(REAL_WATER);
            entries.accept(EEZYBEEF);
            entries.accept(SCOP_BURGER);
            entries.accept(NIGHT_CITY_RAMEN);
        });

        // Добавляем музыкальные пластинки также в ванильную вкладку Tools & Utilities
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
            entries.accept(MUSIC_DISC_YOU_CANT_RUN_FROM_ME);
            entries.accept(MUSIC_DISC_WHOS_READY_FOR_TOMORROW);
            entries.accept(MUSIC_DISC_I_REALLY_WANT_TO_STAY_AT_YOUR_HOUSE);
            entries.accept(MUSIC_DISC_HIGH_FOREVER);
            entries.accept(MUSIC_DISC_IN_LOVE_WITH_MYSELF);
            entries.accept(MUSIC_DISC_DAJ_MI_JESZCZE_JEDNA_SZANSE);
        });
    }
    public static final ResourceKey<Item> FORTIFIED_ANKLES_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("fortified_ankles"));

    public static final Item FORTIFIED_ANKLES = Registry.register(
            BuiltInRegistries.ITEM,
            FORTIFIED_ANKLES_KEY,

            new Item(new Item.Properties().setId(FORTIFIED_ANKLES_KEY).stacksTo(1))
    );
    public static final ResourceKey<Item> LEEROY_LIGAMENT_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("leeroy_ligament_system"));

    public static final Item LEEROY_LIGAMENT_SYSTEM = Registry.register(
            BuiltInRegistries.ITEM,
            LEEROY_LIGAMENT_KEY,
            new Item(new Item.Properties().setId(LEEROY_LIGAMENT_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> MANTIS_BLADES_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("mantis_blades"));

    public static final Item MANTIS_BLADES = Registry.register(
            BuiltInRegistries.ITEM,
            MANTIS_BLADES_KEY,
            new MantisBladesItem(MantisVariant.PHYSICAL, new Item.Properties().setId(MANTIS_BLADES_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> MANTIS_BLADES_THERMAL_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("mantis_blades_thermal"));

    public static final Item MANTIS_BLADES_THERMAL = Registry.register(
            BuiltInRegistries.ITEM,
            MANTIS_BLADES_THERMAL_KEY,
            new MantisBladesItem(MantisVariant.THERMAL, new Item.Properties().setId(MANTIS_BLADES_THERMAL_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> MANTIS_BLADES_ELECTRIC_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("mantis_blades_electric"));

    public static final Item MANTIS_BLADES_ELECTRIC = Registry.register(
            BuiltInRegistries.ITEM,
            MANTIS_BLADES_ELECTRIC_KEY,
            new MantisBladesItem(MantisVariant.ELECTRIC, new Item.Properties().setId(MANTIS_BLADES_ELECTRIC_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> GORILLA_ARMS_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("gorilla_arms"));

    public static final Item GORILLA_ARMS = Registry.register(
            BuiltInRegistries.ITEM,
            GORILLA_ARMS_KEY,
            new GorillaArmsItem(GorillaVariant.PHYSICAL, new Item.Properties().setId(GORILLA_ARMS_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> GORILLA_ARMS_THERMAL_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("gorilla_arms_thermal"));

    public static final Item GORILLA_ARMS_THERMAL = Registry.register(
            BuiltInRegistries.ITEM,
            GORILLA_ARMS_THERMAL_KEY,
            new GorillaArmsItem(GorillaVariant.THERMAL, new Item.Properties().setId(GORILLA_ARMS_THERMAL_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> GORILLA_ARMS_ELECTRIC_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("gorilla_arms_electric"));

    public static final Item GORILLA_ARMS_ELECTRIC = Registry.register(
            BuiltInRegistries.ITEM,
            GORILLA_ARMS_ELECTRIC_KEY,
            new GorillaArmsItem(GorillaVariant.ELECTRIC, new Item.Properties().setId(GORILLA_ARMS_ELECTRIC_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> MONOWIRE_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("monowire"));

    public static final Item MONOWIRE = Registry.register(
            BuiltInRegistries.ITEM,
            MONOWIRE_KEY,
            new MonowireItem(MonowireVariant.PHYSICAL, new Item.Properties().setId(MONOWIRE_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> MONOWIRE_THERMAL_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("monowire_thermal"));

    public static final Item MONOWIRE_THERMAL = Registry.register(
            BuiltInRegistries.ITEM,
            MONOWIRE_THERMAL_KEY,
            new MonowireItem(MonowireVariant.THERMAL, new Item.Properties().setId(MONOWIRE_THERMAL_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> MONOWIRE_ELECTRIC_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("monowire_electric"));

    public static final Item MONOWIRE_ELECTRIC = Registry.register(
            BuiltInRegistries.ITEM,
            MONOWIRE_ELECTRIC_KEY,
            new MonowireItem(MonowireVariant.ELECTRIC, new Item.Properties().setId(MONOWIRE_ELECTRIC_KEY).stacksTo(1))
    );

    // ===== Руки: Система запуска снарядов (PLS) + Культовая «Ручная пушка Мейна» =====
    public static final ResourceKey<Item> PLS_PHYSICAL_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("pls_physical"));
    public static final Item PLS_PHYSICAL = Registry.register(
            BuiltInRegistries.ITEM,
            PLS_PHYSICAL_KEY,
            new PlsItem(PlsVariant.PHYSICAL, new Item.Properties().setId(PLS_PHYSICAL_KEY).stacksTo(1).rarity(Rarity.RARE))
    );

    public static final ResourceKey<Item> PLS_THERMAL_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("pls_thermal"));
    public static final Item PLS_THERMAL = Registry.register(
            BuiltInRegistries.ITEM,
            PLS_THERMAL_KEY,
            new PlsItem(PlsVariant.THERMAL, new Item.Properties().setId(PLS_THERMAL_KEY).stacksTo(1).rarity(Rarity.RARE))
    );

    public static final ResourceKey<Item> PLS_ELECTRIC_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("pls_electric"));
    public static final Item PLS_ELECTRIC = Registry.register(
            BuiltInRegistries.ITEM,
            PLS_ELECTRIC_KEY,
            new PlsItem(PlsVariant.ELECTRIC, new Item.Properties().setId(PLS_ELECTRIC_KEY).stacksTo(1).rarity(Rarity.RARE))
    );

    public static final ResourceKey<Item> PLS_MAINE_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("pls_maine"));
    public static final Item PLS_MAINE = Registry.register(
            BuiltInRegistries.ITEM,
            PLS_MAINE_KEY,
            new PlsItem(PlsVariant.MAINE, new Item.Properties().setId(PLS_MAINE_KEY).stacksTo(1).rarity(Rarity.EPIC))
    );

    public static final ResourceKey<Item> CYBERDECK_PARALINE_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("cyberdeck_paraline"));

    public static final Item CYBERDECK_PARALINE = Registry.register(
            BuiltInRegistries.ITEM,
            CYBERDECK_PARALINE_KEY,
            new CyberdeckItem(CyberdeckTier.PARALINE, new Item.Properties().setId(CYBERDECK_PARALINE_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> CYBERDECK_RIPPLER_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("cyberdeck_rippler"));

    public static final Item CYBERDECK_RIPPLER = Registry.register(
            BuiltInRegistries.ITEM,
            CYBERDECK_RIPPLER_KEY,
            new CyberdeckItem(CyberdeckTier.RIPPLER, new Item.Properties().setId(CYBERDECK_RIPPLER_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> CYBERDECK_CAPRI_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("cyberdeck_capri"));

    public static final Item CYBERDECK_CAPRI = Registry.register(
            BuiltInRegistries.ITEM,
            CYBERDECK_CAPRI_KEY,
            new CyberdeckItem(CyberdeckTier.CAPRI, new Item.Properties().setId(CYBERDECK_CAPRI_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> COGNITIVE_MESH_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("cognitive_mesh"));

    public static final Item COGNITIVE_MESH = Registry.register(
            BuiltInRegistries.ITEM,
            COGNITIVE_MESH_KEY,
            new SkinImplantItem(SkinImplantType.COGNITIVE_MESH, new Item.Properties().setId(COGNITIVE_MESH_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> CARAPACE_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("carapace"));

    public static final Item CARAPACE = Registry.register(
            BuiltInRegistries.ITEM,
            CARAPACE_KEY,
            new SkinImplantItem(SkinImplantType.CARAPACE, new Item.Properties().setId(CARAPACE_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> NANO_PLATING_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("nano_plating"));

    public static final Item NANO_PLATING = Registry.register(
            BuiltInRegistries.ITEM,
            NANO_PLATING_KEY,
            new SkinImplantItem(SkinImplantType.NANO_PLATING, new Item.Properties().setId(NANO_PLATING_KEY).stacksTo(1))
    );

    // ===== Скелет (Skeleton): 3 импланта под билды (Нетраннер / Клинки / Тяжёлый мили) =====
    public static final ResourceKey<Item> RAM_RECOUP_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("ram_recoup"));

    public static final Item RAM_RECOUP = Registry.register(
            BuiltInRegistries.ITEM,
            RAM_RECOUP_KEY,
            new SkeletonImplantItem(SkeletonImplantType.RAM_RECOUP, new Item.Properties().setId(RAM_RECOUP_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> DENSE_MARROW_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("dense_marrow"));

    public static final Item DENSE_MARROW = Registry.register(
            BuiltInRegistries.ITEM,
            DENSE_MARROW_KEY,
            new SkeletonImplantItem(SkeletonImplantType.DENSE_MARROW, new Item.Properties().setId(DENSE_MARROW_KEY).stacksTo(1))
    );

    public static final ResourceKey<Item> EPIMORPHIC_SKELETON_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("epimorphic_skeleton"));

    public static final Item EPIMORPHIC_SKELETON = Registry.register(
            BuiltInRegistries.ITEM,
            EPIMORPHIC_SKELETON_KEY,
            new SkeletonImplantItem(SkeletonImplantType.EPIMORPHIC_SKELETON, new Item.Properties().setId(EPIMORPHIC_SKELETON_KEY).stacksTo(1))
    );

    // ===== Компоненты предметов (Уровни 1–5) для улучшения киберимплантов у Рипера =====
    public static final ResourceKey<Item> ITEM_COMPONENT_TIER1_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("item_component_tier1"));
    public static final Item ITEM_COMPONENT_TIER1 = Registry.register(
            BuiltInRegistries.ITEM, ITEM_COMPONENT_TIER1_KEY,
            new Item(new Item.Properties().setId(ITEM_COMPONENT_TIER1_KEY).stacksTo(64).rarity(Rarity.COMMON))
    );

    public static final ResourceKey<Item> ITEM_COMPONENT_TIER2_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("item_component_tier2"));
    public static final Item ITEM_COMPONENT_TIER2 = Registry.register(
            BuiltInRegistries.ITEM, ITEM_COMPONENT_TIER2_KEY,
            new Item(new Item.Properties().setId(ITEM_COMPONENT_TIER2_KEY).stacksTo(64).rarity(Rarity.UNCOMMON))
    );

    public static final ResourceKey<Item> ITEM_COMPONENT_TIER3_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("item_component_tier3"));
    public static final Item ITEM_COMPONENT_TIER3 = Registry.register(
            BuiltInRegistries.ITEM, ITEM_COMPONENT_TIER3_KEY,
            new Item(new Item.Properties().setId(ITEM_COMPONENT_TIER3_KEY).stacksTo(64).rarity(Rarity.RARE))
    );

    public static final ResourceKey<Item> ITEM_COMPONENT_TIER4_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("item_component_tier4"));
    public static final Item ITEM_COMPONENT_TIER4 = Registry.register(
            BuiltInRegistries.ITEM, ITEM_COMPONENT_TIER4_KEY,
            new Item(new Item.Properties().setId(ITEM_COMPONENT_TIER4_KEY).stacksTo(64).rarity(Rarity.EPIC))
    );

    public static final ResourceKey<Item> ITEM_COMPONENT_TIER5_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("item_component_tier5"));
    public static final Item ITEM_COMPONENT_TIER5 = Registry.register(
            BuiltInRegistries.ITEM, ITEM_COMPONENT_TIER5_KEY,
            new Item(new Item.Properties().setId(ITEM_COMPONENT_TIER5_KEY).stacksTo(64).rarity(Rarity.EPIC))
    );

    // ===== Музыкальные пластинки (Cyberpunk 2077 / Edgerunners) =====
    public static final ResourceKey<JukeboxSong> SONG_YOU_CANT_RUN_FROM_ME =
            ResourceKey.create(Registries.JUKEBOX_SONG, Sandevistan.id("you_cant_run_from_me"));
    public static final ResourceKey<JukeboxSong> SONG_WHOS_READY_FOR_TOMORROW =
            ResourceKey.create(Registries.JUKEBOX_SONG, Sandevistan.id("whos_ready_for_tomorrow"));
    public static final ResourceKey<JukeboxSong> SONG_I_REALLY_WANT_TO_STAY_AT_YOUR_HOUSE =
            ResourceKey.create(Registries.JUKEBOX_SONG, Sandevistan.id("i_really_want_to_stay_at_your_house"));
    public static final ResourceKey<JukeboxSong> SONG_HIGH_FOREVER =
            ResourceKey.create(Registries.JUKEBOX_SONG, Sandevistan.id("high_forever"));
    public static final ResourceKey<JukeboxSong> SONG_IN_LOVE_WITH_MYSELF =
            ResourceKey.create(Registries.JUKEBOX_SONG, Sandevistan.id("in_love_with_myself"));
    public static final ResourceKey<JukeboxSong> SONG_DAJ_MI_JESZCZE_JEDNA_SZANSE =
            ResourceKey.create(Registries.JUKEBOX_SONG, Sandevistan.id("daj_mi_jeszcze_jedna_szanse"));

    public static final Item MUSIC_DISC_YOU_CANT_RUN_FROM_ME = registerMusicDisc(
            "music_disc_you_cant_run_from_me", SONG_YOU_CANT_RUN_FROM_ME);
    public static final Item MUSIC_DISC_WHOS_READY_FOR_TOMORROW = registerMusicDisc(
            "music_disc_whos_ready_for_tomorrow", SONG_WHOS_READY_FOR_TOMORROW);
    public static final Item MUSIC_DISC_I_REALLY_WANT_TO_STAY_AT_YOUR_HOUSE = registerMusicDisc(
            "music_disc_i_really_want_to_stay_at_your_house", SONG_I_REALLY_WANT_TO_STAY_AT_YOUR_HOUSE);
    public static final Item MUSIC_DISC_HIGH_FOREVER = registerMusicDisc(
            "music_disc_high_forever", SONG_HIGH_FOREVER);
    public static final Item MUSIC_DISC_IN_LOVE_WITH_MYSELF = registerMusicDisc(
            "music_disc_in_love_with_myself", SONG_IN_LOVE_WITH_MYSELF);
    public static final Item MUSIC_DISC_DAJ_MI_JESZCZE_JEDNA_SZANSE = registerMusicDisc(
            "music_disc_daj_mi_jeszcze_jedna_szanse", SONG_DAJ_MI_JESZCZE_JEDNA_SZANSE);

    private static Item registerMusicDisc(String id, ResourceKey<JukeboxSong> songKey) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Sandevistan.id(id));
        return Registry.register(
                BuiltInRegistries.ITEM,
                key,
                new Item(new Item.Properties().setId(key).stacksTo(1).rarity(Rarity.RARE).jukeboxPlayable(songKey))
        );
    }

    // ===== Лечебные ингаляторы («Максдок» и «Отскок», Тиры 1–3) для быстрого слота [X] =====
    public static final Item MAXDOC_T1 = registerInhaler(InhalerType.MAXDOC_T1, Rarity.COMMON);
    public static final Item MAXDOC_T2 = registerInhaler(InhalerType.MAXDOC_T2, Rarity.UNCOMMON);
    public static final Item MAXDOC_T3 = registerInhaler(InhalerType.MAXDOC_T3, Rarity.RARE);
    public static final Item BOUNCE_BACK_T1 = registerInhaler(InhalerType.BOUNCE_BACK_T1, Rarity.COMMON);
    public static final Item BOUNCE_BACK_T2 = registerInhaler(InhalerType.BOUNCE_BACK_T2, Rarity.UNCOMMON);
    public static final Item BOUNCE_BACK_T3 = registerInhaler(InhalerType.BOUNCE_BACK_T3, Rarity.RARE);

    private static Item registerInhaler(InhalerType type, Rarity rarity) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Sandevistan.id(type.itemId));
        return Registry.register(
                BuiltInRegistries.ITEM,
                key,
                new InhalerItem(type, new Item.Properties().setId(key).stacksTo(16).rarity(rarity))
        );
    }

    // ===== Катаны (обычная + 3 культовые: Сатори, Бякко, Термокатана) =====
    public static final Item KATANA = registerKatana(KatanaType.REGULAR, Rarity.UNCOMMON);
    public static final Item KATANA_SATORI = registerKatana(KatanaType.SATORI, Rarity.EPIC);
    public static final Item KATANA_BYAKKO = registerKatana(KatanaType.BYAKKO, Rarity.EPIC);
    public static final Item KATANA_THERMAL = registerKatana(KatanaType.THERMAL, Rarity.EPIC);

    private static Item registerKatana(KatanaType type, Rarity rarity) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Sandevistan.id(type.itemId));
        return Registry.register(
                BuiltInRegistries.ITEM,
                key,
                new KatanaItem(type, new Item.Properties().setId(key)
                        .sword(ToolMaterial.DIAMOND, type.damageBonus, type.attackSpeedMod)
                        .rarity(rarity))
        );
    }

    // ===== Уличная еда и напитки Найт-Сити =====
    public static final Item NICOLA = registerNightCityFood(NightCityFoodType.NICOLA);
    public static final Item BROSEPH = registerNightCityFood(NightCityFoodType.BROSEPH);
    public static final Item REAL_WATER = registerNightCityFood(NightCityFoodType.REAL_WATER);
    public static final Item EEZYBEEF = registerNightCityFood(NightCityFoodType.EEZYBEEF);
    public static final Item SCOP_BURGER = registerNightCityFood(NightCityFoodType.SCOP_BURGER);
    public static final Item NIGHT_CITY_RAMEN = registerNightCityFood(NightCityFoodType.NIGHT_CITY_RAMEN);

    private static Item registerNightCityFood(NightCityFoodType type) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Sandevistan.id(type.itemId));
        return Registry.register(
                BuiltInRegistries.ITEM,
                key,
                new NightCityFoodItem(type, new Item.Properties().setId(key))
        );
    }

    // ===== Финальный босс Адам Смэшер: Маяк бедствия Арасаки и Ядро киберскелета =====
    public static final ResourceKey<Item> ARASAKA_DISTRESS_BEACON_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("arasaka_distress_beacon"));
    public static final Item ARASAKA_DISTRESS_BEACON = Registry.register(
            BuiltInRegistries.ITEM,
            ARASAKA_DISTRESS_BEACON_KEY,
            new ArasakaDistressBeaconItem(new Item.Properties().setId(ARASAKA_DISTRESS_BEACON_KEY).stacksTo(4).rarity(Rarity.EPIC))
    );

    public static final ResourceKey<Item> SMASHER_CYBER_CORE_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("smasher_cyber_core"));
    public static final Item SMASHER_CYBER_CORE = Registry.register(
            BuiltInRegistries.ITEM,
            SMASHER_CYBER_CORE_KEY,
            new SmasherCyberCoreItem(new Item.Properties().setId(SMASHER_CYBER_CORE_KEY).stacksTo(1).rarity(Rarity.EPIC))
    );

    public static final ResourceKey<Item> ADAM_SMASHER_SPAWN_EGG_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("adam_smasher_spawn_egg"));
    public static final Item ADAM_SMASHER_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            ADAM_SMASHER_SPAWN_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(ADAM_SMASHER_SPAWN_EGG_KEY)
                    .spawnEgg(com.smi7i.sandevistan.mob.ModEntities.ADAM_SMASHER))
    );

    // ===== Яйца призыва мобов Cyberpunk 2077 (подвкладка «Другое») =====
    public static final ResourceKey<Item> MAELSTROM_GANGER_SPAWN_EGG_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("maelstrom_ganger_spawn_egg"));
    public static final Item MAELSTROM_GANGER_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            MAELSTROM_GANGER_SPAWN_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(MAELSTROM_GANGER_SPAWN_EGG_KEY)
                    .spawnEgg(com.smi7i.sandevistan.mob.ModEntities.MAELSTROM_GANGER))
    );

    public static final ResourceKey<Item> ARASAKA_OPERATIVE_SPAWN_EGG_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("arasaka_operative_spawn_egg"));
    public static final Item ARASAKA_OPERATIVE_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            ARASAKA_OPERATIVE_SPAWN_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(ARASAKA_OPERATIVE_SPAWN_EGG_KEY)
                    .spawnEgg(com.smi7i.sandevistan.mob.ModEntities.ARASAKA_OPERATIVE))
    );

    public static final ResourceKey<Item> CYBERPSYCHO_SPAWN_EGG_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("cyberpsycho_spawn_egg"));
    public static final Item CYBERPSYCHO_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            CYBERPSYCHO_SPAWN_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(CYBERPSYCHO_SPAWN_EGG_KEY)
                    .spawnEgg(com.smi7i.sandevistan.mob.ModEntities.CYBERPSYCHO))
    );

    public static final ResourceKey<Item> RIPPERDOC_NPC_SPAWN_EGG_KEY =
            ResourceKey.create(Registries.ITEM, Sandevistan.id("ripperdoc_npc_spawn_egg"));
    public static final Item RIPPERDOC_NPC_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            RIPPERDOC_NPC_SPAWN_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(RIPPERDOC_NPC_SPAWN_EGG_KEY)
                    .spawnEgg(com.smi7i.sandevistan.mob.ModEntities.RIPPERDOC_NPC))
    );

    public static final ResourceKey<CreativeModeTab> CYBERWARE_TAB_KEY =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, Sandevistan.id("cyberware"));

    public static final CreativeModeTab CYBERWARE_TAB = Registry.register(
            BuiltInRegistries.CREATIVE_MODE_TAB,
            CYBERWARE_TAB_KEY,
            FabricCreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.sandevistan.cyberware"))
                    .icon(() -> new ItemStack(SANDEVISTAN))
                    .displayItems((parameters, output) -> {
                        // Операционная система (Спина)
                        output.accept(SANDEVISTAN);
                        output.accept(SANDEVISTAN_DAVID);
                        output.accept(CYBERDECK_PARALINE);
                        output.accept(CYBERDECK_RIPPLER);
                        output.accept(CYBERDECK_CAPRI);
                        // Оптика (Голова)
                        output.accept(KIROSHI_OPTICS);
                        output.accept(KIROSHI_SENTRY);
                        output.accept(KIROSHI_ORACLE);
                        output.accept(KIROSHI_BASILISK);
                        // Кожа (Броня)
                        output.accept(COGNITIVE_MESH);
                        output.accept(CARAPACE);
                        output.accept(NANO_PLATING);
                        // Скелет
                        output.accept(RAM_RECOUP);
                        output.accept(DENSE_MARROW);
                        output.accept(EPIMORPHIC_SKELETON);
                        // Ноги
                        output.accept(FORTIFIED_ANKLES);
                        output.accept(LEEROY_LIGAMENT_SYSTEM);
                        // Руки — Клинки богомола
                        output.accept(MANTIS_BLADES);
                        output.accept(MANTIS_BLADES_THERMAL);
                        output.accept(MANTIS_BLADES_ELECTRIC);
                        // Руки — Руки гориллы
                        output.accept(GORILLA_ARMS);
                        output.accept(GORILLA_ARMS_THERMAL);
                        output.accept(GORILLA_ARMS_ELECTRIC);
                        // Руки — Моноструна
                        output.accept(MONOWIRE);
                        output.accept(MONOWIRE_THERMAL);
                        output.accept(MONOWIRE_ELECTRIC);
                        // Руки — Система запуска снарядов (PLS) и Ручная пушка Мейна
                        output.accept(PLS_PHYSICAL);
                        output.accept(PLS_THERMAL);
                        output.accept(PLS_ELECTRIC);
                        output.accept(PLS_MAINE);
                        // Компоненты предметов (Уровни 1–5) и Станция рипердока
                        output.accept(ITEM_COMPONENT_TIER1);
                        output.accept(ITEM_COMPONENT_TIER2);
                        output.accept(ITEM_COMPONENT_TIER3);
                        output.accept(ITEM_COMPONENT_TIER4);
                        output.accept(ITEM_COMPONENT_TIER5);
                        output.accept(ModBlocks.RIPPERDOC_TABLE_ITEM);
                        output.accept(ModBlocks.ARASAKA_CASE_ITEM);
                        // Расходники, ингаляторы, катаны, еда Найт-Сити, блоки и яйца призыва
                        output.accept(IMMUNOBLOCKER);
                        output.accept(MAXDOC_T1);
                        output.accept(MAXDOC_T2);
                        output.accept(MAXDOC_T3);
                        output.accept(BOUNCE_BACK_T1);
                        output.accept(BOUNCE_BACK_T2);
                        output.accept(BOUNCE_BACK_T3);
                        output.accept(KATANA);
                        output.accept(KATANA_SATORI);
                        output.accept(KATANA_BYAKKO);
                        output.accept(KATANA_THERMAL);
                        output.accept(NICOLA);
                        output.accept(BROSEPH);
                        output.accept(REAL_WATER);
                        output.accept(EEZYBEEF);
                        output.accept(SCOP_BURGER);
                        output.accept(NIGHT_CITY_RAMEN);
                        output.accept(ARASAKA_DISTRESS_BEACON);
                        output.accept(SMASHER_CYBER_CORE);
                        output.accept(ModBlocks.SKY_SHARD_ITEM);
                        output.accept(MAELSTROM_GANGER_SPAWN_EGG);
                        output.accept(ARASAKA_OPERATIVE_SPAWN_EGG);
                        output.accept(CYBERPSYCHO_SPAWN_EGG);
                        output.accept(RIPPERDOC_NPC_SPAWN_EGG);
                        output.accept(ADAM_SMASHER_SPAWN_EGG);
                        // Музыкальные пластинки (Cyberpunk 2077 / Edgerunners)
                        output.accept(MUSIC_DISC_YOU_CANT_RUN_FROM_ME);
                        output.accept(MUSIC_DISC_WHOS_READY_FOR_TOMORROW);
                        output.accept(MUSIC_DISC_I_REALLY_WANT_TO_STAY_AT_YOUR_HOUSE);
                        output.accept(MUSIC_DISC_HIGH_FOREVER);
                        output.accept(MUSIC_DISC_IN_LOVE_WITH_MYSELF);
                        output.accept(MUSIC_DISC_DAJ_MI_JESZCZE_JEDNA_SZANSE);
                    })
                    .build()
    );
}