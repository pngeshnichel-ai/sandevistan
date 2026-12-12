package com.smi7i.sandevistan;

import com.mojang.datafixers.util.Pair;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jetbrains.annotations.Nullable;

/**
 * Серверный обработчик навигации и поиска структур/биомов для ИИ-чипа «Капри»:
 * - Структуры: теги StructureTags (обязательно StructureTags.VILLAGE для деревень всех биомов)
 *   или прямой поиск по ResourceKey<Structure> из Registries.STRUCTURE в радиусе 100 чанков;
 * - Биомы: serverLevel.findClosestBiome3d(...) в радиусе 6400 блоков с шагом 32.
 */
public final class CapriLocateServer {
    private static final int STRUCTURE_SEARCH_RADIUS_CHUNKS = 100;
    private static final int BIOME_SEARCH_RADIUS_BLOCKS = 6400;
    private static final int BIOME_HORIZONTAL_STEP = 32;
    private static final int BIOME_VERTICAL_STEP = 64;
    private static final long COOLDOWN_MS = 1200L;

    private static final Map<UUID, Long> LAST_SEARCH_MS = new HashMap<>();

    private static final Map<String, String> STRUCTURE_DISPLAY_KEYS = Map.ofEntries(
            Map.entry("village", "capri.sandevistan.structure.village"),
            Map.entry("pillager_outpost", "capri.sandevistan.structure.pillager_outpost"),
            Map.entry("ancient_city", "capri.sandevistan.structure.ancient_city"),
            Map.entry("stronghold", "capri.sandevistan.structure.stronghold"),
            Map.entry("fortress", "capri.sandevistan.structure.fortress"),
            Map.entry("bastion_remnant", "capri.sandevistan.structure.bastion_remnant"),
            Map.entry("end_city", "capri.sandevistan.structure.end_city"),
            Map.entry("monument", "capri.sandevistan.structure.monument"),
            Map.entry("mansion", "capri.sandevistan.structure.mansion"),
            Map.entry("trial_chambers", "capri.sandevistan.structure.trial_chambers"),
            Map.entry("ruined_portal", "capri.sandevistan.structure.ruined_portal"),
            Map.entry("shipwreck", "capri.sandevistan.structure.shipwreck"),
            Map.entry("jungle_pyramid", "capri.sandevistan.structure.jungle_pyramid"),
            Map.entry("desert_pyramid", "capri.sandevistan.structure.desert_pyramid"),
            Map.entry("mineshaft", "capri.sandevistan.structure.mineshaft"),
            Map.entry("ocean_ruin", "capri.sandevistan.structure.ocean_ruin"),
            Map.entry("igloo", "capri.sandevistan.structure.igloo"),
            Map.entry("swamp_hut", "capri.sandevistan.structure.swamp_hut"),
            Map.entry("buried_treasure", "capri.sandevistan.structure.buried_treasure"),
            Map.entry("trail_ruins", "capri.sandevistan.structure.trail_ruins"),
            Map.entry("nether_fossil", "capri.sandevistan.structure.nether_fossil")
    );

    private CapriLocateServer() {}

