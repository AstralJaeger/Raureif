package io.github.astraljaeger.raureif.pictures;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Finds places in natural land by what the noises say, without any chunk. Only on the server thread. */
final class Places {
    private static final int REACH = 4_000;
    private static final int STEP = 80;

    /** Blocks from one look at the biome to the next around a place, and how many there are in each direction. */
    private static final int LOOK = 32;

    private static final int LOOKS = 5;

    /** Of these many, the shape of the land decides. */
    private static final int FINALISTS = 24;

    /** Blocks between two places from which the nearest village is looked for. */
    private static final int VILLAGES_APART = 1_600;

    private record Rated(BlockPos pos, double score) {}

    /** The biomes around a place. */
    record Around(List<Holder<Biome>> biomes) {
        double share(Predicate<Holder<Biome>> what) {
            return biomes.stream().filter(what).count() / (double) biomes.size();
        }
    }

    private Places() {}

    private static Predicate<Holder<Biome>> any(List<ResourceKey<Biome>> keys) {
        return biome -> keys.stream().anyMatch(biome::is);
    }

    /** A mild forest with a river and some open land, on hills. */
    static BlockPos landscape(ServerLevel level) {
        Predicate<Holder<Biome>> forest = any(
                List.of(Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.FLOWER_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST));
        Predicate<Holder<Biome>> open = any(List.of(Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.MEADOW));
        Predicate<Holder<Biome>> river = biome -> biome.is(BiomeTags.IS_RIVER);
        return best(level, around -> {
            double others = 1 - around.share(forest) - around.share(open) - around.share(river);
            return Math.min(0.6, around.share(forest))
                    + Math.min(0.15, around.share(river)) * 2
                    + Math.min(0.25, around.share(open))
                    - 2 * others;
        });
    }

    /**
     * Where a dark forest meets another one, with some open land. All of it is equally warm, so there can be frost without snow.
     * Spruces only grow by themselves where there is snow by then.
     */
    static BlockPos mixedForest(ServerLevel level) {
        Predicate<Holder<Biome>> dark = any(List.of(Biomes.DARK_FOREST));
        Predicate<Holder<Biome>> forest = any(List.of(Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST));
        Predicate<Holder<Biome>> open = any(List.of(Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS));
        return best(level, around -> 2 * Math.min(0.35, around.share(dark))
                + 2 * Math.min(0.35, around.share(forest))
                + Math.min(0.3, around.share(open)));
    }

    private static BlockPos best(ServerLevel level, ToDoubleFunction<Around> wish) {
        BlockPos start = level.getSharedSpawnPos();
        List<Rated> all = new ArrayList<>();
        for (int x = start.getX() - REACH; x <= start.getX() + REACH; x += STEP) {
            for (int z = start.getZ() - REACH; z <= start.getZ() + REACH; z += STEP) {
                all.add(new Rated(new BlockPos(x, 0, z), wish.applyAsDouble(around(level, x, z))));
            }
        }
        return all.stream()
                .sorted(Comparator.comparingDouble(rated -> -rated.score))
                .limit(FINALISTS)
                .map(rated -> new Rated(rated.pos, rated.score + relief(level, rated.pos)))
                .max(Comparator.comparingDouble(Rated::score))
                .orElseThrow()
                .pos;
    }

    private static Around around(ServerLevel level, int middleX, int middleZ) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        RandomState state = level.getChunkSource().randomState();
        List<Holder<Biome>> biomes = new ArrayList<>();
        for (int i = 0; i < LOOKS * LOOKS; i++) {
            int x = middleX + (i % LOOKS - LOOKS / 2) * LOOK;
            int z = middleZ + (i / LOOKS - LOOKS / 2) * LOOK;
            biomes.add(generator.getBiomeSource().getNoiseBiome(x >> 2, generator.getSeaLevel() >> 2, z >> 2, state.sampler()));
        }
        return new Around(biomes);
    }

    /** @param spread how much heights differ, in blocks */
    private record Heights(double mean, double spread) {}

    private static Heights heights(ServerLevel level, BlockPos pos) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        double sum = 0;
        double squares = 0;
        for (int i = 0; i < 9; i++) {
            int height = generator.getBaseHeight(
                    pos.getX() + (i % 3 - 1) * 48,
                    pos.getZ() + (i / 3 - 1) * 48,
                    Heightmap.Types.OCEAN_FLOOR_WG,
                    level,
                    level.getChunkSource().randomState());
            sum += height;
            squares += height * (double) height;
        }
        double mean = sum / 9;
        return new Heights(mean, Math.sqrt(Math.max(0, squares / 9 - mean * mean)));
    }

    /** From 0 for flat land to 0.5 for hills. Less for mountains, where it is much colder. */
    private static double relief(ServerLevel level, BlockPos pos) {
        Heights heights = heights(level, pos);
        return Math.min(heights.spread, 12) / 24 - Math.max(0, heights.mean - 90) / 40;
    }

    /** Of many villages in plains, one on flat land with forest around it, in which somebody lives. */
    static BlockPos village(ServerLevel level) {
        Predicate<Holder<Biome>> forest = any(
                List.of(Biomes.FOREST, Biomes.BIRCH_FOREST, Biomes.FLOWER_FOREST, Biomes.OLD_GROWTH_BIRCH_FOREST, Biomes.DARK_FOREST));
        Predicate<Holder<Biome>> open = any(List.of(Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS));
        Holder<Structure> kind =
                level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(BuiltinStructures.VILLAGE_PLAINS);
        BlockPos start = level.getSharedSpawnPos();
        Set<BlockPos> villages = new LinkedHashSet<>();
        for (int x = -REACH; x <= REACH; x += VILLAGES_APART) {
            for (int z = -REACH; z <= REACH; z += VILLAGES_APART) {
                var found = level.getChunkSource()
                        .getGenerator()
                        .findNearestMapStructure(level, HolderSet.direct(kind), start.offset(x, 0, z), 100, false);
                if (found != null) {
                    villages.add(found.getFirst());
                }
            }
        }
        return villages.stream()
                .filter(pos -> !isAbandoned(level, pos, kind.value()))
                .map(pos -> {
                    Around around = around(level, pos.getX(), pos.getZ());
                    double others = 1 - around.share(forest) - around.share(open);
                    return new Rated(pos, 2 * Math.min(0.55, around.share(forest)) - 2 * others - heights(level, pos).spread / 12);
                })
                .max(Comparator.comparingDouble(Rated::score))
                .orElseThrow(() -> new IllegalStateException("There is no village in which somebody lives"))
                .pos;
    }

    /** @return the same place, if there is a village in which somebody lives */
    static BlockPos inhabited(ServerLevel level, BlockPos pos) {
        Structure village =
                level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.VILLAGE_PLAINS);
        StructureStart start = level.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS)
                .getStartForStructure(village);
        if (start == null || !start.isValid() || isAbandoned(level, pos, village)) {
            throw new IllegalStateException("Nobody lives at " + pos.toShortString());
        }
        return pos;
    }

    /** Some villages have zombies, cobwebs and no doors. The game builds those of parts of their own. */
    private static boolean isAbandoned(ServerLevel level, BlockPos pos, Structure village) {
        return level.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.STRUCTURE_STARTS)
                .getStartForStructure(village)
                .getPieces()
                .stream()
                .anyMatch(piece -> piece instanceof PoolElementStructurePiece part
                        && part.getElement().toString().contains("/zombie/"));
    }
}
