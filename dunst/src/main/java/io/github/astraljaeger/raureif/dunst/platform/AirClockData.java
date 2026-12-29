package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.domain.AirClock;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

/** Saves with each dimension how long it was dry and how long it rained. */
final class AirClockData extends SavedData {
    static final String FILE = DunstMod.ID + "_clock";

    private static final String FORMAT = "format";
    private static final String ERA = "era";
    private static final String DRY = "dry";
    private static final String RAIN = "rain";
    private static final String RAINING_FOR = "raining_for";

    private static final Factory<AirClockData> FACTORY = new Factory<>(AirClockData::fresh, AirClockData::load);

    private final AirClock clock;

    private AirClockData(AirClock clock) {
        this.clock = clock;
    }

    /** For a dimension without one. No chunk knows its era, so all air is clean. */
    static AirClockData fresh() {
        return new AirClockData(new AirClock(ThreadLocalRandom.current().nextInt()));
    }

    static AirClockData of(DimensionDataStorage storage) {
        return storage.computeIfAbsent(FACTORY, FILE);
    }

    static AirClock clock(ServerLevel level) {
        return of(level.getDataStorage()).clock;
    }

    void advance(int ticks, boolean isRaining) {
        clock.advance(ticks, isRaining);
        setDirty();
    }

    /** While smoke is switched off. */
    void interrupt() {
        if (clock.rainingFor() > 0) {
            clock.interrupt();
            setDirty();
        }
    }

    /** If this throws, the game logs the error and starts with a new clock. All air is then clean. */
    private static AirClockData load(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.getInt(FORMAT) != AirClock.FORMAT || !tag.contains(DRY, Tag.TAG_LONG)) {
            throw new IllegalArgumentException("Unknown format " + tag.getInt(FORMAT) + ", or damaged");
        }
        return new AirClockData(AirClock.restore(new AirClock.Saved(
                tag.getInt(ERA), tag.getLong(DRY), tag.getLong(RAIN), tag.getLong(RAINING_FOR))));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        AirClock.Saved saved = clock.save();
        tag.putInt(FORMAT, AirClock.FORMAT);
        tag.putInt(ERA, saved.era());
        tag.putLong(DRY, saved.dryTicks());
        tag.putLong(RAIN, saved.rainTicks());
        tag.putLong(RAINING_FOR, saved.rainingFor());
        return tag;
    }
}
