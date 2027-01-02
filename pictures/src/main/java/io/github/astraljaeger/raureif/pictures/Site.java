package io.github.astraljaeger.raureif.pictures;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

/**
 * Builds something on the meadow. All places are from its middle, and with a height of 0 for the first block above the ground. Only
 * on the server thread.
 */
final class Site {
    private static final List<ResourceKey<ConfiguredFeature<?, ?>>> TREES = List.of(
            TreeFeatures.OAK, TreeFeatures.OAK, TreeFeatures.FANCY_OAK, TreeFeatures.BIRCH, TreeFeatures.BIRCH, TreeFeatures.SPRUCE,
            TreeFeatures.SPRUCE, TreeFeatures.PINE);

    final ServerLevel level;
    private final BlockPos middle;

    Site(ServerLevel level, BlockPos middle) {
        this.level = level;
        this.middle = middle.atY(World.GROUND + 1);
    }

    static Block block(String name) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(name)).orElseThrow();
    }

    /** For blocks of a mod that has no API, because nobody else needs one. */
    static BlockState with(BlockState state, String property, String value) {
        return with(state, state.getBlock().getStateDefinition().getProperty(property), value);
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow());
    }

    BlockPos at(int x, int y, int z) {
        return middle.offset(x, y, z);
    }

    void set(int x, int y, int z, BlockState state) {
        level.setBlock(at(x, y, z), state, Block.UPDATE_ALL);
    }

    void set(int x, int y, int z, Block block) {
        set(x, y, z, block.defaultBlockState());
    }

    /** Both corners belong to it. */
    void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    set(x, y, z, block);
                }
            }
        }
    }

    /** Removes grass, flowers and the few trees of the meadow, and makes the ground even. */
    void clear(int x0, int z0, int x1, int z1) {
        fill(x0, 0, z0, x1, 24, z1, Blocks.AIR);
        fill(x0, -1, z0, x1, -1, z1, Blocks.GRASS_BLOCK);
    }

    /** A mixed wood. Always the same one for the same area. */
    void wood(int x0, int z0, int x1, int z1, int trees) {
        RandomSource random = RandomSource.create(x0 * 31L + z0);
        var features = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        for (int i = 0; i < trees; i++) {
            BlockPos pos = at(x0 + random.nextInt(x1 - x0 + 1), 0, z0 + random.nextInt(z1 - z0 + 1));
            level.getChunk(pos);
            features.getOrThrow(TREES.get(random.nextInt(TREES.size())))
                    .place(level, level.getChunkSource().getGenerator(), random, pos);
        }
    }

    void tree(int x, int z, ResourceKey<ConfiguredFeature<?, ?>> kind) {
        level.registryAccess()
                .registryOrThrow(Registries.CONFIGURED_FEATURE)
                .getOrThrow(kind)
                .place(level, level.getChunkSource().getGenerator(), RandomSource.create(x * 31L + z), at(x, 0, z));
    }
}
