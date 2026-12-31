package io.github.astraljaeger.raureif.wege.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/** Finds remains by the rules of the game, without making any chunk. */
final class Remains {
    private static final ResourceLocation STRUCTURE = ResourceLocation.fromNamespaceAndPath(WegeMod.ID, "remain");
    private static final ResourceKey<StructureSet> SET = ResourceKey.create(
            Registries.STRUCTURE_SET, ResourceLocation.fromNamespaceAndPath(WegeMod.ID, "remains"));

    record Found(ChunkPos chunk, RemainPiece piece) {}

    private Remains() {}

    static RemainStructure structure(ServerLevel level) {
        return (RemainStructure) level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(STRUCTURE);
    }

    static RandomSpreadStructurePlacement placement(ServerLevel level) {
        return (RandomSpreadStructurePlacement) level.registryAccess()
                .registryOrThrow(Registries.STRUCTURE_SET)
                .getOrThrow(SET)
                .placement();
    }

    /** The one that a chunk gets, if it is asked at all. */
    static Optional<Found> at(ServerLevel level, ChunkPos chunk) {
        RemainStructure structure = structure(level);
        Structure.GenerationContext any = TestLevels.context(level, chunk);
        Structure.GenerationContext context = new Structure.GenerationContext(
                any.registryAccess(),
                any.chunkGenerator(),
                any.biomeSource(),
                any.randomState(),
                any.structureTemplateManager(),
                any.seed(),
                chunk,
                any.heightAccessor(),
                structure.biomes()::contains);
        return structure.findValidGenerationPoint(context)
                .map(start -> new Found(chunk, (RemainPiece) start.getPiecesBuilder().build().pieces().getFirst()));
    }

    /** The first ones around the middle of the world. */
    static List<Found> find(ServerLevel level, int count, Predicate<RemainPiece> wanted) {
        RandomSpreadStructurePlacement placement = placement(level);
        List<Found> found = new ArrayList<>();
        for (int ring = 0; ring < 40; ring++) {
            for (int i = -ring; i <= ring; i++) {
                for (int j = -ring; j <= ring; j += Math.abs(i) == ring ? 1 : 2 * ring) {
                    ChunkPos chunk = placement.getPotentialStructureChunk(
                            level.getSeed(), i * placement.spacing(), j * placement.spacing());
                    at(level, chunk).filter(remain -> wanted.test(remain.piece)).ifPresent(found::add);
                    if (found.size() >= count) {
                        return found;
                    }
                }
            }
        }
        throw new IllegalStateException("only " + found.size() + " of " + count);
    }
}
