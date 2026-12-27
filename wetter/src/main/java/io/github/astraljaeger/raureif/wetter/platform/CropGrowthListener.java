package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth;
import io.github.astraljaeger.raureif.wetter.domain.Season;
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
        Season season = season(level);
        float outdoor = CropSpeeds.outdoor(crop, season);
        float slowdown = (float) WetterConfig.SLOWDOWN.getAsDouble();
        float roll = level.getRandom().nextFloat();
        if (roll < CropGrowth.chance(outdoor, slowdown)) {
            return true;
        }
        if (roll >= CropGrowth.chance(CropGrowth.heated(season, outdoor), slowdown) || !climate.isSheltered(level, pos)) {
            return false;
        }
        return roll < CropGrowth.chance(CropGrowth.sheltered(season, outdoor), slowdown)
                || climate.hasHeatSourceNearby(level, pos, CropGrowth.HEAT_RADIUS);
    }

    private Season season(ServerLevel level) {
        SeasonInfo date = climate.hasSeasons(level) ? climate.season(level) : null;
        if (date == null) {
            // A dimension without seasons, such as the Nether. Summer is the season at normal speed.
            return Season.SUMMER;
        }
        return switch (date.season()) {
            case SPRING -> Season.SPRING;
            case SUMMER -> Season.SUMMER;
            case FALL -> Season.FALL;
            case WINTER -> Season.WINTER;
        };
    }
}
