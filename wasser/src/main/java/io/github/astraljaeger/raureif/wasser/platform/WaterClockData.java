package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.wasser.domain.WaterClock;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

/** Saves with each dimension how long it was dry and how long it rained, and whether there is a drought. */
final class WaterClockData extends SavedData {
    static final String FILE = WasserMod.ID + "_clock";

    private static final String FORMAT = "format";
    private static final String ERA = "era";
    private static final String DRY = "dry";
    private static final String RAIN = "rain";
    private static final String SINCE_RAIN = "since_rain";
    private static final String LAST = "last";
    private static final String DROUGHT = "drought";
    private static final String CALLED_OFF = "called_off";

    private static final Factory<WaterClockData> FACTORY = new Factory<>(WaterClockData::fresh, WaterClockData::load);

    private final WaterClock clock;

    private WaterClockData(WaterClock clock) {
        this.clock = clock;
    }

    /** For a dimension without one. No chunk knows its era, so all are full. */
    static WaterClockData fresh() {
        return new WaterClockData(new WaterClock(ThreadLocalRandom.current().nextInt()));
    }

    static WaterClockData of(DimensionDataStorage storage) {
        return storage.computeIfAbsent(FACTORY, FILE);
    }

    WaterClock clock() {
        return clock;
    }

    /** If this throws, the game logs the error and starts with a new clock. Every chunk is then full. */
    private static WaterClockData load(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.getInt(FORMAT) != WaterClock.FORMAT || !tag.contains(LAST, Tag.TAG_LONG)) {
            throw new IllegalArgumentException("Unknown format " + tag.getInt(FORMAT) + ", or damaged");
        }
        return new WaterClockData(WaterClock.restore(new WaterClock.Saved(
                tag.getInt(ERA),
                tag.getLong(DRY),
                tag.getLong(RAIN),
                tag.getLong(SINCE_RAIN),
                tag.getLong(LAST),
                tag.getBoolean(DROUGHT),
                tag.getBoolean(CALLED_OFF))));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        WaterClock.Saved saved = clock.save();
        tag.putInt(FORMAT, WaterClock.FORMAT);
        tag.putInt(ERA, saved.era());
        tag.putLong(DRY, saved.dryTicks());
        tag.putLong(RAIN, saved.rainTicks());
        tag.putLong(SINCE_RAIN, saved.sinceRain());
        tag.putLong(LAST, saved.last());
        tag.putBoolean(DROUGHT, saved.drought());
        tag.putBoolean(CALLED_OFF, saved.calledOff());
        return tag;
    }
}
