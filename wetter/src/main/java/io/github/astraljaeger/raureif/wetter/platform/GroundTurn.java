package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.ChangeBudget;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The turn that the game gives a random column near a player, for everything that Wetter does on the ground. What all parts
 * need is only looked up once. Public only because the mixin runs inside a class of the game.
 */
public final class GroundTurn {
    private GroundTurn() {}

    /** Called by the mixin. Never loads a chunk. */
    public static void onTurn(ServerLevel level, BlockPos column) {
        boolean snow = SnowLayers.INSTANCE.isOn(level);
        boolean ice = WaterIce.INSTANCE.isOn(level);
        LevelChunk chunk =
                snow || ice ? level.getChunkSource().getChunkNow(column.getX() >> 4, column.getZ() >> 4) : null;
        if (chunk == null) {
            return;
        }
        CatchUp.INSTANCE.turn(level, chunk);
        ChangeBudget budget = SnowLayers.INSTANCE.budget(level);
        BlockPos highest = highest(chunk, column.getX(), column.getZ());
        BlockState state = chunk.getBlockState(highest);
        if (snow) {
            SnowLayers.INSTANCE.turn(level, chunk, highest, state, level.random, budget);
        }
        if (ice) {
            // Snow only changes how grass and such look, and never water or ice. So this is still the same block.
            WaterIce.INSTANCE.turn(level, chunk, highest, state, level.random, budget);
        }
    }

    /** The same without leaves. */
    static BlockPos belowLeaves(LevelChunk chunk, BlockPos highest) {
        return highest.atY(
                chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, highest.getX(), highest.getZ()));
    }

    /** The highest block that keeps off rain. Snow is not one. Below the world if the column is empty. */
    static BlockPos highest(LevelChunk chunk, int x, int z) {
        return new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
    }
}
