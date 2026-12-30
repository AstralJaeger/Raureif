package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.RainSpell;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jetbrains.annotations.Nullable;

/**
 * Saves the plan of the current season with its dimension. The events and the rain themselves are saved, so a plan stays
 * as it is when an update plans differently.
 */
final class WeatherData extends SavedData {
    static final String FILE = WetterMod.ID + "_weather";

    private static final String FORMAT = "format";
    private static final int CURRENT_FORMAT = 1;
    private static final String SEASON_INDEX = "season_index";
    private static final String SEASON_LENGTH = "season_length";

    /** Missing in files from before a world could start on another day than the first. */
    private static final String CALENDAR_START = "calendar_start";

    private static final String EVENTS = "events";
    private static final String TYPE = "type";
    private static final String WARNING = "warning";
    private static final String START = "start";
    private static final String END = "end";
    private static final String ANNOUNCED = "announced";

    /** Missing in files from before an event of an operator could have a warning. */
    private static final String MANUAL = "manual";

    /** The event that other mods have been told about, if there is one, and whether it had started for them. */
    private static final String TOLD = "told";

    private static final String STARTED = "started";

    /** Start and end of each spell. Missing in files from before there was rain. */
    private static final String RAIN = "rain";

    private static final Factory<WeatherData> FACTORY = new Factory<>(WeatherData::new, WeatherData::load);

    // Not saved, because the game saves its own weather.
    private final VanillaSky vanillaSky = new VanillaSky();

    private EventReport report = new EventReport();

    @Nullable
    private SeasonSchedule schedule;

    private long calendarStart;
    private boolean rainMissing;

    static WeatherData of(DimensionDataStorage storage) {
        return storage.computeIfAbsent(FACTORY, FILE);
    }

    /** The last plan that was made, or null if there is none yet or the file was damaged. */
    @Nullable
    SeasonSchedule schedule() {
        return schedule;
    }

    void setSchedule(SeasonSchedule schedule) {
        this.schedule = schedule;
        rainMissing = false;
        setDirty();
    }

    /**
     * The start of the calendar that the plan was made for. Kern only saves its calendar once time has passed in it, so the
     * start can still move after the first plan. Harmful events could then come too early.
     */
    long calendarStart() {
        return calendarStart;
    }

    void setCalendarStart(long calendarStart) {
        this.calendarStart = calendarStart;
        setDirty();
    }

    /** Whether the file is from before there was rain, so it still has to be planned around the saved events. */
    boolean isRainMissing() {
        return rainMissing;
    }

    /** Brings the plan into the weather of the game. */
    VanillaSky vanillaSky() {
        return vanillaSky;
    }

    /** Tells other mods about the events. */
    EventReport report() {
        return report;
    }

    /** If this throws, the game logs the error and starts with an empty object, so the season is planned again. */
    private static WeatherData load(CompoundTag tag, HolderLookup.Provider registries) {
        int format = tag.getInt(FORMAT);
        if (format != CURRENT_FORMAT) {
            throw new IllegalArgumentException("Unknown format of the weather plan: " + format);
        }
        List<PlannedEvent> events = new ArrayList<>();
        for (Tag entry : tag.getList(EVENTS, Tag.TAG_COMPOUND)) {
            PlannedEvent event = loadEvent((CompoundTag) entry);
            if (event != null) {
                events.add(event);
            }
        }
        WeatherData data = new WeatherData();
        data.calendarStart = tag.getLong(CALENDAR_START);
        data.rainMissing = !tag.contains(RAIN);
        data.schedule =
                new SeasonSchedule(tag.getLong(SEASON_INDEX), tag.getInt(SEASON_LENGTH), events, loadRain(tag));
        data.report = loadReport(tag.getCompound(TOLD));
        return data;
    }

    /** If this part is damaged, the plan is still good. */
    private static EventReport loadReport(CompoundTag told) {
        try {
            return new EventReport(loadEvent(told), told.getBoolean(STARTED));
        } catch (IllegalArgumentException e) {
            return new EventReport();
        }
    }

    /** @return null if there is none, or for an event from a newer version */
    @Nullable
    private static PlannedEvent loadEvent(CompoundTag event) {
        WeatherEvent type = byId(event.getString(TYPE));
        return type == null
                ? null
                : new PlannedEvent(
                        type,
                        event.getLong(WARNING),
                        event.getLong(START),
                        event.getLong(END),
                        event.getBoolean(ANNOUNCED),
                        event.contains(MANUAL)
                                ? event.getBoolean(MANUAL)
                                : event.getLong(WARNING) == event.getLong(START));
    }

    private static CompoundTag saveEvent(PlannedEvent event) {
        CompoundTag entry = new CompoundTag();
        entry.putString(TYPE, event.type().id());
        entry.putLong(WARNING, event.warning());
        entry.putLong(START, event.start());
        entry.putLong(END, event.end());
        entry.putBoolean(ANNOUNCED, event.announced());
        entry.putBoolean(MANUAL, event.isManual());
        return entry;
    }

    private static List<RainSpell> loadRain(CompoundTag tag) {
        long[] times = tag.getLongArray(RAIN);
        if (tag.contains(RAIN) && !tag.contains(RAIN, Tag.TAG_LONG_ARRAY) || times.length % 2 != 0) {
            throw new IllegalArgumentException("Not a list of rain: " + tag.get(RAIN));
        }
        List<RainSpell> rain = new ArrayList<>();
        for (int i = 0; i < times.length; i += 2) {
            rain.add(new RainSpell(times[i], times[i + 1]));
        }
        return rain;
    }

    @Nullable
    private static WeatherEvent byId(String id) {
        for (WeatherEvent type : WeatherEvent.values()) {
            if (type.id().equals(id)) {
                return type;
            }
        }
        return null;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (schedule == null) {
            return tag;
        }
        ListTag events = new ListTag();
        for (PlannedEvent event : schedule.events()) {
            events.add(saveEvent(event));
        }
        tag.putInt(FORMAT, CURRENT_FORMAT);
        tag.putLong(SEASON_INDEX, schedule.seasonIndex());
        tag.putInt(SEASON_LENGTH, schedule.seasonLength());
        tag.putLong(CALENDAR_START, calendarStart);
        tag.put(EVENTS, events);
        if (report.told() != null) {
            CompoundTag told = saveEvent(report.told());
            told.putBoolean(STARTED, report.hasStarted());
            tag.put(TOLD, told);
        }
        if (!rainMissing) {
            tag.putLongArray(
                    RAIN,
                    schedule.rain().stream()
                            .flatMapToLong(spell -> LongStream.of(spell.start(), spell.end()))
                            .toArray());
        }
        return tag;
    }
}
