package io.github.astraljaeger.raureif.wetter.platform;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import org.jetbrains.annotations.Nullable;

/** Until when the snow and ice of a chunk are up to date, in calendar time. {@link CatchUp} does the rest. */
final class GroundTime {
    static final AttachmentType<GroundTime> TYPE =
            AttachmentType.builder(GroundTime::new).serialize(new Serializer()).build();
    static final String NAME = "ground_time";

    static final long UNKNOWN = -1;

    private static final int VERSION = 1;
    private static final String VERSION_KEY = "version";
    private static final String ERA_KEY = "era";
    private static final String GROUND_KEY = "ground";

    /** Only there if a stream waits. */
    private static final String STREAMS_KEY = "streams";

    private static final String GENERATED_KEY = "generated";

    /** Until when snow, ice and still water are up to date. */
    long ground = UNKNOWN;

    /**
     * The same for streams. It is older while one waits for a neighbour that has its beginning or its end. If there are
     * others in the chunk, they can then get some turns twice, which only shows in the first days of a frost or a thaw.
     */
    long streams = UNKNOWN;

    boolean streamsWait;

    /** Whether all ice is still that of the world generator. */
    boolean generated;

    /** Not saved. Null if nothing can go on from a neighbour. */
    @Nullable
    ChunkCatchUp.Rest rest;

    /** Times from another era of the weather log mean nothing. */
    private int era;

    private long saved = UNKNOWN;

    GroundTime() {}

    static GroundTime ofNewChunk() {
        GroundTime time = new GroundTime();
        time.generated = true;
        return time;
    }

    boolean isStale(long now, int currentEra, long most) {
        return ground == UNKNOWN || era != currentEra || ground > now || now - ground > most;
    }

    /** Forgets times that mean nothing any more. */
    void enter(long now, int currentEra) {
        if (era != currentEra || ground > now) {
            ground = UNKNOWN;
        }
        if (era != currentEra || streams > now) {
            streams = UNKNOWN;
        }
        era = currentEra;
    }

    /** The game gives this chunk its turns, so it stays up to date by itself. Only a stream may still have to wait. */
    void live(long now) {
        reach(now);
        rest = null;
    }

    void reach(long now) {
        ground = Math.max(ground, now);
        if (!streamsWait) {
            streams = ground;
        }
    }

    void keep(@Nullable ChunkCatchUp.Rest left, boolean isStreamLeft) {
        rest = left;
        streamsWait = isStreamLeft;
        if (!streamsWait) {
            streams = ground;
        }
    }

    /** Whether the time in the file is older than this. */
    boolean isSavedOlderThan(long ticks) {
        return ground != UNKNOWN && ground - saved > ticks;
    }

    private static final class Serializer implements IAttachmentSerializer<CompoundTag, GroundTime> {
        @Override
        public GroundTime read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            GroundTime time = new GroundTime();
            // A chunk from a later version counts as one that nobody has visited.
            if (tag.getInt(VERSION_KEY) == VERSION) {
                time.era = tag.getInt(ERA_KEY);
                time.ground = tag.contains(GROUND_KEY) ? Math.max(UNKNOWN, tag.getLong(GROUND_KEY)) : UNKNOWN;
                time.streamsWait = tag.contains(STREAMS_KEY);
                time.streams = time.streamsWait ? Math.max(UNKNOWN, tag.getLong(STREAMS_KEY)) : time.ground;
                time.generated = tag.getBoolean(GENERATED_KEY);
                time.saved = time.ground;
            }
            return time;
        }

        @Override
        @Nullable
        public CompoundTag write(GroundTime time, HolderLookup.Provider provider) {
            CompoundTag tag = new CompoundTag();
            tag.putInt(VERSION_KEY, VERSION);
            tag.putInt(ERA_KEY, time.era);
            tag.putLong(GROUND_KEY, time.ground);
            if (time.streamsWait) {
                tag.putLong(STREAMS_KEY, time.streams);
            }
            if (time.generated) {
                tag.putBoolean(GENERATED_KEY, true);
            }
            time.saved = time.ground;
            return tag;
        }
    }
}
