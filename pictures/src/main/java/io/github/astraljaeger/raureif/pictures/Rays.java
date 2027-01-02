package io.github.astraljaeger.raureif.pictures;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

/** What one sees in a direction, by the blocks of the world. Looks through glass, which the game itself does not do for this. */
final class Rays {
    static final double FARTHEST = 200;

    record Hit(BlockPos pos, BlockState state, double distance) {
        String block() {
            return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        }

        int detail() {
            if (state.hasProperty(SnowLayerBlock.LAYERS)) {
                return state.getValue(SnowLayerBlock.LAYERS);
            }
            if (state.getOptionalValue(BlockStateProperties.LIT).orElse(false)) {
                return 1;
            }
            return state.getBlock() instanceof CropBlock crop ? 100 * crop.getAge(state) / crop.getMaxAge() : 0;
        }
    }

    private Rays() {}

    /** @return null for the sky */
    @Nullable
    static Hit look(BlockGetter level, Vec3 from, Vec3 direction) {
        Vec3 to = from.add(direction.scale(FARTHEST));
        return BlockGetter.traverseBlocks(from, to, level, (blocks, pos) -> hit(blocks, pos, from, to), blocks -> null);
    }

    @Nullable
    private static Hit hit(BlockGetter level, BlockPos pos, Vec3 from, Vec3 to) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES)) {
            return null;
        }
        BlockHitResult hit = state.getShape(level, pos).clip(from, to, pos);
        if (!state.getFluidState().isEmpty()) {
            BlockHitResult fluid = state.getFluidState().getShape(level, pos).clip(from, to, pos);
            hit = hit == null ? fluid : hit;
        }
        return hit == null ? null : new Hit(pos.immutable(), state, hit.getLocation().distanceTo(from));
    }
}
