package io.github.astraljaeger.raureif.pictures;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Finds places in natural land by what the noises say, without any chunk. Only on the server thread. */
final class Places {
    private static final int REACH = 4_000;
    private static final int STEP = 80;

    /** Blocks from one look at the biome to the next around a place, and how many there are in each direction. */
    private static final int LOOK = 32;

    private static final int LOOKS = 5;

    /** Of these many, the shape of the land decides. */
    private static final int FINALISTS = 24;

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

    /** Where a spruce forest meets another one. */
    static BlockPos mixedForest(ServerLevel level) {
        Predicate<Holder<Biome>> spruce = any(List.of(Biomes.TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA));
        Predicate<Holder<Biome>> forest = any(List.of(Biomes.FOREST, Biomes.BIRCH_FOREST));
        return best(level, around -> Math.min(around.share(spruce), around.share(forest)) * 2
                + around.share(spruce)
                + around.share(forest));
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

    /** From 0 for flat land to 0.5 for hills. Less for mountains, where it is much colder. */
    private static double relief(ServerLevel level, BlockPos pos) {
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
        double spread = Math.sqrt(Math.max(0, squares / 9 - mean * mean));
        return Math.min(spread, 12) / 24 - Math.max(0, mean - 90) / 40;
    }

    /** The nearest one that the game would build. */
    static BlockPos structure(ServerLevel level, ResourceKey<Structure> structure) {
        var found = level.getChunkSource()
                .getGenerator()
                .findNearestMapStructure(
                        level,
                        HolderSet.direct(level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(structure)),
                        level.getSharedSpawnPos(),
                        100,
                        false);
        if (found == null) {
            throw new IllegalStateException("There is no " + structure.location());
        }
        return found.getFirst();
    }
}
