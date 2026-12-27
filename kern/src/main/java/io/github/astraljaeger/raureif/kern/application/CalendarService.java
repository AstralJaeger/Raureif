package io.github.astraljaeger.raureif.kern.application;

import io.github.astraljaeger.raureif.kern.api.DayChangedEvent;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.kern.api.SeasonChangedEvent;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.Event;

/** Moves the calendar and tells other mods when the day or season changes. */
public final class CalendarService {
    private final IntSupplier seasonLength;
    private final Consumer<Event> publisher;

    public CalendarService(IntSupplier seasonLength, Consumer<Event> publisher) {
        this.seasonLength = seasonLength;
        this.publisher = publisher;
    }

    public void tick(MinecraftServer server, WorldCalendar calendar) {
        if (calendar.advance()) {
            // Read once, because the setting can change at any moment when its file is edited.
            int length = seasonLength.getAsInt();
            CalendarDate yesterday = new WorldCalendar(calendar.elapsedTicks() - 1).date(length);
            publish(server, yesterday, calendar.date(length));
        }
    }

    /** Jumps to a day within the current year. */
    public SeasonInfo moveTo(MinecraftServer server, WorldCalendar calendar, Season season, int dayOfSeason) {
        CalendarDate before = calendar.date(seasonLength.getAsInt());
        CalendarDate after = new CalendarDate(before.year(), toDomain(season), dayOfSeason, before.seasonLength());
        calendar.moveTo(after);
        publish(server, before, after);
        return toApi(after);
    }

    public SeasonInfo info(WorldCalendar calendar) {
        return toApi(calendar.date(seasonLength.getAsInt()));
    }

    private void publish(MinecraftServer server, CalendarDate before, CalendarDate after) {
        if (before.equals(after)) {
            return;
        }
        SeasonInfo previous = toApi(before);
        SeasonInfo current = toApi(after);
        if (before.season() != after.season()) {
            publisher.accept(new SeasonChangedEvent(server, previous, current));
        }
        publisher.accept(new DayChangedEvent(server, previous, current));
    }

    public static SeasonInfo toApi(CalendarDate date) {
        Season season = Season.valueOf(date.season().name());
        return new SeasonInfo(season, date.dayOfSeason(), date.seasonLength(), date.dayOfYear(), date.year());
    }

    private static io.github.astraljaeger.raureif.kern.domain.Season toDomain(Season season) {
        return io.github.astraljaeger.raureif.kern.domain.Season.valueOf(season.name());
    }
}
