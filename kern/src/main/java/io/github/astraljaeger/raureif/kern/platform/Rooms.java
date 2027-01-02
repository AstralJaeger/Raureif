package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.domain.Room;
import io.github.astraljaeger.raureif.kern.domain.RoomSearch;
import io.github.astraljaeger.raureif.kern.domain.RoomSearch.Space;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/**
 * Finds the rooms of devices, a few blocks in each tick, and again after something has changed. Until then, the old answer counts.
 * Devices in the same room share one.
 */
final class Rooms {
    /** Blocks to look around from. */
    static final int MOST_PER_TICK = 600;

    /** Ticks between a change and the search, because somebody who builds changes more than one block. */
    private static final int PATIENCE = 20;

    /** Ticks after which a room is looked at again in any case. */
    private static final int EXPIRES = 6_000;

    /**
     * The same if a part of it was not loaded, or if it is open or too large. Then somebody will probably close it. It is a little
     * longer for a large one, so that many of them do not keep the search busy all the time.
     */
    private static final int EXPIRES_SOON = 600;

    private static final Direction[] SIDES = Direction.values();

    /** All of them wait for the same time, so the first one is always the next. */
    private final ArrayDeque<Outlet> queue = new ArrayDeque<>();

    /** By section of the world. A room is in each one that its box touches. */
    private final Long2ObjectMap<List<SharedRoom>> bySection = new Long2ObjectOpenHashMap<>();

    /**
     * Rooms that are open to the sky, by the column of the place where the search has seen it. The hole itself can be far above, and a
     * block there closes it.
     */
    private final Long2ObjectMap<List<SharedRoom>> byOpening = new Long2ObjectOpenHashMap<>();

    /** Only in dimensions that need it, because it is large. */
    @Nullable
    private RoomSearch search;

    /** The one that is being searched for. */
    @Nullable
    private Outlet current;

    void search(ServerLevel level, Outlet outlet) {
        if (!outlet.waiting) {
            outlet.waiting = true;
            outlet.due = level.getGameTime() + PATIENCE;
            queue.add(outlet);
        }
    }

    void refresh(ServerLevel level, Outlet outlet) {
        if (outlet.room != null && level.getGameTime() >= outlet.room.expires) {
            lookAgain(level, outlet.room); // all together, because they count what they give to it
        }
    }

    void leave(Outlet outlet) {
        outlet.gone = true;
        moveOut(outlet);
    }

    private void moveOut(Outlet outlet) {
        SharedRoom room = outlet.room;
        outlet.room = null;
        if (room != null) {
            room.users.remove(outlet);
            if (room.users.isEmpty()) {
                forEachSection(room.room, section -> remove(bySection, section, room));
                int[] opening = room.room.opening();
                if (opening != null) {
                    remove(byOpening, column(opening[0], opening[2]), room);
                }
            }
        }
    }

    private static void forEachSection(Room room, LongConsumer action) {
        for (int x = room.minX >> 4; x <= room.maxX >> 4; x++) {
            for (int y = room.minY >> 4; y <= room.maxY >> 4; y++) {
                for (int z = room.minZ >> 4; z <= room.maxZ >> 4; z++) {
                    action.accept(SectionPos.asLong(x, y, z));
                }
            }
        }
    }

    void onChange(ServerLevel level, BlockPos pos, BlockState state) {
        if (current != null && isChange(search.at(pos.getX(), pos.getY(), pos.getZ()), state)) {
            Outlet outlet = current;
            current = null;
            outlet.waiting = false;
            search(level, outlet);
        }
        List<SharedRoom> open = byOpening.get(column(pos.getX(), pos.getZ()));
        for (int i = 0; open != null && i < open.size(); i++) {
            if (pos.getY() > open.get(i).room.opening()[1] && !isFree(state)) {
                lookAgain(level, open.get(i));
            }
        }
        List<SharedRoom> there = bySection.get(SectionPos.asLong(pos));
        for (int i = 0; there != null && i < there.size(); i++) {
            SharedRoom room = there.get(i);
            if (isChange(room.room.at(pos.getX(), pos.getY(), pos.getZ()), state)) {
                lookAgain(level, room);
            }
        }
    }

    /** Whether a wall has become air, or the other way round. Redstone that only blinks is no change. */
    private static boolean isChange(int before, BlockState state) {
        return before != Room.OUTSIDE && (before == Room.INSIDE) != isFree(state);
    }

    private void lookAgain(ServerLevel level, SharedRoom room) {
        if (!room.old) {
            room.old = true;
            room.users.forEach(outlet -> search(level, outlet));
        }
    }

    private static long column(int x, int z) {
        return BlockPos.asLong(x, 0, z);
    }

    private static <T> void remove(Long2ObjectMap<List<T>> map, long key, T value) {
        List<T> there = map.get(key);
        there.remove(value);
        if (there.isEmpty()) {
            map.remove(key);
        }
    }

