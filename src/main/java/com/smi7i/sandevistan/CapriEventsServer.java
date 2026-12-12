package com.smi7i.sandevistan;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Серверные повседневные реакции ИИ-чипа «Капри» (только текстовые + цифровой пинг, БЕЗ боевых .ogg):
 * - Добыча редких руд (алмазы, древние обломки, изумруды) — 4 фразы;
 * - Добыча технических руд (редстоун, золото, железо) — 4 фразы;
 * - Долгая копка земли/камня/дерева — 4 скучающих подкола;
 * - Получение достижений (Advancements) — 4 фразы;
 * - Смена измерений (Незер / Энд) — по 3 фразы;
 * - Сильный голод, урон от падения и серии убийств (3+ врагов подряд).
 */
public final class CapriEventsServer {
    private static final Map<UUID, Tracker> TRACKERS = new HashMap<>();

    private static final class Tracker {
        int mundaneBlocks = 0;
        long lastMundaneTick = 0L;
        int killStreak = 0;
        long lastKillTick = 0L;
        ResourceKey<Level> lastDimension = null;

        long rareOreCd = 0L;
        long techOreCd = 0L;
        long boredCd = 0L;
        long advCd = 0L;
        long dimCd = 0L;
        long hungerCd = 0L;
        long fallCd = 0L;
        long streakCd = 0L;
    }

    private CapriEventsServer() {}

    public static void init() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                TRACKERS.remove(handler.player.getUUID()));

        // 1. Добыча блоков: редкие руды, технические руды и долгая скучная копка
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(player instanceof ServerPlayer sp) || !CyberdeckServer.hasCapri(sp)) return;
            onBlockBroken(sp, state);
        });

        // 2. Серии убийств враждебных мобов (3+ подряд за 12 секунд)
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(source.getEntity() instanceof ServerPlayer sp) || !CyberdeckServer.hasCapri(sp)) return;
            if (entity == sp || !(entity instanceof Enemy)) return;
            onEnemyKilled(sp);
        });

        // 3. Смена измерений и сильный голод
        ServerTickEvents.END_SERVER_TICK.register(CapriEventsServer::tick);
    }

    private static void onBlockBroken(ServerPlayer sp, BlockState state) {
        long now = sp.level().getGameTime();
        Tracker t = TRACKERS.computeIfAbsent(sp.getUUID(), id -> new Tracker());
        Block block = state.getBlock();

        if (isRareOre(block)) {
            t.mundaneBlocks = 0;
            if (now >= t.rareOreCd) {
                t.rareOreCd = now + 500L; // 25с
                sendRandom(sp, "capri.sandevistan.react.rare_ore.", 4, CapriEmotion.EXCITED, false);
            }
            return;
        }
        if (isTechOre(block)) {
            t.mundaneBlocks = 0;
            if (now >= t.techOreCd) {
                t.techOreCd = now + 600L; // 30с
                sendRandom(sp, "capri.sandevistan.react.tech_ore.", 4, CapriEmotion.SMIRK, false);
            }
            return;
        }
        if (isMundaneBlock(state, block)) {
            if (now - t.lastMundaneTick > 160L) {
                t.mundaneBlocks = 0;
            }
            t.lastMundaneTick = now;
            t.mundaneBlocks++;
            if (t.mundaneBlocks >= 18 && now >= t.boredCd) {
                t.mundaneBlocks = 0;
                t.boredCd = now + 1800L; // 90с
                sendRandom(sp, "capri.sandevistan.react.bored.", 4, CapriEmotion.SKEPTICAL, false);
            }
        }
    }

    /** Вызывается из PlayerAdvancementsMixin при получении нового достижения игроком. */
    public static void onAdvancementEarned(ServerPlayer sp, AdvancementHolder advancement) {
        if (sp == null || !CyberdeckServer.hasCapri(sp)) return;
        long now = sp.level().getGameTime();
        Tracker t = TRACKERS.computeIfAbsent(sp.getUUID(), id -> new Tracker());
        if (now < t.advCd) return;
        t.advCd = now + 240L; // 12с
        sendRandom(sp, "capri.sandevistan.react.advancement.", 4, CapriEmotion.WINK, false);
    }

    /** Вызывается из LivingEntityDamageMixin при ощутимом уроне от падения (>= 4 HP). */
    public static void onFallDamage(ServerPlayer sp, float damage) {
        // Реакция на сильное падение перенесена в расширенный клиентский CapriContextObserver (10+ фраз + антиповтор)
    }

    private static void onEnemyKilled(ServerPlayer sp) {
        long now = sp.level().getGameTime();
        Tracker t = TRACKERS.computeIfAbsent(sp.getUUID(), id -> new Tracker());
        if (now - t.lastKillTick <= 240L) {
            t.killStreak++;
        } else {
            t.killStreak = 1;
        }
        t.lastKillTick = now;
        if (t.killStreak >= 3 && now >= t.streakCd) {
            t.killStreak = 0;
            t.streakCd = now + 500L; // 25с
            sendRandom(sp, "capri.sandevistan.react.killstreak.", 4, CapriEmotion.EXCITED, false);
        }
    }

    private static void tick(MinecraftServer server) {
        // Смена измерений (Незер/Энд) и сильный голод обрабатываются расширенным клиентским CapriContextObserver
        // с большим пулом фраз и защитой от повторов (без двойных срабатываний).
    }

    private static void sendRandom(ServerPlayer sp, String keyPrefix, int poolSize, CapriEmotion emo, boolean spawnHolo) {
        int idx = 1 + sp.getRandom().nextInt(poolSize);
        ServerPlayNetworking.send(sp, CapriVoicePayload.textReaction(keyPrefix + idx, emo, spawnHolo));
    }

    private static boolean isRareOre(Block b) {
        return b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE
                || b == Blocks.ANCIENT_DEBRIS
                || b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE;
    }

    private static boolean isTechOre(Block b) {
        return b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE
                || b == Blocks.GOLD_ORE || b == Blocks.DEEPSLATE_GOLD_ORE || b == Blocks.NETHER_GOLD_ORE
                || b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE
                || b == Blocks.COPPER_ORE || b == Blocks.DEEPSLATE_COPPER_ORE;
    }

    private static boolean isMundaneBlock(BlockState state, Block b) {
        if (state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.DIRT) || state.is(BlockTags.LOGS)) {
            return true;
        }
        String path = BuiltInRegistries.BLOCK.getKey(b).getPath();
        return path.equals("cobblestone") || path.equals("gravel") || path.equals("sand") || path.equals("netherrack");
    }
}
