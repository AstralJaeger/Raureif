package io.github.astraljaeger.raureif.warte.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Forecast;
import io.github.astraljaeger.raureif.warte.domain.Distance;
import io.github.astraljaeger.raureif.warte.domain.Reach;
import io.github.astraljaeger.raureif.warte.domain.Signal;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * All that a station knows. Its sign, its signal and its page are made from this alone, and so will be what a computer reads. So none of
 * them can know more than the others.
 *
 * @param reach how far it sees, in ticks
 * @param isFarthest whether it will never see farther, unless somebody builds something into it
 * @param danger when the danger starts for which it gives a redstone signal, or {@link #NO_DANGER}
 * @param outlooks in the order of their start
 */
record StationReading(
        Status status, long reach, boolean isFarthest, boolean hasBarometer, long danger, List<Outlook> outlooks) {
    static final long NO_DANGER = -1;

    enum Status {
        /** No mod here plans the weather, or Raureif is switched off. */
        UNKNOWN,
        /** In this dimension. */
        NO_WEATHER,
        ROOF,
        WATCHING
    }

    /** @param name null from so far away that nobody can tell it */
    record Outlook(Forecast.Kind kind, @Nullable Component name, Distance distance, boolean reachesHere, boolean isHarmful) {}

    private static StationReading blind(Status status, boolean hasBarometer) {
        return new StationReading(status, 0, false, hasBarometer, NO_DANGER, List.of());
    }

    /** @param watched ticks for which the station has watched the open sky */
    static StationReading of(ServerLevel level, BlockPos pos, long watched, boolean hasBarometer) {
        if (!Weather.isKnown.getAsBoolean()) {
            return blind(Status.UNKNOWN, hasBarometer);
        }
        ClimateApi climate = ClimateApi.get();
        int seasonLength = climate.season(level).seasonLength();
        long reach = Reach.of(watched, seasonLength, hasBarometer);
        long now = climate.calendarTime(level);
        List<Forecast> forecasts = Weather.source.upcoming(level, pos, now + reach);
        if (forecasts == null) {
            return blind(Status.NO_WEATHER, hasBarometer);
        }
        if (climate.isSheltered(level, pos)) {
            return blind(Status.ROOF, hasBarometer);
        }
        long danger = forecasts.stream()
                .filter(each -> each.reachesHere() && each.isHarmful() && Signal.isOn(now, reach, each.warning(), each.end()))
                .mapToLong(Forecast::start)
                .findFirst()
                .orElse(NO_DANGER);
        return new StationReading(
                Status.WATCHING,
                reach,
                reach == Reach.most(seasonLength, hasBarometer),
                hasBarometer,
                danger,
                forecasts.stream().map(each -> outlook(each, now)).toList());
    }

    private static Outlook outlook(Forecast forecast, long now) {
        Distance distance = Distance.of(now, forecast.start());
        return new Outlook(
                forecast.kind(),
                distance == Distance.LATER ? null : forecast.name(),
                distance,
                forecast.reachesHere(),
                forecast.isHarmful());
    }

    boolean hasSignal() {
        return danger != NO_DANGER;
    }

    Sign sign() {
        if (status != Status.WATCHING) {
            return Sign.BLIND;
        }
        return hasSignal() ? Sign.DANGER : outlooks.stream().anyMatch(Outlook::reachesHere) ? Sign.COMING : Sign.CALM;
    }
}
