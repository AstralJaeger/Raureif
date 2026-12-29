package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.domain.Air;
import io.github.astraljaeger.raureif.dunst.domain.Clearing;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import org.jetbrains.annotations.Nullable;

/**
 * The air of a loaded chunk, and what is saved of it. A chunk without this has clean air. If the data are damaged or from a later
 * version, it is clean too.
 */
final class ChunkAir {
    static final AttachmentType<ChunkAir> TYPE = AttachmentType.<ChunkAir>builder(() -> {
                throw new IllegalStateException("Only AirRules makes these");
            })
            .serialize(new Serializer())
            .build();
    static final String NAME = "air";

    static final int UNKNOWN = -1;

    /** Ticks after which a chunk is saved again although nothing has changed. */
    private static final long LONGEST_UNSAVED = 12_000;

    private static final int VERSION = 1;
    private static final String VERSION_KEY = "version";
    private static final String SMOKE_KEY = "smoke";
    private static final String ERA_KEY = "era";
    private static final String DRY_KEY = "dry";
    private static final String RAIN_KEY = "rain";
    private static final String HEAVY_KEY = "heavy";

    final Air air;

    /** Whether there was heavy smog since the air was clear for the last time. */
    boolean wasHeavy;

    // Not saved

    /** As everybody else sees it. It only changes together with an event. */
    int stage = UNKNOWN;

    /** Measured each minute. Null until then. */
    @Nullable
    Clearing clearing;

    /** The last rain for which other mods were asked whether it may be acid here, and the answer. */
    int askedForRain = -1;

    boolean isAcid;

    private double savedSmoke;
    private long savedAt;

    ChunkAir(Air air) {
        this.air = air;
    }

    /**
     * Once in each turn. The game writes a chunk again and again if it is told so each time, so this waits until the change is
     * worth it. When a chunk is unloaded or the server stops, it is saved anyway.
     */
    void markForSaving(LevelChunk chunk) {
        long now = air.dryTicks() + air.rainTicks();
        if (Math.abs(air.smoke() - savedSmoke) > Math.max(Air.TRACE, savedSmoke / 100) || now - savedAt >= LONGEST_UNSAVED) {
            savedSmoke = air.smoke();
            savedAt = now;
            chunk.setUnsaved(true);
        }
    }

    private static final class Serializer implements IAttachmentSerializer<CompoundTag, ChunkAir> {
        @Override
        public ChunkAir read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            boolean known = tag.getInt(VERSION_KEY) == VERSION;
            ChunkAir air = new ChunkAir(new Air(
                    known ? tag.getDouble(SMOKE_KEY) : 0,
                    tag.getInt(ERA_KEY),
                    tag.getLong(DRY_KEY),
                    tag.getLong(RAIN_KEY)));
            air.wasHeavy = known && tag.getBoolean(HEAVY_KEY);
            air.savedSmoke = air.air.smoke();
            air.savedAt = air.air.dryTicks() + air.air.rainTicks();
            return air;
        }

        @Override
        @Nullable
        public CompoundTag write(ChunkAir air, HolderLookup.Provider provider) {
            if (air.air.smoke() == 0) {
                return null;
            }
            CompoundTag tag = new CompoundTag();
            tag.putInt(VERSION_KEY, VERSION);
            tag.putDouble(SMOKE_KEY, air.air.smoke());
            tag.putInt(ERA_KEY, air.air.era());
            tag.putLong(DRY_KEY, air.air.dryTicks());
            tag.putLong(RAIN_KEY, air.air.rainTicks());
            if (air.wasHeavy) {
                tag.putBoolean(HEAVY_KEY, true);
            }
            return tag;
        }
    }
}
