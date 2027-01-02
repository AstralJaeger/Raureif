package io.github.astraljaeger.raureif.kern.example;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Forecast;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** The example in the wiki, and nothing else, so that the build proves that it compiles. */
// In the constructor of your mod, nothing is needed for this. Ask it wherever you need it.
public final class ForecastExample {
    /** Whether something harmful begins here within a day. */
    public static boolean isDangerNear(ServerLevel level, BlockPos pos) {
        long now = ClimateApi.get().calendarTime(level);
        List<Forecast> forecasts = ClimateApi.get().forecast(level, pos, now + 24_000);
        return forecasts != null
                && forecasts.stream()
                        .filter(each -> each.reachesHere() && each.isHarmful())
                        .anyMatch(each -> each.start() > now && each.start() <= now + 24_000);
    }
}
