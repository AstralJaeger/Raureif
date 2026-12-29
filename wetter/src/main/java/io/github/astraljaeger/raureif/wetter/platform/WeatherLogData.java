package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.WeatherLog;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

/** Saves with each dimension when it was night, when it rained and when there was a blizzard. */
final class WeatherLogData extends SavedData {
    static final String FILE = WetterMod.ID + "_weather_log";

    private static final String FORMAT = "format";
    private static final String ERA = "era";
    private static final String SEASON_LENGTH = "season_length";
    private static final String LAST = "last";
    private static final String ENTRIES = "entries";

    private static final Factory<WeatherLogData> FACTORY = new Factory<>(
            () -> new WeatherLogData(new WeatherLog(ThreadLocalRandom.current().nextInt())), WeatherLogData::load);

    private final WeatherLog log;

    private WeatherLogData(WeatherLog log) {
        this.log = log;
    }

    static WeatherLogData of(DimensionDataStorage storage) {
        return storage.computeIfAbsent(FACTORY, FILE);
    }

    WeatherLog log() {
        return log;
    }

    /** If this throws, the game logs the error and starts with an empty log. Every chunk is then new to it. */
    private static WeatherLogData load(CompoundTag tag, HolderLookup.Provider registries) {
        if (!tag.contains(ENTRIES, Tag.TAG_LONG_ARRAY)) {
            throw new IllegalArgumentException("A weather log without entries");
        }
        return new WeatherLogData(WeatherLog.restore(
                tag.getInt(FORMAT),
                tag.getInt(ERA),
                tag.getInt(SEASON_LENGTH),
                tag.getLong(LAST),
                tag.getLongArray(ENTRIES)));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt(FORMAT, WeatherLog.FORMAT);
        tag.putInt(ERA, log.era());
        tag.putInt(SEASON_LENGTH, log.seasonLength());
        tag.putLong(LAST, log.last());
        tag.putLongArray(ENTRIES, log.entries());
        return tag;
    }
}
