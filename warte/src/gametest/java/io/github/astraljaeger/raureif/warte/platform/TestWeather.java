package io.github.astraljaeger.raureif.warte.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Forecast;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/** The weather to come, as a test wants it. The calendar stands still meanwhile, because nobody is online. */
final class TestWeather {
    static final String NAME = "Test storm";

    private static boolean isFixed;

    /** Up to when a station has asked. */
    static long asked;

    private TestWeather() {}

    /** @param forecasts null for a dimension without weather */
    static void fix(@Nullable List<Forecast> forecasts) {
        isFixed = true;
        Weather.isKnown = () -> true;
        Weather.source = (level, pos, until) -> {
            asked = until;
            return forecasts == null ? null : forecasts.stream().filter(each -> each.warning() <= until).toList();
        };
    }

    static void reset() {
        isFixed = false;
        Weather.reset();
    }

    static boolean isFixed() {
        return isFixed;
    }

    /** @param warning in how many ticks. It starts 2,400 ticks later, and lasts half a day. */
    static Forecast storm(ServerLevel level, long warning, boolean reachesHere, boolean isHarmful) {
        long from = ClimateApi.get().calendarTime(level) + warning;
        return new Forecast(
                ResourceLocation.fromNamespaceAndPath(WarteMod.ID, "test"),
                Component.literal(NAME),
                Forecast.Kind.STORM,
                reachesHere,
                isHarmful,
                from,
                from + 2_400,
                from + 14_400);
    }
}
