package com.smi7i.sandevistan.worldgen;

import com.smi7i.sandevistan.ArasakaCaseBlock;
import com.smi7i.sandevistan.ArasakaCaseBlockEntity;
import com.smi7i.sandevistan.ModBlocks;
import com.smi7i.sandevistan.mob.ArasakaOperativeEntity;
import com.smi7i.sandevistan.mob.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.ScatteredFeaturePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Процедурный корпус «Аванпоста Арасаки» (15×13×15):
 * тёмный бетонный периметр, неоновая красная окантовка, сторожевая вышка с антенной,
 * командный бункер с 2 запечатанными кейсами Арасаки (Тир 4) и 3–5 постоянными оперативниками охраны.
 */
public class ArasakaOutpostPiece extends ScatteredFeaturePiece {
    private static final int WIDTH = 15;
    private static final int HEIGHT = 13;
    private static final int DEPTH = 15;

    public ArasakaOutpostPiece(RandomSource random, int x, int y, int z) {
        super(ModStructures.ARASAKA_OUTPOST_PIECE, x, y, z, WIDTH, HEIGHT, DEPTH, getRandomHorizontalDirection(random));
    }

    public ArasakaOutpostPiece(CompoundTag tag) {
        super(ModStructures.ARASAKA_OUTPOST_PIECE, tag);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pos) {
        if (!this.updateAverageGroundHeight(level, chunkBox, -1)) {
            return;
        }

        BlockState blackConcrete = Blocks.CONCRETE.black().defaultBlockState();
        BlockState grayConcrete = Blocks.CONCRETE.gray().defaultBlockState();
        BlockState redConcrete = Blocks.CONCRETE.red().defaultBlockState();
        BlockState blackstone = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState deepslateWall = Blocks.POLISHED_DEEPSLATE_WALL.defaultBlockState();
        BlockState redGlass = Blocks.STAINED_GLASS.red().defaultBlockState();
        BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState ironBars = Blocks.IRON_BARS.defaultBlockState();
        BlockState slab = Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState();

        // 1) Очищаем объём над платформой
        this.generateAirBox(level, chunkBox, 0, 1, 0, WIDTH - 1, HEIGHT - 1, DEPTH - 1);

        // 2) Платформа и фундамент вглубь рельефа
        this.generateBox(level, chunkBox, 0, 0, 0, WIDTH - 1, 0, DEPTH - 1, blackstone, grayConcrete, false);
        for (int x = 0; x < WIDTH; x++) {
            for (int z = 0; z < DEPTH; z++) {
                this.fillColumnDown(level, blackstone, x, -1, z, chunkBox);
            }
        }
        // Декоративная корпоративная разметка двора
        this.generateBox(level, chunkBox, 6, 0, 1, 8, 0, 13, blackConcrete, blackConcrete, false);
        this.generateBox(level, chunkBox, 7, 0, 1, 7, 0, 6, redConcrete, redConcrete, false);

        // 3) Укреплённый периметр по краям (высота 3) с воротами спереди (z = 0)
        for (int x = 0; x < WIDTH; x++) {
            if (x < 5 || x > 9) {
                placeWallColumn(level, chunkBox, x, 0, blackstone, blackConcrete, deepslateWall);
            }
            placeWallColumn(level, chunkBox, x, DEPTH - 1, blackstone, blackConcrete, deepslateWall);
        }
        for (int z = 1; z < DEPTH - 1; z++) {
            placeWallColumn(level, chunkBox, 0, z, blackstone, blackConcrete, deepslateWall);
            placeWallColumn(level, chunkBox, WIDTH - 1, z, blackstone, blackConcrete, deepslateWall);
        }
        // Пилоны входных ворот с красным неоном
        this.generateBox(level, chunkBox, 4, 1, 0, 4, 4, 0, blackConcrete, blackConcrete, false);
        this.generateBox(level, chunkBox, 10, 1, 0, 10, 4, 0, blackConcrete, blackConcrete, false);
        this.generateBox(level, chunkBox, 4, 4, 0, 10, 4, 0, blackConcrete, blackConcrete, false);
        this.generateBox(level, chunkBox, 5, 4, 0, 9, 4, 0, redConcrete, redConcrete, false);
        this.placeBlock(level, seaLantern, 4, 3, 0, chunkBox);
        this.placeBlock(level, seaLantern, 10, 3, 0, chunkBox);

        // 4) Главный командный бункер в глубине базы (x=2..12, y=1..5, z=6..13)
        this.generateBox(level, chunkBox, 2, 1, 6, 12, 5, 13, blackConcrete, Blocks.AIR.defaultBlockState(), false);
        // Неоновая красная полоса по фасаду и крыше
        this.generateBox(level, chunkBox, 2, 4, 6, 12, 4, 6, redGlass, redGlass, false);
        this.generateBox(level, chunkBox, 3, 4, 7, 11, 4, 7, seaLantern, seaLantern, false);
        this.generateBox(level, chunkBox, 2, 5, 6, 12, 5, 13, blackstone, grayConcrete, false);
        // Парапет на крыше бункера
        for (int x = 2; x <= 12; x += 2) {
            this.placeBlock(level, slab, x, 6, 6, chunkBox);
            this.placeBlock(level, slab, x, 6, 13, chunkBox);
        }

        // Боковые решётчатые окна бункера
        this.generateBox(level, chunkBox, 2, 2, 8, 2, 3, 11, ironBars, ironBars, false);
        this.generateBox(level, chunkBox, 12, 2, 8, 12, 3, 11, ironBars, ironBars, false);

        // Вход в бункер (железная дверь + кнопка)
        this.placeBlock(level, Blocks.AIR.defaultBlockState(), 7, 1, 6, chunkBox);
        this.placeBlock(level, Blocks.AIR.defaultBlockState(), 7, 2, 6, chunkBox);
        BlockState doorLower = Blocks.IRON_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        BlockState doorUpper = doorLower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        this.placeBlock(level, doorLower, 7, 1, 6, chunkBox);
        this.placeBlock(level, doorUpper, 7, 2, 6, chunkBox);
        this.placeBlock(level, Blocks.STONE_BUTTON.defaultBlockState(), 6, 2, 5, chunkBox);
        this.placeBlock(level, Blocks.STONE_BUTTON.defaultBlockState(), 6, 2, 7, chunkBox);

        // Интерьер бункера: командные консоли, освещение и 2 кейса Арасаки (Тир 4)
        this.placeBlock(level, seaLantern, 7, 4, 10, chunkBox);
        this.placeBlock(level, seaLantern, 4, 4, 10, chunkBox);
        this.placeBlock(level, seaLantern, 10, 4, 10, chunkBox);
        this.generateBox(level, chunkBox, 4, 1, 11, 10, 1, 11, slab, slab, false);
        this.placeBlock(level, Blocks.OBSERVER.defaultBlockState(), 7, 2, 12, chunkBox);
        this.placeBlock(level, Blocks.CHISELED_BOOKSHELF.defaultBlockState(), 3, 1, 12, chunkBox);
        this.placeBlock(level, Blocks.CHISELED_BOOKSHELF.defaultBlockState(), 3, 2, 12, chunkBox);
        this.placeBlock(level, Blocks.CHISELED_BOOKSHELF.defaultBlockState(), 11, 1, 12, chunkBox);
        this.placeBlock(level, Blocks.CHISELED_BOOKSHELF.defaultBlockState(), 11, 2, 12, chunkBox);

        placeArasakaCase(level, chunkBox, 5, 1, 12, Direction.SOUTH, 4);
        placeArasakaCase(level, chunkBox, 9, 1, 12, Direction.SOUTH, 4);

        // 5) Угловая сторожевая вышка (x=10..13, y=5..12, z=9..12)
        this.generateBox(level, chunkBox, 10, 6, 9, 13, 9, 12, blackConcrete, Blocks.AIR.defaultBlockState(), false);
        this.generateBox(level, chunkBox, 10, 7, 9, 13, 8, 9, ironBars, ironBars, false);
        this.generateBox(level, chunkBox, 10, 7, 12, 13, 8, 12, ironBars, ironBars, false);
        this.generateBox(level, chunkBox, 10, 9, 9, 13, 9, 12, blackstone, blackstone, false);
        this.placeBlock(level, redConcrete, 10, 9, 9, chunkBox);
        this.placeBlock(level, redConcrete, 13, 9, 9, chunkBox);
        this.placeBlock(level, redConcrete, 10, 9, 12, chunkBox);
        this.placeBlock(level, redConcrete, 13, 9, 12, chunkBox);
        this.placeBlock(level, seaLantern, 11, 8, 10, chunkBox);
        // Антенна связи Арасаки на крыше вышки
        this.placeBlock(level, ironBars, 12, 10, 11, chunkBox);
        this.placeBlock(level, ironBars, 12, 11, 11, chunkBox);
        this.placeBlock(level, Blocks.END_ROD.defaultBlockState(), 12, 12, 11, chunkBox);
        // Лестница на вышку
        BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST);
        for (int ly = 1; ly <= 6; ly++) {
            this.placeBlock(level, ladder, 10, ly, 10, chunkBox);
        }

