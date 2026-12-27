package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Saves the calendar with the overworld, once for the whole world. */
final class CalendarData extends SavedData {
    private static final String FILE = KernMod.ID + "_calendar";
    private static final String ELAPSED_TICKS = "elapsed_ticks";
    private static final String FORMAT = "format";
    private static final int CURRENT_FORMAT = 1;

    private static final Factory<CalendarData> FACTORY =
            new Factory<>(() -> new CalendarData(new WorldCalendar()), CalendarData::load);

    private final WorldCalendar calendar;

    private CalendarData(WorldCalendar calendar) {
        this.calendar = calendar;
    }

    static CalendarData of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    WorldCalendar calendar() {
        return calendar;
    }

    private static CalendarData load(CompoundTag tag, HolderLookup.Provider registries) {
        return new CalendarData(new WorldCalendar(Math.max(0, tag.getLong(ELAPSED_TICKS))));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt(FORMAT, CURRENT_FORMAT);
        tag.putLong(ELAPSED_TICKS, calendar.elapsedTicks());
        return tag;
    }
}
