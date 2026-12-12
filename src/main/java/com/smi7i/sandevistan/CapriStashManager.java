package com.smi7i.sandevistan;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Управляет:
 * 1) Единственным в мире спавном ИИ-чипа «Капри» в мини-тайнике Arasaka с «Кейсом Арасаки»
 *    на поверхности в радиусе 150–350 блоков от точки мирового спавна;
 * 2) Глобальным отслеживанием подбора/экипировки Капри и уникальных имплантов Edgerunners;
 * 3) Админскими командами `/sandevistan capri` / `/cyberware capri` (координаты тайника Капри)
 *    и `/sandevistan unique` / `/cyberware unique` (статус всех уникальных имплантов мира).
 */
public final class CapriStashManager {
    private static final int MIN_DIST = 155;
    private static final int MAX_DIST = 345;
    private static int tickCounter = 0;

    private CapriStashManager() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(CapriStashManager::onServerTick);
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(buildCommand("sandevistan"));
            dispatcher.register(buildCommand("cyberware"));
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildCommand(String rootName) {
        return Commands.literal(rootName)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("capri")
                        .executes(ctx -> executeCapriHint(ctx.getSource())))
                .then(Commands.literal("unique")
                        .executes(ctx -> executeUniqueStatus(ctx.getSource())))
                .then(Commands.literal("rep")
                        .then(Commands.argument("value", IntegerArgumentType.integer(0, 100))
                                .executes(ctx -> executeSetReputation(
                                        ctx.getSource(), IntegerArgumentType.getInteger(ctx, "value")))));
    }

    private static int executeSetReputation(CommandSourceStack source, int value) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("cmd.sandevistan.player_only"));
            return 0;
        }
        PerkManager.setReputation(player, value);
        source.sendSuccess(() -> Component.translatable("cmd.sandevistan.rep_set", value), false);
        return 1;
    }

    private static int executeCapriHint(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        ServerLevel overworld = server.overworld();
        CyberwareWorldState state = CyberwareWorldState.get(server);
        if (!state.isCapriSpawned()) {
            ensureCapriStashSpawned(overworld, state);
        }

        BlockPos pos = state.getCapriStashPos();
        if (pos == null) {
            source.sendFailure(Component.translatable("cmd.sandevistan.capri.not_found"));
            return 0;
        }

        Component status = Component.translatable(state.isCapriFound()
                ? "cmd.sandevistan.capri.status_found"
                : "cmd.sandevistan.capri.status_waiting");

        Component extra = Component.empty();
        if (source.getEntity() instanceof ServerPlayer sp && sp.level() == overworld) {
            int dx = pos.getX() - sp.blockPosition().getX();
            int dz = pos.getZ() - sp.blockPosition().getZ();
            int dist = (int) Math.round(Math.hypot(dx, dz));
            extra = Component.translatable("cmd.sandevistan.capri.distance", dist, directionComp(dx, dz));
        }

        String tpCmd = "/tp @s " + pos.getX() + " " + (pos.getY() + 1) + " " + pos.getZ();
        Component coordsComp = Component.literal("[" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]")
                .setStyle(Style.EMPTY
                        .withColor(ChatFormatting.AQUA)
                        .withBold(true)
                        .withClickEvent(new ClickEvent.SuggestCommand(tpCmd))
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("cmd.sandevistan.capri.tp_hover", tpCmd))));

        Component finalExtra = extra;
        Component msg = Component.translatable("cmd.sandevistan.capri.location", coordsComp, finalExtra, status);
        source.sendSuccess(() -> msg, false);
        return 1;
    }

    private static int executeUniqueStatus(CommandSourceStack source) {
        CyberwareWorldState state = CyberwareWorldState.get(source.getServer());
        Component david = Component.translatable(state.isUniqueClaimed(CyberwareWorldState.ID_SANDEVISTAN_DAVID)
                ? "cmd.sandevistan.unique.claimed" : "cmd.sandevistan.unique.available");
        Component maine = Component.translatable(state.isUniqueClaimed(CyberwareWorldState.ID_PLS_MAINE)
                ? "cmd.sandevistan.unique.claimed" : "cmd.sandevistan.unique.available");
        Component capri = state.isCapriFound()
                ? Component.translatable("cmd.sandevistan.unique.capri_found")
                : (state.isCapriSpawned()
                    ? Component.translatable("cmd.sandevistan.unique.capri_in_case", formatPos(state.getCapriStashPos()))
                    : Component.translatable("cmd.sandevistan.unique.capri_pending"));

        source.sendSuccess(() -> Component.translatable("cmd.sandevistan.unique.report", david, maine, capri), false);
        return 1;
    }

    private static String formatPos(BlockPos pos) {
        return pos == null ? "" : ("[" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]");
    }

    private static Component directionComp(int dx, int dz) {
        double angle = Math.toDegrees(Math.atan2(dz, dx)); // 0 = E, 90 = S, -90 = N, 180 = W
        if (angle >= -22.5 && angle < 22.5) return Component.translatable("cmd.sandevistan.dir.e");
        if (angle >= 22.5 && angle < 67.5) return Component.translatable("cmd.sandevistan.dir.se");
        if (angle >= 67.5 && angle < 112.5) return Component.translatable("cmd.sandevistan.dir.s");
        if (angle >= 112.5 && angle < 157.5) return Component.translatable("cmd.sandevistan.dir.sw");
        if (angle >= 157.5 || angle < -157.5) return Component.translatable("cmd.sandevistan.dir.w");
        if (angle >= -157.5 && angle < -112.5) return Component.translatable("cmd.sandevistan.dir.nw");
        if (angle >= -112.5 && angle < -67.5) return Component.translatable("cmd.sandevistan.dir.n");
        return Component.translatable("cmd.sandevistan.dir.ne");
    }

    private static void onServerTick(MinecraftServer server) {
        tickCounter++;
        if (tickCounter % 40 != 0) return;

        ServerLevel overworld = server.overworld();
        if (overworld == null) return;

        CyberwareWorldState state = CyberwareWorldState.get(server);
        if (!state.isCapriSpawned()) {
            ensureCapriStashSpawned(overworld, state);
        }

        // Отслеживаем, если любой игрок получил в инвентарь или надел уникальный имплант / Капри
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            scanPlayerForUniques(player, state);
        }
    }

    private static void scanPlayerForUniques(ServerPlayer player, CyberwareWorldState state) {
        for (ImplantSlot.Kind kind : ImplantSlot.Kind.values()) {
            markIfUnique(CyberwareCapacity.getSlotItem(player, kind), state);
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            markIfUnique(inv.getItem(i), state);
        }
    }

    private static void markIfUnique(ItemStack stack, CyberwareWorldState state) {
        if (stack == null || stack.isEmpty()) return;
        if (stack.is(ModItems.CYBERDECK_CAPRI)) {
            state.markCapriFound();
            return;
        }
        String uid = CyberwareWorldState.uniqueIdOf(stack);
        if (uid != null) {
            state.markUniqueClaimed(uid);
        }
    }

    /** Генерирует единственный в мире тайник Arasaka с чипом Капри на поверхности в 155–345 блоках от спавна. */
    private static void ensureCapriStashSpawned(ServerLevel level, CyberwareWorldState state) {
        if (state.isCapriSpawned()) return;

        BlockPos spawn = level.getRespawnData().pos();
        RandomSource rand = RandomSource.create(level.getSeed() ^ 0x5A41C4B29E3779B9L);

        BlockPos bestPos = null;
        for (int attempt = 0; attempt < 28; attempt++) {
            double angle = rand.nextDouble() * Math.PI * 2.0;
            int dist = MIN_DIST + rand.nextInt(MAX_DIST - MIN_DIST + 1);
            int tx = spawn.getX() + (int) Math.round(Math.cos(angle) * dist);
            int tz = spawn.getZ() + (int) Math.round(Math.sin(angle) * dist);

            // Подгружаем один целевой чанк для точного определения поверхности
            level.getChunk(tx >> 4, tz >> 4);
            int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
            if (surfaceY <= level.getMinY() + 8) continue;

            BlockPos groundPos = new BlockPos(tx, surfaceY - 1, tz);
            BlockState ground = level.getBlockState(groundPos);
            BlockState above = level.getBlockState(groundPos.above());

            boolean wet = !ground.getFluidState().isEmpty() || !above.getFluidState().isEmpty();
            if (!wet && ground.isSolidRender()) {
                bestPos = groundPos.above();
                break;
            }
        }

        // Резервная точка, если кругом океан (строим платформу над водой)
        if (bestPos == null) {
            int tx = spawn.getX() + 210;
            int tz = spawn.getZ() + 140;
            level.getChunk(tx >> 4, tz >> 4);
            int surfaceY = Math.max(level.getSeaLevel() + 1,
                    level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz));
            bestPos = new BlockPos(tx, surfaceY, tz);
        }

        buildArasakaDropSite(level, bestPos, rand);
        state.markCapriSpawned(bestPos);
        Sandevistan.LOGGER.info("[Sandevistan] Spawned unique Capri Arasaka Case stash at {}", bestPos);
    }

    /** Компактная мини-площадка корпорации Arasaka (3x3 из полированного чернита + маячок + Кейс Арасаки с Капри). */
    private static void buildArasakaDropSite(ServerLevel level, BlockPos center, RandomSource rand) {
        BlockPos floorY = center.below();

        // Очищаем 3x3x3 над площадкой и выравниваем 3x3 платформу
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos base = floorY.offset(dx, 0, dz);
                BlockState tile = (dx == 0 && dz == 0)
                        ? Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState()
                        : ((Math.abs(dx) == 1 && Math.abs(dz) == 1)
                        ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                        : Blocks.POLISHED_BLACKSTONE.defaultBlockState());
                level.setBlock(base, tile, 3);
                // Опора вниз, если склон
                if (!level.getBlockState(base.below()).isSolidRender()) {
                    level.setBlock(base.below(), Blocks.BLACKSTONE.defaultBlockState(), 3);
                }
                for (int dy = 1; dy <= 3; dy++) {
                    level.setBlock(floorY.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }

        // Угловые тактические стойки-маяки Arasaka
        level.setBlock(center.offset(-1, 0, -1), Blocks.IRON_BARS.defaultBlockState(), 3);
        level.setBlock(center.offset(1, 0, 1), Blocks.IRON_BARS.defaultBlockState(), 3);
        level.setBlock(center.offset(-1, 1, -1), Blocks.REDSTONE_TORCH.defaultBlockState(), 3);
        level.setBlock(center.offset(1, 0, -1), Blocks.BLACKSTONE_SLAB.defaultBlockState(), 3);

        // Ставим сам «Кейс Арасаки» по центру площадки и кладём в него единственного чипа Капри
        Direction facing = Direction.Plane.HORIZONTAL.getRandomDirection(rand);
        level.setBlock(center, ModBlocks.ARASAKA_CASE.defaultBlockState().setValue(ArasakaCaseBlock.FACING, facing), 3);

        if (level.getBlockEntity(center) instanceof ArasakaCaseBlockEntity be) {
            be.setItem(1, new ItemStack(ModItems.ITEM_COMPONENT_TIER2, 4));
            be.setItem(4, new ItemStack(ModItems.CYBERDECK_CAPRI));
            be.setItem(6, new ItemStack(ModItems.ITEM_COMPONENT_TIER3, 2));
            be.setItem(7, new ItemStack(ModItems.IMMUNOBLOCKER, 1));
            be.setChanged();
        }

        // Обязательная корпоративная охрана (1–2 бойца «Арасаки») у сгенерированного Кейса Арасаки
        com.smi7i.sandevistan.mob.ModEntities.spawnArasakaGuards(level, center, rand);
    }
}
