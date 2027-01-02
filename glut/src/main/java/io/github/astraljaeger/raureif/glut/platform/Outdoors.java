package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.minecraft.world.level.levelgen.Heightmap;

/** What the weather does to everything that holds water. */
final class Outdoors {
    private Outdoors() {}

    /** What falls on the top of a block right now. Only {@code isRainingAt} knows that Wetter lets rain fall as snow where it is cold. */
    static Precipitation falling(ServerLevel level, BlockPos pos) {
        BlockPos above = pos.above();
        if (level.isRainingAt(above)) {
            return Precipitation.RAIN;
        }
        boolean isSnowedOn = level.isRaining()
                && level.canSeeSky(above)
                && level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, above).getY() <= above.getY()
                && level.getBiome(above).value().hasPrecipitation();
        return isSnowedOn ? Precipitation.SNOW : Precipitation.NONE;
    }

    /**
     * By the same rule as still water with Wetter, except that a roof helps. Only for places without one. The slowest question comes
     * last.
     *
     * @param ice degrees by day at which it freezes
     */
    static boolean isFrosty(ClimateApi climate, ServerLevel level, BlockPos pos, float ice) {
        return GlutConfig.FREEZES.getAsBoolean()
                && climate.hasSeasons(level)
                && climate.dayTemperature(level, pos) <= ice
                && !climate.isWarmed(level, pos);
    }
}
