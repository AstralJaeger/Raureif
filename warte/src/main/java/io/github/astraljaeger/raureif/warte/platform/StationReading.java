package io.github.astraljaeger.raureif.warte.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Forecast;
import io.github.astraljaeger.raureif.warte.domain.Days;
import io.github.astraljaeger.raureif.warte.domain.Distance;
import io.github.astraljaeger.raureif.warte.domain.Reach;
import io.github.astraljaeger.raureif.warte.domain.Signal;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * All that a station knows. Its sign, its signal and its page are made from this alone, and so will be what a computer reads. So none of
 * them can know more than the others.
 *
 * @param reach how far it sees, in ticks
 * @param isFarthest whether it will never see farther, unless somebody builds something into it
 * @param danger when the danger starts for which it gives a redstone signal, or {@link #NO_DANGER}
 * @param days today and the next two days. Empty if the station is blind
 */
record StationReading(
        Status status, long reach, boolean isFarthest, boolean hasBarometer, long danger, List<Day> days) {
    static final long NO_DANGER = -1;

    enum Status {
        /** No mod here plans the weather, or Raureif is switched off. */
        UNKNOWN,
        /** In this dimension. */
        NO_WEATHER,
        ROOF,
        WATCHING
    }

    /**
     * @param id null from so far away that nobody can tell what it is
     * @param name null if the ID is
     */
    record Outlook(
            Forecast.Kind kind,
            @Nullable ResourceLocation id,
            @Nullable Component name,
            Distance distance,
            boolean reachesHere,
            boolean isHarmful) {}

    /** @param goesOn whether it has begun on an earlier day */
    record Share(Outlook outlook, boolean goesOn) {}

    /** @param shares of all weather that belongs to this day, from the most important one on */
    record Day(Days.Sight sight, List<Share> shares) {}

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
        Days days = Days.of(now, level.getDayTime(), reach);
        return new StationReading(
                Status.WATCHING,
                reach,
                reach == Reach.most(seasonLength, hasBarometer),
                hasBarometer,
                danger,
                IntStream.range(0, Days.SHOWN).mapToObj(day -> day(forecasts, days, day)).toList());
    }

    private static Day day(List<Forecast> forecasts, Days days, int day) {
        List<Share> shares = forecasts.stream()
                .filter(each -> days.isOn(each.start(), each.end(), day))
                .sorted(Comparator.comparing(Forecast::reachesHere)
                        .thenComparing(Forecast::isHarmful)
                        .reversed()
                        .thenComparing(Forecast::start))
                .map(each -> new Share(outlook(each, days.now()), days.goesOn(each.start(), day)))
                .toList();
        Days.Sight sight = days.sight(day);
        // The warning for it can be in sight already, and it only comes after that.
        return new Day(sight == Days.Sight.NONE && !shares.isEmpty() ? Days.Sight.PART : sight, shares);
    }

    private static Outlook outlook(Forecast forecast, long now) {
        Distance distance = Distance.of(now, forecast.start());
        boolean isFar = distance == Distance.LATER;
        return new Outlook(
                forecast.kind(),
                isFar ? null : forecast.id(),
                isFar ? null : forecast.name(),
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
        return hasSignal() ? Sign.DANGER : isAnythingComing() ? Sign.COMING : Sign.CALM;
    }

    /** So the mast never shows more than the page. */
    private boolean isAnythingComing() {
        return days.stream().flatMap(day -> day.shares().stream()).anyMatch(share -> share.outlook().reachesHere());
    }
}
