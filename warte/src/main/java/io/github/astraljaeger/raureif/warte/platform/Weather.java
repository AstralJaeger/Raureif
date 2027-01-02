package io.github.astraljaeger.raureif.warte.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ForecastSource;
import java.util.function.BooleanSupplier;

/** Who a station asks for the weather to come. Only tests replace it. */
final class Weather {
    static BooleanSupplier isKnown;
    static ForecastSource source;

    static {
        reset();
    }

    private Weather() {}

    static void reset() {
        ClimateApi climate = ClimateApi.get();
        isKnown = climate::hasForecast;
        source = climate::forecast;
    }
}
