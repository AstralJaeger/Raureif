package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;

/**
 * Rejects a share of all growth attempts. The game fires the event for every attempt, also for those that then fail by
 * its own chance, so both chances multiply.
 */
final class CropGrowthListener {
    private final ClimateApi climate;

    CropGrowthListener(ClimateApi climate) {
        this.climate = climate;
    }

    void onCropGrow(CropGrowEvent.Pre event) {
        // If another mod has already decided, that stays. An accepted attempt is left to the game and other mods.
        if (event.getResult() == CropGrowEvent.Pre.Result.DEFAULT
                && climate.isActive()
                && WetterConfig.GROWTH.getAsBoolean()
                && event.getLevel() instanceof ServerLevel level
                && !accepts(level, event.getPos(), event.getState())) {
            event.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
        }
    }

    /** Rolls first, and then only asks for what can still change the outcome. The heat source is by far the slowest. */
    private boolean accepts(ServerLevel level, BlockPos pos, BlockState crop) {
        PlantClimate plant = PlantEntry.climate(crop);
        if (plant == null) {
            return true;
        }
        float slowdown = (float) WetterConfig.SLOWDOWN.getAsDouble();
        float roll = level.getRandom().nextFloat();
        if (roll >= CropGrowth.chance(CropGrowth.fastest(plant), slowdown)) {
            return false;
        }
        boolean seasonal = climate.hasSeasons(level);
        float temperature = seasonal ? climate.dayTemperature(level, pos) : 0f;
        float outdoor = seasonal
                ? OutdoorGrowth.speed(climate, level, plant, temperature)
                : CropGrowth.withoutSeasons(plant);
        if (roll < CropGrowth.chance(outdoor, slowdown)) {
            return true;
        }
        // Above the crop, because bamboo itself keeps the rain off its own block. The game does the same for farmland.
        if (roll < CropGrowth.chance(CropGrowth.inRain(outdoor), slowdown)
                && level.isRaining()
                && level.isRainingAt(pos.above())) {
            return true;
        }
        if (!seasonal) {
            return false;
        }
        float sheltered = CropGrowth.sheltered(
                plant, temperature, outdoor, Frost.roofKeepsOutCold(climate, level));
        if (roll >= CropGrowth.chance(CropGrowth.heated(plant, temperature, sheltered), slowdown)
                || !climate.isSheltered(level, pos)) {
            return false;
        }
        return roll < CropGrowth.chance(sheltered, slowdown)
                || climate.hasHeatSourceNearby(level, pos, CropGrowth.HEAT_RADIUS);
    }
}
