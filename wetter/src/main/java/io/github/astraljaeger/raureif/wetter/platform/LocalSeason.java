package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.domain.Season;
import net.minecraft.server.level.ServerLevel;

/** The season that plants in a dimension follow. */
final class LocalSeason {
    private LocalSeason() {}

    static Season of(ClimateApi climate, ServerLevel level) {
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
