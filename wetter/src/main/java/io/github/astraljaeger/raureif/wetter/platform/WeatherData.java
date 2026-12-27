package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jetbrains.annotations.Nullable;

/**
 * Saves the plan of the current season with its dimension. The events themselves are saved, so a plan stays as it is
 * when an update plans differently.
 */
final class WeatherData extends SavedData {
    static final String FILE = WetterMod.ID + "_weather";

    private static final String FORMAT = "format";
    private static final int CURRENT_FORMAT = 1;
    private static final String SEASON_INDEX = "season_index";
    private static final String SEASON_LENGTH = "season_length";
    private static final String EVENTS = "events";
    private static final String TYPE = "type";
    private static final String WARNING = "warning";
    private static final String START = "start";
    private static final String END = "end";
    private static final String ANNOUNCED = "announced";

    private static final Factory<WeatherData> FACTORY = new Factory<>(WeatherData::new, WeatherData::load);

    @Nullable
    private SeasonSchedule schedule;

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
        setDirty();
    }

    /** If this throws, the game logs the error and starts with an empty object, so the season is planned again. */
    private static WeatherData load(CompoundTag tag, HolderLookup.Provider registries) {
        int format = tag.getInt(FORMAT);
        if (format != CURRENT_FORMAT) {
            throw new IllegalArgumentException("Unknown format of the weather plan: " + format);
        }
        List<PlannedEvent> events = new ArrayList<>();
        for (Tag entry : tag.getList(EVENTS, Tag.TAG_COMPOUND)) {
            CompoundTag event = (CompoundTag) entry;
            WeatherEvent type = byId(event.getString(TYPE));
            // Null for an event from a newer version.
            if (type != null) {
                events.add(new PlannedEvent(
                        type,
                        event.getLong(WARNING),
                        event.getLong(START),
                        event.getLong(END),
                        event.getBoolean(ANNOUNCED)));
            }
        }
        WeatherData data = new WeatherData();
        data.schedule = new SeasonSchedule(tag.getLong(SEASON_INDEX), tag.getInt(SEASON_LENGTH), events);
        return data;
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
            CompoundTag entry = new CompoundTag();
            entry.putString(TYPE, event.type().id());
            entry.putLong(WARNING, event.warning());
            entry.putLong(START, event.start());
            entry.putLong(END, event.end());
            entry.putBoolean(ANNOUNCED, event.announced());
            events.add(entry);
        }
        tag.putInt(FORMAT, CURRENT_FORMAT);
        tag.putLong(SEASON_INDEX, schedule.seasonIndex());
        tag.putInt(SEASON_LENGTH, schedule.seasonLength());
        tag.put(EVENTS, events);
        return tag;
    }
}
