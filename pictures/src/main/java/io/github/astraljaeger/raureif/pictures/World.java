package io.github.astraljaeger.raureif.pictures;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** The worlds in which pictures are taken. Scenes in the same one follow each other, because a new one takes time. */
enum World {
    /** As any new world, with the usual settings of all mods. */
    LAND(24, true, WorldPresets::createNormalWorldDimensions),

    /** A flat meadow at the usual height, for everything that is built. */
    MEADOW(7, false, World::meadow);

    /** The highest block of the meadow. */
    static final int GROUND = 63;

    final long seed;
    final boolean hasStructures;
    final Function<RegistryAccess, WorldDimensions> dimensions;

    World(long seed, boolean hasStructures, Function<RegistryAccess, WorldDimensions> dimensions) {
        this.seed = seed;
        this.hasStructures = hasStructures;
        this.dimensions = dimensions;
    }

    private static WorldDimensions meadow(RegistryAccess registries) {
        FlatLevelGeneratorSettings settings = new FlatLevelGeneratorSettings(
                        Optional.of(HolderSet.empty()),
                        registries.registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS),
                        List.of())
                .withBiomeAndLayers(
                        List.of(
                                new FlatLayerInfo(1, Blocks.BEDROCK),
                                new FlatLayerInfo(GROUND + 60, Blocks.STONE),
                                new FlatLayerInfo(3, Blocks.DIRT),
                                new FlatLayerInfo(1, Blocks.GRASS_BLOCK)),
                        Optional.of(HolderSet.empty()),
                        registries.registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS));
        settings.setDecoration(); // grass and flowers
        settings.setAddLakes(); // only those of the list above, so none. Otherwise, lava of the plains burns the trees
        return WorldPresets.createNormalWorldDimensions(registries)
                .replaceOverworldGenerator(registries, new FlatLevelSource(settings));
    }
}
