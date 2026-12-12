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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Процедурный комплекс «Подземной лаборатории Арасаки» (21×9×17):
 * - Бронированная бетонная оболочка с центральным коридором и неоновой подсветкой;
 * - Левое крыло: серверная комната с вычислительными стойками и охлаждением;
 * - Правое крыло: кибер-лаборатория со стеклянными капсулами;
 * - Дальний отсек: запертая оружейная комната (железная дверь + решётка) с 2 элитными кейсами Арасаки (Тир 5)
 *   и 4–5 оперативниками охраны.
 */
public class ArasakaSubLabPiece extends StructurePiece {
    private static final int WIDTH = 21;
    private static final int HEIGHT = 9;
    private static final int DEPTH = 17;

    public ArasakaSubLabPiece(RandomSource random, int x, int y, int z) {
        this(x, y, z, getRandomHorizontalDirection(random));
    }

    private ArasakaSubLabPiece(int x, int y, int z, Direction orientation) {
        super(ModStructures.ARASAKA_SUB_LAB_PIECE, 0,
                makeBoundingBox(x, y, z, orientation, WIDTH, HEIGHT, DEPTH));
        this.setOrientation(orientation);
    }

    public ArasakaSubLabPiece(CompoundTag tag) {
        super(ModStructures.ARASAKA_SUB_LAB_PIECE, tag);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        // Все базовые поля (BoundingBox, orientation) сериализует StructurePiece
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                            RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pos) {
        BlockState blackConcrete = Blocks.CONCRETE.black().defaultBlockState();
        BlockState grayConcrete = Blocks.CONCRETE.gray().defaultBlockState();
        BlockState redConcrete = Blocks.CONCRETE.red().defaultBlockState();
        BlockState cyanConcrete = Blocks.CONCRETE.cyan().defaultBlockState();
        BlockState blackstone = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState seaLantern = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState redGlass = Blocks.STAINED_GLASS.red().defaultBlockState();
        BlockState cyanGlass = Blocks.STAINED_GLASS.cyan().defaultBlockState();
        BlockState ironBars = Blocks.IRON_BARS.defaultBlockState();
        BlockState ironBlock = Blocks.IRON_BLOCK.defaultBlockState();
        BlockState slab = Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState();

        // 1) Герметичная бронированная коробка (y=0..8) и полое пространство внутри
        this.generateBox(level, chunkBox, 0, 0, 0, WIDTH - 1, HEIGHT - 1, DEPTH - 1,
                blackstone, Blocks.AIR.defaultBlockState(), false);
        // Пол и потолок из тёмного бетона
        this.generateBox(level, chunkBox, 1, 0, 1, WIDTH - 2, 0, DEPTH - 2, grayConcrete, grayConcrete, false);
        this.generateBox(level, chunkBox, 1, HEIGHT - 2, 1, WIDTH - 2, HEIGHT - 2, DEPTH - 2, blackConcrete, blackConcrete, false);

        // Внутренние несущие колонны и красная неоновая линия вдоль стен
        for (int z = 2; z <= DEPTH - 3; z += 4) {
            this.generateBox(level, chunkBox, 1, 1, z, 1, 6, z, blackConcrete, blackConcrete, false);
            this.generateBox(level, chunkBox, WIDTH - 2, 1, z, WIDTH - 2, 6, z, blackConcrete, blackConcrete, false);
        }
        this.generateBox(level, chunkBox, 1, 5, 1, 1, 5, DEPTH - 2, redGlass, redGlass, false);
        this.generateBox(level, chunkBox, WIDTH - 2, 5, 1, WIDTH - 2, 5, DEPTH - 2, redGlass, redGlass, false);

        // 2) Центральный коридор (x=8..12, z=1..11) с направляющими и верхним неоном
        this.generateBox(level, chunkBox, 9, 0, 1, 11, 0, 11, blackConcrete, blackConcrete, false);
        this.generateBox(level, chunkBox, 10, 0, 1, 10, 0, 10, redConcrete, redConcrete, false);
        for (int z = 2; z <= 10; z += 2) {
            this.placeBlock(level, seaLantern, 10, 6, z, chunkBox);
            this.placeBlock(level, redGlass, 9, 6, z, chunkBox);
            this.placeBlock(level, redGlass, 11, 6, z, chunkBox);
        }

        // Перегородки между коридором и крыльями (x=7 и x=13, с широкими проходами z=4..6)
        this.generateBox(level, chunkBox, 7, 1, 1, 7, 6, 10, blackConcrete, blackConcrete, false);
        this.generateBox(level, chunkBox, 13, 1, 1, 13, 6, 10, blackConcrete, blackConcrete, false);
        this.generateAirBox(level, chunkBox, 7, 1, 4, 7, 3, 6);
        this.generateAirBox(level, chunkBox, 13, 1, 4, 13, 3, 6);
        this.generateBox(level, chunkBox, 7, 2, 8, 7, 3, 9, cyanGlass, cyanGlass, false);
        this.generateBox(level, chunkBox, 13, 2, 8, 13, 3, 9, cyanGlass, cyanGlass, false);

        // 3) Левое крыло (x=2..6, z=2..9): Серверные стойки Арасаки
        this.generateBox(level, chunkBox, 2, 0, 2, 6, 0, 9, blackConcrete, blackConcrete, false);
        this.placeBlock(level, cyanConcrete, 4, 0, 5, chunkBox);
        this.placeBlock(level, seaLantern, 4, 6, 5, chunkBox);
        // Две линии серверных стоек
        for (int z : new int[]{2, 3, 7, 8}) {
            for (int sx : new int[]{2, 3, 5}) {
                this.placeBlock(level, Blocks.CHISELED_BOOKSHELF.defaultBlockState(), sx, 1, z, chunkBox);
                this.placeBlock(level, Blocks.OBSERVER.defaultBlockState(), sx, 2, z, chunkBox);
                this.placeBlock(level, Blocks.CHISELED_BOOKSHELF.defaultBlockState(), sx, 3, z, chunkBox);
                this.placeBlock(level, ironBars, sx, 4, z, chunkBox);
            }
        }
        // Ядро охлаждения сервера
        this.placeBlock(level, seaLantern, 2, 1, 5, chunkBox);
        this.placeBlock(level, cyanGlass, 2, 2, 5, chunkBox);
        this.placeBlock(level, seaLantern, 2, 3, 5, chunkBox);

        // 4) Правое крыло (x=14..18, z=2..9): Кибер-лаборатория и биотрубки
        this.placeBlock(level, seaLantern, 16, 6, 5, chunkBox);
        // Стеклянные крио-капсулы по углам лаборатории
        for (int z : new int[]{2, 8}) {
            this.placeBlock(level, ironBlock, 18, 1, z, chunkBox);
            this.placeBlock(level, cyanGlass, 18, 2, z, chunkBox);
            this.placeBlock(level, cyanGlass, 18, 3, z, chunkBox);
            this.placeBlock(level, seaLantern, 18, 4, z, chunkBox);
        }
        // Лабораторный стол в центре правого крыла
        this.generateBox(level, chunkBox, 16, 1, 4, 16, 1, 6, ironBlock, ironBlock, false);
        this.placeBlock(level, Blocks.BREWING_STAND.defaultBlockState(), 16, 2, 4, chunkBox);
        this.placeBlock(level, Blocks.SOUL_LANTERN.defaultBlockState(), 16, 2, 6, chunkBox);
        this.placeBlock(level, Blocks.CAULDRON.defaultBlockState(), 18, 1, 5, chunkBox);

        // 5) Дальний отсек (z=11..15): Запертая оружейная комната с 2 элитными кейсами (Тир 5)
        this.generateBox(level, chunkBox, 1, 1, 11, WIDTH - 2, 6, 11, blackConcrete, blackConcrete, false);
        // Бронированные решётчатые окна в оружейную
        this.generateBox(level, chunkBox, 4, 2, 11, 7, 3, 11, ironBars, ironBars, false);
        this.generateBox(level, chunkBox, 13, 2, 11, 16, 3, 11, ironBars, ironBars, false);
        // Железная дверь с кнопками
        this.placeBlock(level, Blocks.AIR.defaultBlockState(), 10, 1, 11, chunkBox);
        this.placeBlock(level, Blocks.AIR.defaultBlockState(), 10, 2, 11, chunkBox);
        BlockState doorLower = Blocks.IRON_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        BlockState doorUpper = doorLower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        this.placeBlock(level, doorLower, 10, 1, 11, chunkBox);
        this.placeBlock(level, doorUpper, 10, 2, 11, chunkBox);
        this.placeBlock(level, Blocks.STONE_BUTTON.defaultBlockState(), 9, 2, 10, chunkBox);
        this.placeBlock(level, Blocks.STONE_BUTTON.defaultBlockState(), 9, 2, 12, chunkBox);
        // Неоновая табличка-подсветка над входом в оружейную
        this.generateBox(level, chunkBox, 8, 4, 11, 12, 4, 11, redGlass, redGlass, false);
        this.generateBox(level, chunkBox, 9, 4, 12, 11, 4, 12, seaLantern, seaLantern, false);

        // Постаменты и 2 элитных кейса Арасаки (Тир 5) в оружейной
        this.generateBox(level, chunkBox, 5, 1, 14, 15, 1, 14, slab, slab, false);
        this.placeBlock(level, seaLantern, 6, 6, 13, chunkBox);
        this.placeBlock(level, seaLantern, 10, 6, 13, chunkBox);
        this.placeBlock(level, seaLantern, 14, 6, 13, chunkBox);
        this.placeBlock(level, redConcrete, 10, 0, 13, chunkBox);

        placeArasakaCase(level, chunkBox, 7, 1, 15, Direction.NORTH, 5);
        placeArasakaCase(level, chunkBox, 13, 1, 15, Direction.NORTH, 5);

        // 6) Спавн 4–5 элитных оперативников Арасаки
        int guardCount = 4 + random.nextInt(2); // 4..5
        int[][] spots = {
                {10, 1, 3},
                {10, 1, 8},
                {4, 1, 5},
                {15, 1, 5},
                {10, 1, 13}
        };
        for (int i = 0; i < guardCount && i < spots.length; i++) {
            spawnArasakaGuard(level, chunkBox, random, spots[i][0], spots[i][1], spots[i][2]);
        }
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
