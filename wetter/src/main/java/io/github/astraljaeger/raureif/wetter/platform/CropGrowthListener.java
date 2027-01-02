package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth;
import io.github.astraljaeger.raureif.wetter.domain.CropPlace;
import io.github.astraljaeger.raureif.wetter.domain.CropPlace.Protection;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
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
        if (!climate.hasSeasons(level)) {
            float speed = CropGrowth.withoutSeasons(plant);
            return roll < CropGrowth.chance(speed, slowdown)
                    || roll < CropGrowth.chance(CropGrowth.inRain(speed), slowdown) && isRainedOn(level, pos);
        }
        CropPlace place = OutdoorGrowth.place(climate, level, pos, crop, plant);
        if (roll < CropGrowth.chance(place.speed(Protection.OPEN_SKY), slowdown)
                || roll < CropGrowth.chance(place.speedInRain(), slowdown) && isWatered(climate, level, pos)) {
            return true;
        }
        if (!climate.isSheltered(level, pos)) {
            return false;
        }
        if (roll < CropGrowth.chance(place.speed(Protection.ROOF), slowdown)) {
            return true;
        }
        Protection best = place.best(climate.hasGreenhouseRoof(level, pos));
        return roll < CropGrowth.chance(place.speed(best), slowdown)
                && OutdoorGrowth.hasWhatItNeeds(climate, level, pos, place);
    }

    /** By rain, or by something that helps as much. Below a roof, only farmland gains from that. */
    static boolean isWatered(ClimateApi climate, ServerLevel level, BlockPos crop) {
        if (isRainedOn(level, crop)) {
            return true;
        }
        for (String condition : WetterConfig.LIKE_RAIN.get()) {
            if (climate.isActiveAt(level, crop, ResourceLocation.parse(condition))) {
                return !climate.isSheltered(level, crop);
            }
        }
        return false;
    }

    /** Asks above the crop, because bamboo itself keeps the rain off its own block. The game does the same for farmland. */
    private static boolean isRainedOn(ServerLevel level, BlockPos crop) {
        return level.isRaining() && level.isRainingAt(crop.above());
    }
}
