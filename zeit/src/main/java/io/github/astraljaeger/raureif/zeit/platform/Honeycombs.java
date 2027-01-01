package io.github.astraljaeger.raureif.zeit.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.zeit.domain.MarkedCube;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import org.jetbrains.annotations.Nullable;

/**
 * Where players have used honeycomb in a chunk. Each place keeps everything within {@link #RADIUS} blocks as it is. A place
 * belongs to its position and not to the block there: only a player ends it, with an axe or by breaking the block. So a building
 * stays protected if an explosion, a piston or a tool like WorldEdit changes that block.
 *
 * <p>If the data cannot be read, nobody knows what is protected. Then everything in the chunk and close to it is.
 */
final class Honeycombs {
    static final AttachmentType<Honeycombs> TYPE = AttachmentType.builder(() -> new Honeycombs(null))
            .serialize(new Serializer())
            .build();
    static final String NAME = "honeycombs";

    /** Blocks in each direction, so that it is a cube. */
    static final int RADIUS = 8;

    private static final int VERSION = 1;
    private static final String VERSION_KEY = "version";
    private static final String PLACES_KEY = "places";

    /** Added to the height, so that it is never below 0. */
    private static final int LOWEST = 2_048;

    /** In the chunk: height, then z, then x. */
    private final IntSet places = new IntOpenHashSet();

    /** What was saved, if it cannot be read. It is written back as it is, for the version that knows it. */
    @Nullable
    private final Tag unreadable;

    private Honeycombs(@Nullable Tag unreadable) {
        this.unreadable = unreadable;
    }

    private static int pack(BlockPos pos) {
        return pos.getY() + LOWEST << 8 | (pos.getZ() & 15) << 4 | pos.getX() & 15;
    }

    private static BlockPos unpack(ChunkPos chunk, int place) {
        return chunk.getBlockAt(place & 15, (place >> 8) - LOWEST, place >> 4 & 15);
    }

    @Nullable
    private static LevelChunk chunk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    /** Whether honeycomb was used on exactly this block. */
    static boolean isAt(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = chunk(level, pos);
        return chunk != null && chunk.hasData(TYPE) && chunk.getData(TYPE).places.contains(pack(pos));
    }

    /** Why a place is protected by honeycomb. The position is null if nobody knows, because a chunk is not loaded or damaged. */
    record Found(@Nullable BlockPos pos) {}

    /** The nearest honeycomb that protects a place, or null. Never loads a chunk. */
    @Nullable
    static Found protecting(ServerLevel level, BlockPos pos) {
        BlockPos nearest = null;
        for (int x = pos.getX() - RADIUS >> 4; x <= pos.getX() + RADIUS >> 4; x++) {
            for (int z = pos.getZ() - RADIUS >> 4; z <= pos.getZ() + RADIUS >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    return new Found(null); // there could be some
                }
                if (!chunk.hasData(TYPE)) {
                    continue;
                }
                Honeycombs data = chunk.getData(TYPE);
                if (data.unreadable != null) {
                    return new Found(null);
                }
                for (int place : data.places) {
                    BlockPos comb = unpack(chunk.getPos(), place);
                    if (reaches(comb, pos)
                            && (nearest == null || comb.distSqr(pos) < nearest.distSqr(pos))) {
                        nearest = comb;
                    }
                }
            }
        }
        return nearest == null ? null : new Found(nearest);
    }

    /**
     * Everything that a chunk protects.
     *
     * @param chunk null if it is not loaded
     */
    static void mark(@Nullable LevelChunk chunk, int x, int z, MarkedCube marked) {
        if (chunk != null && !chunk.hasData(TYPE)) {
            return;
        }
        Honeycombs data = chunk == null ? null : chunk.getData(TYPE);
        if (data == null || data.unreadable != null) {
            AgingRules.markChunk(x, z, RADIUS, marked);
            return;
        }
        for (int place : data.places) {
            BlockPos comb = unpack(chunk.getPos(), place);
            marked.add(comb.getX(), comb.getY(), comb.getZ(), RADIUS);
        }
    }

    private static boolean reaches(BlockPos comb, BlockPos pos) {
        return Math.abs(comb.getX() - pos.getX()) <= RADIUS
                && Math.abs(comb.getY() - pos.getY()) <= RADIUS
                && Math.abs(comb.getZ() - pos.getZ()) <= RADIUS;
    }

    static void add(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        chunk.getData(TYPE).places.add(pack(pos));
        chunk.setUnsaved(true);
    }

    /** @return whether there was one */
    static boolean remove(ServerLevel level, BlockPos pos) {
        if (!isAt(level, pos)) {
            return false;
        }
        LevelChunk chunk = level.getChunkAt(pos);
        Honeycombs data = chunk.getData(TYPE);
        data.places.remove(pack(pos));
        if (data.places.isEmpty()) {
            chunk.removeData(TYPE);
        }
        chunk.setUnsaved(true);
        return true;
    }

    /** For any kind of tag, because NeoForge would drop one of another kind, and with it the protection. */
    private static final class Serializer implements IAttachmentSerializer<Tag, Honeycombs> {
        @Override
        public Honeycombs read(IAttachmentHolder holder, Tag tag, HolderLookup.Provider provider) {
            Honeycombs data = new Honeycombs(null);
            CompoundTag saved = tag instanceof CompoundTag compound ? compound : new CompoundTag();
            boolean isValid = saved.getInt(VERSION_KEY) == VERSION && saved.contains(PLACES_KEY, Tag.TAG_INT_ARRAY);
            for (int place : saved.getIntArray(PLACES_KEY)) {
                isValid &= place >= 0 && place >> 8 < 2 * LOWEST;
                data.places.add(place);
            }
            if (isValid) {
                return data;
            }
            LogUtils.getLogger().error(
                    "Cannot read where honeycomb protects blocks in {}, so nothing ages there. Version {}, {} bytes",
                    holder instanceof LevelChunk chunk ? "the chunk " + chunk.getPos() : "a chunk",
                    saved.getInt(VERSION_KEY),
                    tag.sizeInBytes());
            return new Honeycombs(tag.copy());
        }

        @Override
        @Nullable
        public Tag write(Honeycombs data, HolderLookup.Provider provider) {
            if (data.unreadable != null) {
                return data.unreadable.copy();
            }
            if (data.places.isEmpty()) {
                return null;
            }
            CompoundTag tag = new CompoundTag();
            tag.putInt(VERSION_KEY, VERSION);
            int[] places = data.places.toIntArray();
            Arrays.sort(places);
            tag.putIntArray(PLACES_KEY, places);
            return tag;
        }
    }
}
