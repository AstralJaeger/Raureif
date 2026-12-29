package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.wasser.domain.Reserve;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import org.jetbrains.annotations.Nullable;

/**
 * What a chunk has used of its water, and the water that waits for more. A chunk without this is full. If the data are damaged
 * or from a later version, it is full too.
 */
final class ChunkWater {
    static final AttachmentType<ChunkWater> TYPE =
            AttachmentType.builder(ChunkWater::new).serialize(new Serializer()).build();
    static final String NAME = "water";

    /** Any more are not remembered. They fill when the water next to them moves. */
    static final int MOST_WAITING = 64;

    private static final int VERSION = 1;
    private static final String VERSION_KEY = "version";
    private static final String USED_KEY = "used";
    private static final String ERA_KEY = "era";
    private static final String DRY_KEY = "dry";
    private static final String RAIN_KEY = "rain";
    private static final String WAITING_KEY = "waiting";

    private static final int LOWEST_Y = -2048;

    /** Blocks between a chunk and water that waits for it, at most: beside a block that a source of this chunk feeds. */
    private static final int OUTSIDE = 2;

    Reserve reserve = new Reserve();

    /** Oldest first. They can be in a neighbour, up to two blocks away. */
    private final IntLinkedOpenHashSet waiting = new IntLinkedOpenHashSet();

    boolean isWaiting() {
        return !waiting.isEmpty();
    }

    int waiting() {
        return waiting.size();
    }

    /** @return whether anything has changed */
    boolean await(ChunkPos chunk, BlockPos pos) {
        return waiting.size() < MOST_WAITING && waiting.add(key(chunk, pos));
    }

    BlockPos takeFirst(ChunkPos chunk) {
        int key = waiting.removeFirstInt();
        return new BlockPos(
                chunk.getMinBlockX() + (key & 31) - OUTSIDE,
                (key >> 10) + LOWEST_Y,
                chunk.getMinBlockZ() + (key >> 5 & 31) - OUTSIDE);
    }

    /** 5 bits each for x and z, because they can be outside, and 12 for the height. */
    private static int key(ChunkPos chunk, BlockPos pos) {
        return pos.getX() - chunk.getMinBlockX() + OUTSIDE
                | pos.getZ() - chunk.getMinBlockZ() + OUTSIDE << 5
                | pos.getY() - LOWEST_Y << 10;
    }

    /** After every change. Drops the data of a chunk that is full, so that it is as if nobody had been there. */
    static void changed(LevelChunk chunk, ChunkWater water) {
        if (water.reserve.isFull() && !water.isWaiting()) {
            chunk.removeData(TYPE);
        }
        chunk.setUnsaved(true);
    }

    private static final class Serializer implements IAttachmentSerializer<CompoundTag, ChunkWater> {
        @Override
        public ChunkWater read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            ChunkWater water = new ChunkWater();
            if (tag.getInt(VERSION_KEY) == VERSION) {
                water.reserve = new Reserve(
                        tag.getDouble(USED_KEY), tag.getInt(ERA_KEY), tag.getLong(DRY_KEY), tag.getLong(RAIN_KEY));
                for (int key : tag.getIntArray(WAITING_KEY)) {
                    if (water.waiting.size() < MOST_WAITING && isValid(key)) {
                        water.waiting.add(key);
                    }
                }
            }
            return water;
        }

        private static boolean isValid(int key) {
            return key >>> 22 == 0 && (key & 31) < 16 + 2 * OUTSIDE && (key >> 5 & 31) < 16 + 2 * OUTSIDE;
        }

        @Override
        @Nullable
        public CompoundTag write(ChunkWater water, HolderLookup.Provider provider) {
            if (water.reserve.isFull() && !water.isWaiting()) {
                return null;
            }
            CompoundTag tag = new CompoundTag();
            tag.putInt(VERSION_KEY, VERSION);
            tag.putDouble(USED_KEY, water.reserve.used());
            tag.putInt(ERA_KEY, water.reserve.era());
            tag.putLong(DRY_KEY, water.reserve.dryTicks());
            tag.putLong(RAIN_KEY, water.reserve.rainTicks());
            if (water.isWaiting()) {
                tag.putIntArray(WAITING_KEY, water.waiting.toIntArray());
            }
            return tag;
        }
    }
}
