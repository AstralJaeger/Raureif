package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import io.github.astraljaeger.raureif.kern.api.RoomInfo;
import io.github.astraljaeger.raureif.kern.domain.HeatRange;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The devices of a dimension that warm or cool their surroundings. They say so themselves, so nobody has to search the world for
 * them, however far they reach. Nothing is saved: a device says it again when its chunk is loaded.
 */
final class DeviceSources {
    /** What one device gives. Each of its sources has a room of its own, such as the two sides of an air conditioner. */
    private static final class Device {
        final BlockPos pos;
        /** That its block belongs to, for the setting that leaves out whole mods. */
        final String mod;

        final List<Outlet> outlets = new ArrayList<>(2);

        /** Null if it looks around by itself. */
        @Nullable
        ClimateDevice.Run run;

        Device(BlockPos pos, Block block) {
            this.pos = pos;
            mod = BuiltInRegistries.BLOCK.getKey(block).getNamespace();
        }
    }

    /** By chunk, and without chunks that have none. */
    private final Long2ObjectMap<List<Device>> byChunk = new Long2ObjectOpenHashMap<>();

    private final Rooms rooms = new Rooms();
    final DeviceClock clock = new DeviceClock();

    void set(ServerLevel level, BlockPos pos, ClimateSource... sources) {
        long chunk = ChunkPos.asLong(pos);
        List<Device> there = byChunk.get(chunk);
        Device device = there == null ? null : find(there, pos);
        if (sources.length == 0) {
            if (device != null) {
                setOutlets(level, device);
                there.remove(device);
                if (there.isEmpty()) {
                    byChunk.remove(chunk);
                }
            }
            return;
        }
        if (device == null) {
            // A chunk that is not there would never be unloaded, and its devices would stay for ever.
            if (level.getChunkSource().getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) == null) {
                return;
            }
            device = new Device(pos.immutable(), level.getBlockState(pos).getBlock());
            byChunk.computeIfAbsent(chunk, key -> new ArrayList<>()).add(device);
        }
        setOutlets(level, device, sources);
    }

    @Nullable
    private static Device find(List<Device> devices, BlockPos pos) {
        for (int i = 0; i < devices.size(); i++) {
            if (devices.get(i).pos.equals(pos)) {
                return devices.get(i);
            }
        }
        return null;
    }

    /** A source on the same side as before keeps its room, because most devices say the same again and again. */
    private void setOutlets(ServerLevel level, Device device, ClimateSource... sources) {
        List<Outlet> outlets = device.outlets;
        for (int i = 0; i < sources.length; i++) {
            if (i < outlets.size() && isSameWay(outlets.get(i).source, sources[i])) {
                outlets.get(i).source = sources[i];
                if (outlets.get(i).room != null) {
                    outlets.get(i).room.onSource(sources[i]);
                }
                rooms.refresh(level, outlets.get(i));
                continue;
            }
            Outlet outlet = new Outlet(device.pos, sources[i], () -> onRoom(device));
            if (i < outlets.size()) {
                rooms.leave(outlets.set(i, outlet));
            } else {
                outlets.add(outlet);
            }
            rooms.search(level, outlet);
        }
        while (outlets.size() > sources.length) {
            rooms.leave(outlets.removeLast());
        }
    }

    /** So that it knows at once how much it has to do. */
    private void onRoom(Device device) {
        if (device.run != null) {
            device.run.wake();
        }
    }

    void start(BlockPos pos, ClimateDevice.Run run) {
        clock.start(pos, run);
        List<Device> there = byChunk.get(ChunkPos.asLong(pos));
        Device device = there == null ? null : find(there, pos);
        if (device != null) {
            device.run = run;
        }
    }

    private static boolean isSameWay(ClimateSource before, ClimateSource now) {
        return before.side() == now.side() && before.length() == now.length();
    }

    static void onUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            DeviceSources sources = KernMod.SOURCES.of(level);
            List<Device> devices = sources.byChunk.remove(event.getChunk().getPos().toLong());
            if (devices != null) {
                devices.forEach(device -> sources.setOutlets(level, device));
            }
        }
    }

    /** Comes for nearly everything that changes, but also for much else, such as redstone. What it misses is found later. */
    static void onChange(BlockEvent.NeighborNotifyEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            DeviceSources sources = KernMod.SOURCES.of(level);
            if (!sources.byChunk.isEmpty()) {
                sources.rooms.onChange(level, event.getPos(), event.getState());
            }
        }
    }

    static void onServerTick(ServerTickEvent.Post event) {
        if (!event.getServer().tickRateManager().runsNormally()) {
            return;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            DeviceSources sources = KernMod.SOURCES.of(level);
            sources.clock.tick(level.getGameTime());
            sources.rooms.tick(level, Rooms.MOST_PER_TICK);
        }
    }

    /** The room on the first side of a device. Null while it is not known yet, or if there is no device. */
    @Nullable
    RoomInfo room(BlockPos pos) {
        List<Device> there = byChunk.get(ChunkPos.asLong(pos));
        Device device = there == null ? null : find(there, pos);
        return device == null ? null : device.outlets.getFirst().room;
    }

    /** The highest temperature to which one of them warms this position, or else the lowest to which one cools it. */
    float best(BlockPos pos, boolean warm) {
        float best = warm ? Float.NEGATIVE_INFINITY : Float.POSITIVE_INFINITY;
        if (byChunk.isEmpty()) {
            return best;
        }
        int maxX = SectionPos.blockToSectionCoord(pos.getX() + ClimateApi.MAX_HEAT_RADIUS);
        int maxZ = SectionPos.blockToSectionCoord(pos.getZ() + ClimateApi.MAX_HEAT_RADIUS);
        for (int x = SectionPos.blockToSectionCoord(pos.getX() - ClimateApi.MAX_HEAT_RADIUS); x <= maxX; x++) {
            for (int z = SectionPos.blockToSectionCoord(pos.getZ() - ClimateApi.MAX_HEAT_RADIUS); z <= maxZ; z++) {
                List<Device> there = byChunk.get(ChunkPos.asLong(x, z));
                for (int i = 0; there != null && i < there.size(); i++) {
                    best = better(there.get(i), pos, warm, best);
                }
            }
        }
        return best;
    }

    private static float better(Device device, BlockPos pos, boolean warm, float best) {
        int dx = pos.getX() - device.pos.getX();
        int dy = pos.getY() - device.pos.getY();
        int dz = pos.getZ() - device.pos.getZ();
        for (int i = 0; i < device.outlets.size(); i++) {
            Outlet outlet = device.outlets.get(i);
            ClimateSource source = outlet.source;
            Direction side = source.side();
            float limit = outlet.room == null ? source.limit() : outlet.room.limit(source);
            if (source.isActive()
                    && source.isWarm() == warm
                    && (warm ? limit > best : limit < best)
                    && HeatRange.contains(dx, dy, dz, source.range())
                    && (side == null || HeatRange.isInFront(dx, dy, dz, side.getStepX(), side.getStepY(), side.getStepZ()))
                    && (outlet.room == null || !outlet.room.isCovered() || outlet.room.contains(pos))
                    && !HeatSources.isIgnored(device.mod)) {
                best = limit;
            }
        }
        return best;
    }

    int count() {
        return byChunk.values().stream().mapToInt(List::size).sum();
    }

    /** How many different rooms are known, for tests. */
    int countRooms() {
        return rooms.count();
    }
}
