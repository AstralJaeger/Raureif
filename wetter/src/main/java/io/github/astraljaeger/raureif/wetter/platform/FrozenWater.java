package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.platform.GroundMixinPlugin.Part;
import it.unimi.dsi.fastutil.ints.AbstractInt2ByteMap;
import it.unimi.dsi.fastutil.ints.Int2ByteMap;
import it.unimi.dsi.fastutil.ints.Int2ByteOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntIterator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Which ice in a chunk Wetter has made, and from what water. Everything else belongs to players or to the world, and is
 * never turned into the water that is stored here.
 *
 * <p>An entry is dropped as soon as anything else sets or replaces the ice, see {@link #onBlockSet}. A lost entry only
 * means that the ice stays.
 */
public final class FrozenWater {
    /** No entry. */
    static final byte NONE = -1;

    /** A source that feeds no stream. */
    static final byte STILL = 0;

    /** A source that feeds a stream. The numbers from 1 to 15 are the level of flowing water, as in the game. */
    static final byte SPRING = 16;

    static final AttachmentType<FrozenWater> TYPE =
            AttachmentType.builder(FrozenWater::new).serialize(new Serializer()).build();
    static final String NAME = "frozen_water";

    private static final int VERSION = 1;
    private static final String VERSION_KEY = "version";
    private static final String TIME_KEY = "time";
    private static final String BLOCKS_KEY = "blocks";
    private static final int KIND_BITS = 5;
    private static final int LOWEST_Y = -2048;

    /** Whether Wetter itself is setting a block. Only changed on the server thread. */
    private static boolean writing;

    private final Int2ByteOpenHashMap kinds = new Int2ByteOpenHashMap();

    /** Entries by column, because most have none. */
    private final short[] inColumn = new short[256];

    /** When the chunk was saved while the entries were kept up to date. */
    private long savedAt;

    private FrozenWater() {
        kinds.defaultReturnValue(NONE);
    }

    static boolean isIce(BlockState state) {
        return state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE);
    }

    /** What the ice at this position was, or {@link #NONE}. An entry that does not fit the block is dropped. */
    static byte kind(LevelChunk chunk, BlockPos pos) {
        FrozenWater data = chunk.getExistingDataOrNull(TYPE);
        if (data == null) {
            return NONE;
        }
        byte kind = data.kinds.get(key(pos));
        if (kind != NONE && !chunk.getBlockState(pos).is(isSource(kind) ? Blocks.ICE : Blocks.PACKED_ICE)) {
            remove(chunk, pos);
            return NONE;
        }
        return kind;
    }

    /** Whether Wetter has made any ice in a chunk that is still there. */
    static boolean isAnyIn(LevelChunk chunk) {
        FrozenWater data = chunk.getExistingDataOrNull(TYPE);
        return data != null && !data.kinds.isEmpty();
    }

    static boolean isSource(byte kind) {
        return kind == STILL || kind == SPRING;
    }

    private void put(int key, byte kind) {
        if (kinds.put(key, kind) == NONE) {
            inColumn[key & 0xFF]++;
        }
    }

    /**
     * The highest entry in a column if it lies below something that was built later.
     *
     * @param top the highest block of the column
     */
    @Nullable
    static BlockPos covered(LevelChunk chunk, BlockPos top) {
        FrozenWater data = chunk.getExistingDataOrNull(TYPE);
        int column = column(top.getX(), top.getZ());
        // In most columns with ice, it is the highest block itself.
        if (data == null || data.inColumn[column] == 0 || data.kinds.containsKey(key(top))) {
            return null;
        }
        int highest = -1;
        for (IntIterator keys = data.kinds.keySet().iterator(); keys.hasNext(); ) {
            int key = keys.nextInt();
            if ((key & 0xFF) == column) {
                highest = Math.max(highest, key);
            }
        }
        int y = (highest >> 8) + LOWEST_Y;
        return y < top.getY() ? top.atY(y) : null;
    }

    /** All entries, those at the beginning of a stream first. */
    static List<BlockPos> positions(LevelChunk chunk) {
        FrozenWater data = chunk.getExistingDataOrNull(TYPE);
        if (data == null) {
            return List.of();
        }
        List<Int2ByteMap.Entry> entries = new ArrayList<>();
        for (Int2ByteMap.Entry entry : data.kinds.int2ByteEntrySet()) {
            entries.add(new AbstractInt2ByteMap.BasicEntry(entry.getIntKey(), entry.getByteValue()));
        }
        entries.sort(Comparator.comparingInt(entry -> orderInStream(entry.getByteValue())));
        List<BlockPos> positions = new ArrayList<>(entries.size());
        for (Int2ByteMap.Entry entry : entries) {
            int key = entry.getIntKey();
            positions.add(chunk.getPos().getBlockAt(key & 15, (key >> 8) + LOWEST_Y, key >> 4 & 15));
        }
        return positions;
    }

    /** Falling water has the levels from 8. It comes before what runs on the ground. */
    private static int orderInStream(byte kind) {
        return kind == SPRING ? 0 : kind >= 8 ? 1 : 1 + kind;
    }

    /**
     * Counts ice as water that Wetter has frozen, without changing it. Only for ice that certainly nobody has placed.
     */
    static void adopt(LevelChunk chunk, BlockPos pos) {
        chunk.getData(TYPE).put(key(pos), STILL);
        chunk.setUnsaved(true);
    }

    /** Turns water into ice, without updates for the blocks around, and remembers what it was. */
    static void freeze(ServerLevel level, LevelChunk chunk, BlockPos pos, byte kind) {
        set(level, pos, (isSource(kind) ? Blocks.ICE : Blocks.PACKED_ICE).defaultBlockState());
        chunk.getData(TYPE).put(key(pos), kind);
        chunk.setUnsaved(true);
    }

    /** Replaces the ice and forgets it. */
    static void thaw(ServerLevel level, LevelChunk chunk, BlockPos pos, BlockState water) {
        remove(chunk, pos);
        set(level, pos, water);
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        writing = true;
        try {
            GroundBlocks.set(level, pos, state);
        } finally {
            writing = false;
        }
    }

    /** @return whether there was an entry */
    private static boolean remove(LevelChunk chunk, BlockPos pos) {
        FrozenWater data = chunk.getExistingDataOrNull(TYPE);
        if (data == null || data.kinds.remove(key(pos)) == NONE) {
            return false;
        }
        data.inColumn[column(pos.getX(), pos.getZ())]--;
        chunk.setUnsaved(true);
        if (data.kinds.isEmpty()) {
            chunk.removeData(TYPE);
        }
        return true;
    }

    /**
     * Called by the mixin after anything has set a block in a chunk: players, pistons, explosions, commands, structures
     * and other mods. This runs for every block of the game that changes, so it must be fast.
     *
     * @param before null if the block was the same before
     */
    public static void onBlockSet(LevelChunk chunk, BlockPos pos, @Nullable BlockState before, BlockState after) {
        // Ice on ice counts too: it may now belong to a player.
        if (!isIce(after) && (before == null || !isIce(before))) {
            return;
        }
        if (!writing
                && chunk.getLevel() instanceof ServerLevel level
                && ClimateApi.get().isActive()
                && remove(chunk, pos)) {
            WaterIce.INSTANCE.onIceLost(level, pos);
        }
    }

    /** Whether changes are noticed. If not, no entry can be trusted later. */
    private static boolean isTracking() {
        return ClimateApi.get().isActive() && GroundMixinPlugin.isInPlace(Part.POSITIONS);
    }

    /** Notes that the entries are right. While Raureif is off, the old note stays, and no longer fits the chunk. */
    static void onSave(ChunkDataEvent.Save event) {
        CompoundTag attachments = event.getData().getCompound(AttachmentHolder.ATTACHMENTS_NBT_KEY);
        String key = WetterMod.ID + ":" + NAME;
        if (attachments.contains(key, Tag.TAG_COMPOUND) && isTracking()) {
            attachments.getCompound(key).putLong(TIME_KEY, event.getData().getLong("LastUpdate"));
        }
    }

    /**
     * Drops all entries of a chunk that was saved while Raureif was off, because its ice may have been replaced then. Can
     * be called on any thread, before anything else sees the chunk.
     */
    static void onLoad(ChunkDataEvent.Load event) {
        if (event.getChunk() instanceof LevelChunk chunk && isTracking()) {
            FrozenWater data = chunk.getExistingDataOrNull(TYPE);
            if (data != null
                    && (data.kinds.isEmpty() || data.savedAt != event.getData().getLong("LastUpdate"))) {
                chunk.removeData(TYPE);
            }
        }
    }

    private static int column(int x, int z) {
        return x & 15 | (z & 15) << 4;
    }

    /** Fits into 20 bits, for heights from -2048 to 2047. */
    private static int key(BlockPos pos) {
        return column(pos.getX(), pos.getZ()) | pos.getY() - LOWEST_Y << 8;
    }

    /** A number for each block: position and kind. A river that is completely frozen takes about 1 KB per chunk. */
    private static final class Serializer implements IAttachmentSerializer<CompoundTag, FrozenWater> {
        @Override
        public FrozenWater read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            FrozenWater data = new FrozenWater();
            // Nobody knows what a later version stores, so its ice stays.
            if (tag.getInt(VERSION_KEY) == VERSION) {
                data.savedAt = tag.getLong(TIME_KEY);
                for (int block : tag.getIntArray(BLOCKS_KEY)) {
                    byte kind = (byte) (block & (1 << KIND_BITS) - 1);
                    if (kind <= SPRING) {
                        data.put(block >>> KIND_BITS, kind);
                    }
                }
            }
            return data;
        }

        @Override
        @Nullable
        public CompoundTag write(FrozenWater data, HolderLookup.Provider provider) {
            if (data.kinds.isEmpty()) {
                return null;
            }
            int[] blocks = new int[data.kinds.size()];
            int i = 0;
            for (Int2ByteMap.Entry entry : data.kinds.int2ByteEntrySet()) {
                blocks[i++] = entry.getIntKey() << KIND_BITS | entry.getByteValue();
            }
            CompoundTag tag = new CompoundTag();
            tag.putInt(VERSION_KEY, VERSION);
            tag.putLong(TIME_KEY, data.savedAt);
            tag.putIntArray(BLOCKS_KEY, blocks);
            return tag;
        }
    }
}
