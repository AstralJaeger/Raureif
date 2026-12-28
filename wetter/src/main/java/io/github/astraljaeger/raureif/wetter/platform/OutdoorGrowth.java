package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import net.minecraft.server.level.ServerLevel;

/** Brings the date of Kern into the growth of plants. */
final class OutdoorGrowth {
    private static final long TICKS_PER_DAY = 24_000;

    private OutdoorGrowth() {}

    /**
     * Speed of a plant under the open sky in dry weather. Only for dimensions with seasons.
     *
     * @param temperature by day at the plant
     */
    static float speed(ClimateApi climate, ServerLevel level, PlantClimate plant, float temperature) {
        long year = 4 * TICKS_PER_DAY * climate.season(level).seasonLength();
        double partOfYear = (double) (climate.calendarTime(level) % year) / year;
        return CropGrowth.outdoor(plant, temperature, CropGrowth.seasonFactor(partOfYear));
    }
}
