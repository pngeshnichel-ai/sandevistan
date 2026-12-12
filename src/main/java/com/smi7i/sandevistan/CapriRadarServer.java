package com.smi7i.sandevistan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Оптимизированный серверный радар-поисковик ИИ-чипа «Капри»:
 * сканирует ТОЛЬКО загруженные чанки вокруг игрока (радиус 12..44 блоков) с жёстким лимитом результатов,
 * поддерживая руды, сундуки/контейнеры, спавнеры, редстоун/ТНТ и сущностей (врагов или конкретных мобов).
 */
public final class CapriRadarServer {
    private static final int MIN_RADIUS = 12;
    private static final int DEFAULT_RADIUS = 32;
    private static final int MAX_RADIUS = 44;
    private static final int MAX_BLOCKS = 64;
    private static final int MAX_ENTITIES = 32;
    private static final long COOLDOWN_MS = 1800L;

    private static final Map<UUID, Long> LAST_SCAN_MS = new HashMap<>();

    private CapriRadarServer() {}

    public static void init() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                LAST_SCAN_MS.remove(handler.player.getUUID()));
    }

    public static void handleRequest(ServerPlayer player, CapriRadarRequestPayload payload) {
        if (player == null || !CyberdeckServer.hasCapri(player)) return;

        long now = System.currentTimeMillis();
        long prev = LAST_SCAN_MS.getOrDefault(player.getUUID(), 0L);
        if (now - prev < COOLDOWN_MS) return;
        LAST_SCAN_MS.put(player.getUUID(), now);

        String raw = payload.query() == null ? "" : payload.query().trim().toLowerCase(Locale.ROOT);
        if (raw.isEmpty()) raw = "ores";
        int radius = payload.radius() <= 0 ? DEFAULT_RADIUS : Mth.clamp(payload.radius(), MIN_RADIUS, MAX_RADIUS);

        ServerLevel level = player.level();
        BlockPos origin = player.blockPosition();

        // Определяем тип цели: сущности или блоки
        ScanSpec spec = resolveSpec(raw);
        List<BlockPos> foundBlocks = new ArrayList<>();
        List<Integer> foundEntities = new ArrayList<>();

        if (spec.entityFilter != null) {
            AABB box = player.getBoundingBox().inflate(radius);
            List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e != player && e.isAlive() && !e.isSpectator() && spec.entityFilter.test(e));
            list.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));
            for (int i = 0; i < Math.min(MAX_ENTITIES, list.size()); i++) {
                foundEntities.add(list.get(i).getId());
            }
        }

        if (spec.blockFilter != null) {
            scanLoadedChunks(level, origin, radius, spec.blockFilter, foundBlocks);
            foundBlocks.sort(Comparator.comparingDouble(p -> p.distSqr(origin)));
            if (foundBlocks.size() > MAX_BLOCKS) {
                foundBlocks = new ArrayList<>(foundBlocks.subList(0, MAX_BLOCKS));
            }
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.35F, 1.75F);

        ServerPlayNetworking.send(player, new CapriRadarResultPayload(
                spec.label, spec.colorRgb, radius, foundBlocks, foundEntities));
    }

    private static void scanLoadedChunks(ServerLevel level, BlockPos origin, int radius,
                                         BlockMatch filter, List<BlockPos> out) {
        int ox = origin.getX();
        int oy = origin.getY();
        int oz = origin.getZ();
        int minY = Math.max(level.getMinY(), oy - Math.min(radius, 28));
        int maxY = Math.min(level.getMaxY() - 1, oy + Math.min(radius, 28));
        int rSq = radius * radius;

        int minChunkX = (ox - radius) >> 4;
        int maxChunkX = (ox + radius) >> 4;
        int minChunkZ = (oz - radius) >> 4;
        int maxChunkZ = (oz + radius) >> 4;

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                int xStart = Math.max(ox - radius, cx << 4);
                int xEnd = Math.min(ox + radius, (cx << 4) + 15);
                int zStart = Math.max(oz - radius, cz << 4);
                int zEnd = Math.min(oz + radius, (cz << 4) + 15);

                for (int x = xStart; x <= xEnd; x++) {
                    int dx = x - ox;
                    int dxSq = dx * dx;
                    for (int z = zStart; z <= zEnd; z++) {
                        int dz = z - oz;
                        int horizSq = dxSq + dz * dz;
                        if (horizSq > rSq) continue;
                        for (int y = minY; y <= maxY; y++) {
                            int dy = y - oy;
                            if (horizSq + dy * dy > rSq) continue;
                            cursor.set(x, y, z);
                            BlockState state = level.getBlockState(cursor);
                            if (state.isAir()) continue;
                            if (filter.matches(level, cursor, state)) {
                                out.add(cursor.immutable());
                                if (out.size() >= MAX_BLOCKS * 4) return;
                            }
                        }
                    }
                }
            }
        }
    }

    @FunctionalInterface
    private interface BlockMatch {
        boolean matches(ServerLevel level, BlockPos pos, BlockState state);
    }

    private record ScanSpec(String label, int colorRgb, BlockMatch blockFilter, Predicate<LivingEntity> entityFilter) {}

    private static ScanSpec resolveSpec(String q) {
        if (containsAny(q, "алмаз", "diamond")) {
            return new ScanSpec("capri.sandevistan.radar.label.diamond_ore", 0x2CE8F5,
                    (l, p, s) -> s.is(Blocks.DIAMOND_ORE) || s.is(Blocks.DEEPSLATE_DIAMOND_ORE), null);
        }
        if (containsAny(q, "незер", "обломк", "debris", "netherite")) {
            return new ScanSpec("capri.sandevistan.radar.label.ancient_debris", 0xFF6A28,
                    (l, p, s) -> s.is(Blocks.ANCIENT_DEBRIS), null);
        }
        if (containsAny(q, "изумруд", "emerald")) {
            return new ScanSpec("capri.sandevistan.radar.label.emerald_ore", 0x18F260,
                    (l, p, s) -> s.is(Blocks.EMERALD_ORE) || s.is(Blocks.DEEPSLATE_EMERALD_ORE), null);
        }
        if (containsAny(q, "золот", "gold")) {
            return new ScanSpec("capri.sandevistan.radar.label.gold_ore", 0xF5C838,
                    (l, p, s) -> s.is(Blocks.GOLD_ORE) || s.is(Blocks.DEEPSLATE_GOLD_ORE) || s.is(Blocks.NETHER_GOLD_ORE), null);
        }
        if (containsAny(q, "желез", "iron")) {
            return new ScanSpec("capri.sandevistan.radar.label.iron_ore", 0xE8D2BE,
                    (l, p, s) -> s.is(Blocks.IRON_ORE) || s.is(Blocks.DEEPSLATE_IRON_ORE), null);
        }
        if (containsAny(q, "лазурит", "lapis")) {
            return new ScanSpec("capri.sandevistan.radar.label.lapis_ore", 0x3A7BFF,
                    (l, p, s) -> s.is(Blocks.LAPIS_ORE) || s.is(Blocks.DEEPSLATE_LAPIS_ORE), null);
        }
        if (containsAny(q, "медь", "медн", "copper")) {
            return new ScanSpec("capri.sandevistan.radar.label.copper_ore", 0xE67E45,
                    (l, p, s) -> s.is(Blocks.COPPER_ORE) || s.is(Blocks.DEEPSLATE_COPPER_ORE), null);
        }
        if (containsAny(q, "угол", "coal")) {
            return new ScanSpec("capri.sandevistan.radar.label.coal_ore", 0x9AA0A8,
                    (l, p, s) -> s.is(Blocks.COAL_ORE) || s.is(Blocks.DEEPSLATE_COAL_ORE), null);
        }
        if (containsAny(q, "кварц", "quartz")) {
            return new ScanSpec("capri.sandevistan.radar.label.quartz_ore", 0xF0ECE4,
                    (l, p, s) -> s.is(Blocks.NETHER_QUARTZ_ORE), null);
        }
        if (containsAny(q, "сундук", "лут", "контейнер", "бочк", "chest", "loot", "container")) {
            return new ScanSpec("capri.sandevistan.radar.label.containers", 0xF0B828, CapriRadarServer::isLootContainer, null);
        }
        if (containsAny(q, "спавнер", "спаун", "spawner")) {
            return new ScanSpec("capri.sandevistan.radar.label.spawners", 0xF50E48,
                    (l, p, s) -> s.is(Blocks.SPAWNER) || s.is(Blocks.TRIAL_SPAWNER), null);
        }
        if (containsAny(q, "редстоун", "динамит", "тнт", "механизм", "ловушк", "redstone", "tnt", "trap")) {
            return new ScanSpec("capri.sandevistan.radar.label.redstone", 0xFF304A,
                    (l, p, s) -> isRedstoneOrTrap(s.getBlock()), null);
        }
        if (containsAny(q, "руд", "ore", "ores")) {
            return new ScanSpec("capri.sandevistan.radar.label.valuable_ores", 0x2CE8F5,
                    (l, p, s) -> isValuableOre(s.getBlock()), null);
        }
        if (containsAny(q, "враг", "монстр", "моб", "угроз", "hostile", "enemy", "mob", "mobs")) {
            return new ScanSpec("capri.sandevistan.radar.label.hostiles", 0xFF2846, null, e -> e instanceof Enemy);
        }
        if (containsAny(q, "сущност", "животн", "entity", "entities", "all_mobs")) {
            return new ScanSpec("capri.sandevistan.radar.label.living", 0x18F260, null, e -> true);
        }

        // Поиск конкретной сущности по ID или локализованному имени (например: крипер, creeper, skeleton, warden)
        String token = mapRussianMobAlias(q);
        return new ScanSpec("capri.target:" + q, 0xFF4268, null, e -> {
            String path = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().toLowerCase(Locale.ROOT);
            String name = e.getDisplayName().getString().toLowerCase(Locale.ROOT);
            return path.contains(token) || name.contains(q);
        });
    }

    private static boolean isLootContainer(ServerLevel level, BlockPos pos, BlockState state) {
        Block b = state.getBlock();
        if (b instanceof EnderChestBlock || b instanceof DecoratedPotBlock
                || b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST || b == Blocks.BARREL
                || b == Blocks.VAULT) {
            return true;
        }
        if (state.hasBlockEntity()) {
            BlockEntity be = level.getBlockEntity(pos);
            return be instanceof Container;
        }
        return false;
    }

    private static boolean isValuableOre(Block b) {
        return b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE
                || b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE
                || b == Blocks.ANCIENT_DEBRIS
                || b == Blocks.GOLD_ORE || b == Blocks.DEEPSLATE_GOLD_ORE || b == Blocks.NETHER_GOLD_ORE
                || b == Blocks.LAPIS_ORE || b == Blocks.DEEPSLATE_LAPIS_ORE
                || b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE
                || b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE;
    }

    private static boolean isRedstoneOrTrap(Block b) {
        return b == Blocks.TNT
                || b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE
                || b == Blocks.REDSTONE_WIRE
                || b == Blocks.REDSTONE_TORCH || b == Blocks.REDSTONE_WALL_TORCH
                || b == Blocks.REPEATER || b == Blocks.COMPARATOR
                || b == Blocks.DISPENSER || b == Blocks.DROPPER
                || b == Blocks.PISTON || b == Blocks.STICKY_PISTON
                || b == Blocks.OBSERVER || b == Blocks.LEVER
                || b == Blocks.IRON_DOOR || b == Blocks.IRON_TRAPDOOR
                || b == Blocks.TRAPPED_CHEST || b == Blocks.TRIPWIRE_HOOK
                || b == Blocks.SCULK_SENSOR || b == Blocks.CALIBRATED_SCULK_SENSOR
                || b instanceof ButtonBlock || b instanceof BasePressurePlateBlock;
    }

    private static String mapRussianMobAlias(String q) {
        if (q.contains("крипер")) return "creeper";
        if (q.contains("скелет")) return "skeleton";
        if (q.contains("зомби")) return "zombie";
        if (q.contains("эндермен") || q.contains("странник")) return "enderman";
        if (q.contains("паук")) return "spider";
        if (q.contains("варден") || q.contains("хранител")) return "warden";
        if (q.contains("ифрит") || q.contains("блейз")) return "blaze";
        if (q.contains("жител")) return "villager";
        if (q.contains("голем")) return "golem";
        if (q.contains("ведьм")) return "witch";
        if (q.contains("разбойник") || q.contains("пилладжер")) return "pillager";
        if (q.contains("пиглин")) return "piglin";
        if (q.contains("гаст")) return "ghast";
        if (q.contains("слиз")) return "slime";
        return q;
    }

    private static boolean containsAny(String s, String... tokens) {
        for (String t : tokens) {
            if (s.contains(t)) return true;
        }
        return false;
    }
}
