package com.smi7i.sandevistan.mob;

import com.smi7i.sandevistan.Sandevistan;
import java.util.List;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Регистрация всех 4 мобов Cyberpunk 2077 (v1.0) и энергоснаряда Арасаки:
 * - Бандит «Мальстрём» (Maelstrom Ganger)
 * - Боец «Арасаки» (Arasaka Operative) + энергоимпульс (Arasaka Bolt)
 * - Киберпсих (Cyberpsycho — редкий мини-босс)
 * - Рипердок (Ripperdoc NPC — мирный кибер-врач в деревнях)
 */
public final class ModEntities {
    public static final ResourceKey<EntityType<?>> MAELSTROM_GANGER_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Sandevistan.id("maelstrom_ganger"));
    public static final EntityType<MaelstromGangerEntity> MAELSTROM_GANGER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            MAELSTROM_GANGER_KEY,
            EntityType.Builder.of(MaelstromGangerEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(48)
                    .build(MAELSTROM_GANGER_KEY)
    );

    public static final ResourceKey<EntityType<?>> ARASAKA_OPERATIVE_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Sandevistan.id("arasaka_operative"));
    public static final EntityType<ArasakaOperativeEntity> ARASAKA_OPERATIVE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ARASAKA_OPERATIVE_KEY,
            EntityType.Builder.of(ArasakaOperativeEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(56)
                    .build(ARASAKA_OPERATIVE_KEY)
    );

    public static final ResourceKey<EntityType<?>> CYBERPSYCHO_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Sandevistan.id("cyberpsycho"));
    public static final EntityType<CyberpsychoEntity> CYBERPSYCHO = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            CYBERPSYCHO_KEY,
            EntityType.Builder.of(CyberpsychoEntity::new, MobCategory.MONSTER)
                    .sized(0.65F, 2.02F)
                    .clientTrackingRange(64)
                    .build(CYBERPSYCHO_KEY)
    );

    public static final ResourceKey<EntityType<?>> RIPPERDOC_NPC_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Sandevistan.id("ripperdoc_npc"));
    public static final EntityType<RipperdocNpcEntity> RIPPERDOC_NPC = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            RIPPERDOC_NPC_KEY,
            EntityType.Builder.of(RipperdocNpcEntity::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(48)
                    .build(RIPPERDOC_NPC_KEY)
    );

    public static final ResourceKey<EntityType<?>> ARASAKA_BOLT_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Sandevistan.id("arasaka_bolt"));
    public static final EntityType<ArasakaBoltEntity> ARASAKA_BOLT = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ARASAKA_BOLT_KEY,
            EntityType.Builder.<ArasakaBoltEntity>of(ArasakaBoltEntity::new, MobCategory.MISC)
                    .sized(0.28F, 0.28F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build(ARASAKA_BOLT_KEY)
    );

    public static final ResourceKey<EntityType<?>> ADAM_SMASHER_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Sandevistan.id("adam_smasher"));
    public static final EntityType<AdamSmasherEntity> ADAM_SMASHER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ADAM_SMASHER_KEY,
            EntityType.Builder.of(AdamSmasherEntity::new, MobCategory.MONSTER)
                    .sized(1.45F, 3.05F)
                    .clientTrackingRange(96)
                    .build(ADAM_SMASHER_KEY)
    );

    public static final ResourceKey<EntityType<?>> SMASHER_MISSILE_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Sandevistan.id("smasher_missile"));
    public static final EntityType<SmasherMissileEntity> SMASHER_MISSILE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            SMASHER_MISSILE_KEY,
            EntityType.Builder.<SmasherMissileEntity>of(SmasherMissileEntity::new, MobCategory.MISC)
                    .sized(0.32F, 0.32F)
                    .clientTrackingRange(80)
                    .updateInterval(1)
                    .build(SMASHER_MISSILE_KEY)
    );

    private ModEntities() {}

    public static void init() {
        FabricDefaultAttributeRegistry.register(MAELSTROM_GANGER, MaelstromGangerEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(ARASAKA_OPERATIVE, ArasakaOperativeEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(CYBERPSYCHO, CyberpsychoEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(RIPPERDOC_NPC, RipperdocNpcEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(ADAM_SMASHER, AdamSmasherEntity.createAttributes());
        AdamSmasherEntity.initEvents();

        // Правила размещения при естественном спавне
        SpawnPlacements.register(
                MAELSTROM_GANGER,
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Monster::checkMonsterSpawnRules
        );
        SpawnPlacements.register(
                ARASAKA_OPERATIVE,
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                ArasakaOperativeEntity::checkArasakaSpawnRules
        );
        SpawnPlacements.register(
                CYBERPSYCHO,
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                CyberpsychoEntity::checkCyberpsychoSpawnRules
        );

        // 1. Бандиты «Мальстрём»: спавн ночью и в пещерах по всему Верхнему миру группами 1–3
        BiomeModifications.addSpawn(
                BiomeSelectors.foundInOverworld(),
                MobCategory.MONSTER,
                MAELSTROM_GANGER,
                22, 1, 3
        );

        // 2. Бойцы «Арасаки»: редкий спавн в Верхнем мире (основные отряды — охрана Кейсов Арасаки)
        BiomeModifications.addSpawn(
                BiomeSelectors.foundInOverworld(),
                MobCategory.MONSTER,
                ARASAKA_OPERATIVE,
                4, 1, 2
        );

        // 3. Киберпсих: редкий мини-босс в пустынях, саваннах, столовых горах и подземных пещерах/окрестностях данжей
        BiomeModifications.addSpawn(
                BiomeSelectors.includeByKey(
                        Biomes.DESERT,
                        Biomes.SAVANNA,
                        Biomes.SAVANNA_PLATEAU,
                        Biomes.WINDSWEPT_SAVANNA,
                        Biomes.BADLANDS,
                        Biomes.ERODED_BADLANDS,
                        Biomes.WOODED_BADLANDS,
                        Biomes.DRIPSTONE_CAVES,
                        Biomes.LUSH_CAVES
                ),
                MobCategory.MONSTER,
                CYBERPSYCHO,
                2, 1, 1
        );

        // 4. Рипердок: автоматически появляется в обычных деревнях рядом с жителями (1 Рипердок на деревню)
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!(entity instanceof Villager villager)) return;
            if (world.dimension() != Level.OVERWORLD) return;
            if (villager.isBaby()) return;
            trySpawnVillageRipperdoc(world, villager);
        });
    }

    private static void trySpawnVillageRipperdoc(ServerLevel level, Villager anchor) {
        BlockPos pos = anchor.blockPosition();
        // Если рядом в радиусе 56 блоков уже есть Рипердок — не дублируем
        AABB checkBox = new AABB(pos).inflate(56.0, 24.0, 56.0);
        if (!level.getEntitiesOfClass(RipperdocNpcEntity.class, checkBox).isEmpty()) {
            return;
        }
        // Проверяем, что это настоящая деревня (минимум 3 жителя поблизости)
        List<Villager> villagers = level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(32.0, 16.0, 32.0));
        if (villagers.size() < 3) {
            return;
        }

        // Ищем безопасную точку на поверхности рядом с жителем
        RandomSource rand = level.getRandom();
        for (int attempt = 0; attempt < 10; attempt++) {
            int ox = pos.getX() + rand.nextInt(11) - 5;
            int oz = pos.getZ() + rand.nextInt(11) - 5;
            int oy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ox, oz);
            BlockPos spawnPos = new BlockPos(ox, oy, oz);
            if (!level.getBlockState(spawnPos.below()).isSolidRender()) continue;
            if (!level.getBlockState(spawnPos).isAir() || !level.getBlockState(spawnPos.above()).isAir()) continue;

            RipperdocNpcEntity ripper = RIPPERDOC_NPC.create(level, EntitySpawnReason.STRUCTURE);
            if (ripper == null) return;
            ripper.setPos(ox + 0.5, oy, oz + 0.5);
            ripper.setYRot(rand.nextFloat() * 360.0F);
            ripper.setPersistenceRequired();
            ripper.finalizeSpawn(level, level.getCurrentDifficultyAt(spawnPos), EntitySpawnReason.STRUCTURE, null);
            level.addFreshEntity(ripper);
            return;
        }
    }

    /**
     * Спавнит обязательную охрану из 1–2 бойцов «Арасаки» рядом со сгенерированным «Кейсом Арасаки».
     */
    public static void spawnArasakaGuards(ServerLevel level, BlockPos center, RandomSource rand) {
        int count = 1 + rand.nextInt(2); // 1–2 бойца
        for (int i = 0; i < count; i++) {
            double angle = (i * Math.PI) + rand.nextDouble() * 1.4;
            double dist = 2.4 + rand.nextDouble() * 2.2;
            int gx = center.getX() + (int) Math.round(Math.cos(angle) * dist);
            int gz = center.getZ() + (int) Math.round(Math.sin(angle) * dist);
            int gy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, gx, gz);
            if (Math.abs(gy - center.getY()) > 6) {
                gy = center.getY();
            }

            ArasakaOperativeEntity guard = ARASAKA_OPERATIVE.create(level, EntitySpawnReason.STRUCTURE);
            if (guard == null) continue;
            guard.setPos(gx + 0.5, gy, gz + 0.5);
            guard.setYRot(rand.nextFloat() * 360.0F);
            guard.setPersistenceRequired();
            guard.finalizeSpawn(level, level.getCurrentDifficultyAt(new BlockPos(gx, gy, gz)), EntitySpawnReason.STRUCTURE, null);
            level.addFreshEntity(guard);
        }
    }
}
