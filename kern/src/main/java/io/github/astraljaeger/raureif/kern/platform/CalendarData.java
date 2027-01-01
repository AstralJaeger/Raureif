package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

/** Saves the calendar with the overworld, once for the whole world. */
final class CalendarData extends SavedData {
    private static final String FILE = KernMod.ID + "_calendar";
    private static final String ELAPSED_TICKS = "elapsed_ticks";

    /** Missing in files from before a world could start on another day than the first. */
    private static final String START_TICKS = "start_ticks";

    private static final String FORMAT = "format";
    private static final int CURRENT_FORMAT = 1;

    private static final Factory<CalendarData> FACTORY = new Factory<>(CalendarData::create, CalendarData::load);

    private final WorldCalendar calendar;
    private final long startTicks;

    // What the players were told last. Not saved, so every start of a world begins without it.
    private long sentDay = -1;
    private int sentSeasonLength;

    private CalendarData(WorldCalendar calendar, long startTicks) {
        this.calendar = calendar;
        this.startTicks = startTicks;
    }

    /**
     * For a world without a calendar. It is only saved once time has passed. So the setting can still be changed on a server
     * that nobody has joined yet, unless its calendar also runs without players.
     */
    private static CalendarData create() {
        WorldCalendar calendar =
                WorldCalendar.startingOn(KernConfig.START_DAY.getAsInt(), KernConfig.SEASON_LENGTH.getAsInt());
        return new CalendarData(calendar, calendar.elapsedTicks());
    }

    static CalendarData of(MinecraftServer server) {
        return of(server.overworld().getDataStorage());
    }

    static CalendarData of(DimensionDataStorage storage) {
        return storage.computeIfAbsent(FACTORY, FILE);
    }

    WorldCalendar calendar() {
        return calendar;
    }

    /** The time at which the calendar of this world has started. */
    long startTicks() {
        return startTicks;
    }

    /**
     * Remembers the current date as sent to the players.
     *
     * @return whether it differs from the one sent before
     */
    boolean markSent(int seasonLength) {
        long day = calendar.day();
        if (day == sentDay && seasonLength == sentSeasonLength) {
            return false;
        }
        sentDay = day;
        sentSeasonLength = seasonLength;
        return true;
    }

    /** If this throws, the game logs the error and starts with a new calendar. The log then still has the old time. */
    private static CalendarData load(CompoundTag tag, HolderLookup.Provider registries) {
        int format = tag.getInt(FORMAT);
        long elapsed = tag.getLong(ELAPSED_TICKS);
        long start = tag.getLong(START_TICKS);
        if (format != CURRENT_FORMAT
                || !tag.contains(ELAPSED_TICKS, Tag.TAG_LONG)
                || elapsed < 0
                || elapsed > WorldCalendar.LATEST
                || start < 0
                || start > WorldCalendar.LATEST) {
            throw new IllegalArgumentException("The calendar is damaged or from a newer version, so this world starts with a new"
                    + " date. An operator can change it with /raureif season set. Format: " + format + ", ticks: " + elapsed
                    + ", start: " + start);
        }
        return new CalendarData(new WorldCalendar(elapsed), start);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt(FORMAT, CURRENT_FORMAT);
        tag.putLong(ELAPSED_TICKS, calendar.elapsedTicks());
        tag.putLong(START_TICKS, startTicks);
        return tag;
    }
}
