package io.github.astraljaeger.raureif.dunst.platform;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Lets the time of this mod pass faster when somebody wants to take a picture. For the project "pictures". */
public final class DunstScene {
    private DunstScene() {}

    /**
     * Minutes in which only smoke goes on, by the same rules as always: machines that are burning now give it off, and it spreads
     * and clears. Only on the server thread.
     *
     * @param pos where to look at the air
     * @param enough smoke at which this stops
     * @return how many minutes it took, at most {@code most}
     */
    public static int burn(ServerLevel level, BlockPos pos, double enough, int most) {
        List<LevelChunk> chunks = LoadedChunks.all(level);
        int minutes = 0;
        while (minutes < most && smoke(level, pos) < enough) {
            AirClockData.of(level.getDataStorage()).advance(LoadedChunks.TICKS_PER_ROUND, level.isRaining());
            chunks.forEach(chunk -> AirRules.INSTANCE.turn(level, chunk, true));
            minutes++;
        }
        return minutes;
    }

    /** As a player there sees it. */
    public static double smoke(ServerLevel level, BlockPos pos) {
        return AirSync.blended(level, level.getChunkAt(pos), pos.getX() + 0.5, pos.getZ() + 0.5);
    }
}