    public static void init() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                LAST_SEARCH_MS.remove(handler.player.getUUID()));
    }

    public static void handleRequest(ServerPlayer player, CapriLocateRequestPayload payload) {
        if (player == null || !CyberdeckServer.hasCapri(player)) return;

        long now = System.currentTimeMillis();
        long prev = LAST_SEARCH_MS.getOrDefault(player.getUUID(), 0L);
        if (now - prev < COOLDOWN_MS) return;
        LAST_SEARCH_MS.put(player.getUUID(), now);

        String category = payload.category() == null ? "" : payload.category().trim().toLowerCase(Locale.ROOT);
        String rawTarget = payload.target() == null ? "" : payload.target().trim().toLowerCase(Locale.ROOT);
        if (rawTarget.isEmpty()) return;

        ServerLevel level = player.level();
        BlockPos origin = player.blockPosition();

        if ("structure".equals(category)) {
            locateStructure(player, level, origin, rawTarget);
        } else if ("biome".equals(category)) {
            locateBiome(player, level, origin, rawTarget);
        }
    }

    private static void locateStructure(ServerPlayer player, ServerLevel level, BlockPos origin, String rawTarget) {
        String normalized = normalizeStructureAlias(rawTarget);
        String displayName = STRUCTURE_DISPLAY_KEYS.getOrDefault(normalized, prettifyId(normalized));

        BlockPos found = null;
        try {
            TagKey<Structure> tag = resolveStructureTag(normalized);
            if (tag != null) {
                found = level.findNearestMapStructure(tag, origin, STRUCTURE_SEARCH_RADIUS_CHUNKS, false);
            }
            if (found == null) {
                Identifier id = normalized.contains(":")
                        ? Identifier.tryParse(normalized)
                        : Identifier.withDefaultNamespace(normalized);
                if (id != null) {
                    Registry<Structure> reg = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
                    Optional<Holder.Reference<Structure>> holderOpt = reg.get(id);
                    if (holderOpt.isPresent()) {
                        HolderSet<Structure> set = HolderSet.direct(holderOpt.get());
                        Pair<BlockPos, Holder<Structure>> pair = level.getChunkSource().getGenerator()
                                .findNearestMapStructure(level, set, origin, STRUCTURE_SEARCH_RADIUS_CHUNKS, false);
                        if (pair != null) {
                            found = pair.getFirst();
                        }
                    }
                }
            }
        } catch (Exception e) {
            Sandevistan.LOGGER.warn("Capri structure locate failed for '{}': {}", rawTarget, e.toString());
        }

        if (found != null) {
            int y = found.getY() != 0 ? found.getY() : player.getBlockY();
            ServerPlayNetworking.send(player, new CapriWaypointPayload(true, displayName, found.getX(), y, found.getZ()));
        } else {
            ServerPlayNetworking.send(player, new CapriWaypointPayload(false, displayName, 0, 0, 0));
        }
    }

    private static void locateBiome(ServerPlayer player, ServerLevel level, BlockPos origin, String rawTarget) {
        String clean = rawTarget.startsWith("minecraft:") ? rawTarget.substring(10) : rawTarget;
        Identifier id = rawTarget.contains(":")
                ? Identifier.tryParse(rawTarget)
                : Identifier.withDefaultNamespace(clean);
        String displayName = id != null ? ("biome." + id.getNamespace() + "." + id.getPath()) : prettifyId(clean);

        if (id == null) {
            ServerPlayNetworking.send(player, new CapriWaypointPayload(false, displayName, 0, 0, 0));
            return;
        }

        BlockPos found = null;
        try {
            ResourceKey<Biome> biomeKey = ResourceKey.create(Registries.BIOME, id);
            Registry<Biome> biomeReg = level.registryAccess().lookupOrThrow(Registries.BIOME);
            if (biomeReg.containsKey(biomeKey)) {
                Pair<BlockPos, Holder<Biome>> pair = level.findClosestBiome3d(
                        holder -> holder.is(biomeKey),
                        origin,
                        BIOME_SEARCH_RADIUS_BLOCKS,
                        BIOME_HORIZONTAL_STEP,
                        BIOME_VERTICAL_STEP
                );
                if (pair != null) {
                    found = pair.getFirst();
                }
            }
        } catch (Exception e) {
            Sandevistan.LOGGER.warn("Capri biome locate failed for '{}': {}", rawTarget, e.toString());
        }

        if (found != null) {
            ServerPlayNetworking.send(player, new CapriWaypointPayload(true, displayName, found.getX(), found.getY(), found.getZ()));
        } else {
            ServerPlayNetworking.send(player, new CapriWaypointPayload(false, displayName, 0, 0, 0));
        }
    }

    @Nullable
    private static TagKey<Structure> resolveStructureTag(String key) {
        return switch (key) {
            case "village" -> StructureTags.VILLAGE;
            case "stronghold" -> StructureTags.EYE_OF_ENDER_LOCATED;
            case "monument" -> StructureTags.ON_OCEAN_EXPLORER_MAPS;
            case "mansion" -> StructureTags.ON_WOODLAND_EXPLORER_MAPS;
            case "trial_chambers" -> StructureTags.ON_TRIAL_CHAMBERS_MAPS;
            case "ruined_portal" -> StructureTags.RUINED_PORTAL;
            case "shipwreck" -> StructureTags.SHIPWRECK;
            case "mineshaft" -> StructureTags.MINESHAFT;
            case "ocean_ruin" -> StructureTags.OCEAN_RUIN;
            default -> null;
        };
    }

    private static String normalizeStructureAlias(String raw) {
        String s = raw.startsWith("minecraft:") ? raw.substring(10) : raw;
        return switch (s) {
            case "villages", "village_plains", "village_desert", "village_taiga", "village_savanna", "village_snowy" -> "village";
            case "outpost", "pillager" -> "pillager_outpost";
            case "bastion" -> "bastion_remnant";
            case "nether_fortress" -> "fortress";
            case "ocean_monument" -> "monument";
            case "woodland_mansion" -> "mansion";
            case "desert_temple", "pyramid" -> "desert_pyramid";
            case "jungle_temple" -> "jungle_pyramid";
            case "trial_chamber" -> "trial_chambers";
            default -> s;
        };
    }

    private static String prettifyId(String id) {
        String base = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        String clean = base.replace('_', ' ').trim();
        if (clean.isEmpty()) return id;
        return Character.toUpperCase(clean.charAt(0)) + clean.substring(1);
    }
}
