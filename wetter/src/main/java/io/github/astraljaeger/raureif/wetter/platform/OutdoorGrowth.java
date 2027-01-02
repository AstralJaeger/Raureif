package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth;
import io.github.astraljaeger.raureif.wetter.domain.CropPlace;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Brings the date of Kern into the growth of plants. */
final class OutdoorGrowth {
    private static final long TICKS_PER_DAY = 24_000;

    private OutdoorGrowth() {}

    /**
     * The place of a crop. Only for dimensions with seasons.
     *
     * @param pos of the crop itself, right above its soil
     * @param crop what grows there, or anything else to ask about an ordinary crop
     */
    static CropPlace place(ClimateApi climate, ServerLevel level, BlockPos pos, BlockState crop, PlantClimate plant) {
        float heat = Heatwave.heat(climate, level);
        float temperature = climate.dayTemperature(level, pos);
        return new CropPlace(
                plant,
                temperature,
                seasonFactor(climate, level),
                Frost.roofKeepsOutCold(climate, level, pos, temperature) || climate.hasGreenhouseRoof(level, pos),
                heat > 0 && Heatwave.isOnWetFarmland(level, pos, crop) ? heat : 0f);
    }

    /** Whether something near a crop below a roof is as warm or as cold as its place needs. By far the slowest question. */
    static boolean hasWhatItNeeds(ClimateApi climate, ServerLevel level, BlockPos pos, CropPlace place) {
        return place.needsCooling() ? climate.isCooled(level, pos) : climate.isWarmed(level, pos);
    }

    /**
     * Speed of a plant under the open sky in dry weather, whatever it stands on. Only for dimensions with seasons.
     *
     * @param temperature by day at the plant
     */
    static float speed(ClimateApi climate, ServerLevel level, PlantClimate plant, float temperature) {
        return CropGrowth.outdoor(plant, temperature, seasonFactor(climate, level));
    }

    private static float seasonFactor(ClimateApi climate, ServerLevel level) {
        long year = 4 * TICKS_PER_DAY * climate.season(level).seasonLength();
        return CropGrowth.seasonFactor((double) (climate.calendarTime(level) % year) / year);
    }
}
