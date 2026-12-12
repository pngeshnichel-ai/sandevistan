package com.smi7i.sandevistan.worldgen;

import com.smi7i.sandevistan.Sandevistan;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/**
 * Регистрация корпоративных структур «Арасаки» в генераторе мира:
 * - {@code sandevistan:arasaka_outpost} — наземный укреплённый аванпост;
 * - {@code sandevistan:arasaka_sub_lab} — подземная секретная лаборатория (Y = -20..30).
 */
public final class ModStructures {
    public static final StructurePieceType ARASAKA_OUTPOST_PIECE = Registry.register(
            BuiltInRegistries.STRUCTURE_PIECE,
            Sandevistan.id("arasaka_outpost_piece"),
            (StructurePieceType.ContextlessType) ArasakaOutpostPiece::new
    );

    public static final StructurePieceType ARASAKA_SUB_LAB_PIECE = Registry.register(
            BuiltInRegistries.STRUCTURE_PIECE,
            Sandevistan.id("arasaka_sub_lab_piece"),
            (StructurePieceType.ContextlessType) ArasakaSubLabPiece::new
    );

    public static final StructureType<ArasakaOutpostStructure> ARASAKA_OUTPOST_TYPE = Registry.register(
            BuiltInRegistries.STRUCTURE_TYPE,
            Sandevistan.id("arasaka_outpost"),
            () -> ArasakaOutpostStructure.CODEC
    );

    public static final StructureType<ArasakaSubLabStructure> ARASAKA_SUB_LAB_TYPE = Registry.register(
            BuiltInRegistries.STRUCTURE_TYPE,
            Sandevistan.id("arasaka_sub_lab"),
            () -> ArasakaSubLabStructure.CODEC
    );

    private ModStructures() {}

    public static void init() {
        // Триггерит статическую инициализацию реестров структур и их частей
    }
}