    /** @param most how many blocks it may look around from */
    void tick(ServerLevel level, int most) {
        if (current == null && queue.isEmpty()) {
            return;
        }
        if (search == null) {
            search = new RoomSearch();
        }
        Look look = new Look(level);
        int left = most;
        while (left > 0) {
            if (current == null) {
                Outlet next = queue.peek();
                if (next == null || next.due > level.getGameTime()) {
                    return;
                }
                queue.poll();
                left -= 8; // also those that share a room take some time
                if (next.gone || share(level, next, look)) {
                    next.waiting = false;
                    continue;
                }
                current = next;
            }
            left = search.step(look, left);
            if (search.isDone()) {
                finish(level, current);
                current = null;
            }
        }
    }

    /** Begins the search, and looks at the same time whether another device has already found this room. */
    private boolean share(ServerLevel level, Outlet outlet, Look look) {
        BlockPos pos = outlet.pos;
        Direction side = outlet.source.side();
        search.begin(pos.getX(), pos.getY(), pos.getZ());
        SharedRoom shared = null;
        boolean same = true;
        int exits = 0;
        // The air comes out of the last block on its side. Without a side, it comes out of all blocks of the device.
        Direction along = side == null ? Direction.UP : side;
        int last = outlet.source.length() - 1;
        for (int block = side == null ? 0 : last; block <= last; block++) {
            BlockPos part = pos.relative(along, block);
            for (Direction out : side == null || block > 0 ? SIDES : new Direction[] {side}) {
                int next = out == along ? block + 1 : out == along.getOpposite() ? block - 1 : -1;
                if (next >= 0 && next <= last) {
                    continue; // the device itself
                }
                BlockPos exit = part.relative(out);
                search.enter(look, exit.getX(), exit.getY(), exit.getZ());
                int what = look.at(exit.getX(), exit.getY(), exit.getZ());
                if (what == Space.FREE || what == Space.SKY) {
                    SharedRoom room = roomAt(level, exit);
                    same &= room != null && (exits == 0 || room == shared);
                    shared = room;
                    exits++;
                }
            }
        }
        if (exits == 0 || !same) {
            return false;
        }
        moveIn(outlet, shared);
        return true;
    }

    @Nullable
    private SharedRoom roomAt(ServerLevel level, BlockPos pos) {
        List<SharedRoom> there = bySection.get(SectionPos.asLong(pos));
        for (int i = 0; there != null && i < there.size(); i++) {
            SharedRoom room = there.get(i);
            // All who have seen the sky have their own, because there, each one only warms what is close to it.
            if (room.opening() == null
                    && !room.old
                    && level.getGameTime() < room.expires
                    && room.room.at(pos.getX(), pos.getY(), pos.getZ()) == Room.INSIDE) {
                return room;
            }
        }
        return null;
    }

    private void finish(ServerLevel level, Outlet outlet) {
        outlet.waiting = false;
        if (outlet.gone) {
            return;
        }
        Room room = search.result();
        boolean isSure = room.isComplete() && room.isCovered();
        SharedRoom shared = new SharedRoom(room, level.getGameTime() + (isSure ? EXPIRES : EXPIRES_SOON + Math.min(EXPIRES_SOON, search.effort())));
        if (room.opening() != null) {
            byOpening
                    .computeIfAbsent(column(room.opening()[0], room.opening()[2]), key -> new ArrayList<>())
                    .add(shared);
        }
        forEachSection(room, section -> bySection.computeIfAbsent(section, key -> new ArrayList<>()).add(shared));
        moveIn(outlet, shared);
    }

    private void moveIn(Outlet outlet, SharedRoom room) {
        if (outlet.room != room) {
            moveOut(outlet);
            outlet.room = room;
            room.users.add(outlet);
        }
        outlet.onRoom.run();
    }

    int count() {
        return (int) bySection.values().stream().flatMap(List::stream).distinct().count();
    }

    /** Everything that nobody can walk through keeps in the heat. A gate does so even while it is open, like a door. */
    private static boolean isFree(BlockState state) {
        return state.isAir()
                || (state.getBlock().hasDynamicShape()
                                ? !state.blocksMotion()
                                : state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty())
                        && !state.is(BlockTags.FENCE_GATES);
    }

    /** What the search sees. Only for one tick, because it holds on to a chunk. */
    private static final class Look implements Space {
        private final ServerLevel level;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        private int chunkX = Integer.MIN_VALUE;
        private int chunkZ;

        @Nullable
        private LevelChunk chunk;

        Look(ServerLevel level) {
            this.level = level;
        }

        private void go(int x, int z) {
            if (x >> 4 != chunkX || z >> 4 != chunkZ) {
                chunkX = x >> 4;
                chunkZ = z >> 4;
                chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
            }
        }

        BlockState state(int x, int y, int z) {
            go(x, z);
            return chunk == null
                    ? Blocks.VOID_AIR.defaultBlockState()
                    : chunk.getBlockState(pos.set(x, y, z));
        }

        @Override
        public int at(int x, int y, int z) {
            BlockState state = state(x, y, z);
            if (chunk == null) {
                return UNKNOWN;
            }
            if (isFree(state)) {
                return y > chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) ? SKY : FREE;
            }
            return state.canOcclude() || state.is(ClimateApiImpl.GREENHOUSE_GLASS) ? WALL : THIN_WALL;
        }
    }
}
