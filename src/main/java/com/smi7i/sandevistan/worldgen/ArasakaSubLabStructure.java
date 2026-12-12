package com.smi7i.sandevistan.worldgen;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/**
 * «Подземная лаборатория Арасаки» — секретный подземный комплекс на глубине Y = -20..30
 * с бетонными коридорами, неоновой подсветкой, серверными стойками и охраняемой оружейной.
 */
public class ArasakaSubLabStructure extends Structure {
    public static final MapCodec<ArasakaSubLabStructure> CODEC = simpleCodec(ArasakaSubLabStructure::new);

    public ArasakaSubLabStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getMinBlockX();
        int z = context.chunkPos().getMinBlockZ();
        int y = -20 + context.random().nextInt(43); // Y = -20..22 (крыша до Y = 30)
        BlockPos origin = new BlockPos(x, y, z);
        return Optional.of(new GenerationStub(origin, builder -> generatePieces(builder, context, x, y, z)));
    }

    private static void generatePieces(StructurePiecesBuilder builder, GenerationContext context,
                                       int x, int y, int z) {
        builder.addPiece(new ArasakaSubLabPiece(context.random(), x, y, z));
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.ARASAKA_SUB_LAB_TYPE;
    }
}
