package com.smi7i.sandevistan.worldgen;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/**
 * «Аванпост Арасаки» — наземная укреплённая база на равнинах, в пустынях, саваннах и снежных биомах.
 */
public class ArasakaOutpostStructure extends Structure {
    public static final MapCodec<ArasakaOutpostStructure> CODEC = simpleCodec(ArasakaOutpostStructure::new);

    public ArasakaOutpostStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        return onTopOfChunkCenter(context, Heightmap.Types.WORLD_SURFACE_WG,
                builder -> generatePieces(builder, context));
    }

    private static void generatePieces(StructurePiecesBuilder builder, GenerationContext context) {
        int x = context.chunkPos().getMinBlockX();
        int z = context.chunkPos().getMinBlockZ();
        int surfaceY = context.chunkGenerator().getFirstOccupiedHeight(
                x + 7, z + 7, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
        builder.addPiece(new ArasakaOutpostPiece(context.random(), x, surfaceY, z));
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.ARASAKA_OUTPOST_TYPE;
    }
}