        // 6) Спавн 3–5 постоянных оперативников Арасаки
        int guardCount = 3 + random.nextInt(3); // 3..5
        int[][] spots = {
                {4, 1, 3},
                {10, 1, 3},
                {7, 1, 9},
                {11, 6, 10},
                {7, 1, 2}
        };
        for (int i = 0; i < guardCount && i < spots.length; i++) {
            spawnArasakaGuard(level, chunkBox, random, spots[i][0], spots[i][1], spots[i][2]);
        }
    }

    private void placeWallColumn(WorldGenLevel level, BoundingBox chunkBox, int x, int z,
                                 BlockState base, BlockState mid, BlockState top) {
        this.placeBlock(level, base, x, 1, z, chunkBox);
        this.placeBlock(level, mid, x, 2, z, chunkBox);
        this.placeBlock(level, top, x, 3, z, chunkBox);
    }

    private void placeArasakaCase(WorldGenLevel level, BoundingBox chunkBox, int lx, int ly, int lz,
                                  Direction localFacing, int lootTier) {
        BlockPos worldPos = this.getWorldPos(lx, ly, lz);
        if (!chunkBox.isInside(worldPos)) return;
        BlockState state = ModBlocks.ARASAKA_CASE.defaultBlockState().setValue(ArasakaCaseBlock.FACING, localFacing);
        this.placeBlock(level, state, lx, ly, lz, chunkBox);
        if (level.getBlockEntity(worldPos) instanceof ArasakaCaseBlockEntity be) {
            be.setPendingLootTier(lootTier);
        }
    }

    private void spawnArasakaGuard(WorldGenLevel level, BoundingBox chunkBox, RandomSource random,
                                   int lx, int ly, int lz) {
        BlockPos worldPos = this.getWorldPos(lx, ly, lz);
        if (!chunkBox.isInside(worldPos)) return;
        ArasakaOperativeEntity mob = ModEntities.ARASAKA_OPERATIVE.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (mob == null) return;
        mob.setPersistenceRequired();
        mob.snapTo(worldPos.getX() + 0.5, worldPos.getY(), worldPos.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(worldPos), EntitySpawnReason.STRUCTURE, null);
        level.addFreshEntityWithPassengers(mob);
    }
}
