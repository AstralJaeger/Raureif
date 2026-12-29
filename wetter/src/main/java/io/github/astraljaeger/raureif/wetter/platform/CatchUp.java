package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.domain.CatchUpTime;
import io.github.astraljaeger.raureif.wetter.domain.WeatherLog;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Finds chunks whose snow and ice are out of date, and brings them up to date a few at a time, those near players first.
 * If possible, this happens before a player gets the chunk. Public only because the mixins run inside classes of the
 * game. Only used on the server thread, and never loads a chunk.
 */
public final class CatchUp {
    /** Ticks without a turn until a chunk that gets turns again counts as out of date. Usually it gets one every 16. */
    static final int SHORTEST = 1_200;

    /** The same for chunks that players see, but which are too far away for turns. */
    static final int DISTANT = 6_000;

    /** Ticks that a chunk waits before a player gets it anyway. */
    static final int LONGEST_WAIT = 40;

    /** The same in nanoseconds, for a server that is slow. */
    static final long LONGEST_WAIT_NANOS = 2_000_000_000L;

    /** Ticks between two looks at everything that a player sees. */
    static final int LOOK_AROUND = 20;

    /** Ticks until the next try, if a neighbour or its creatures are not loaded yet. */
    private static final int RETRY = 2;

    /** Chunks that are chosen at once, the nearest ones. */
    private static final int BATCH = 128;

    /** If a chunk is not saved for any other reason, its time in the file may be this old. */
    private static final int OLDEST_SAVED_TIME = 24_000;

    static final CatchUp INSTANCE =
            new CatchUp(ClimateApi.get(), SnowLayers.INSTANCE, WaterIce.INSTANCE, System::nanoTime);

    private final ClimateApi climate;
    private final SnowLayers snowLayers;
    private final WaterIce waterIce;
    private final ChunkCatchUp chunks;
    private final LongSupplier clock;
    private final Map<ServerLevel, Dimension> dimensions = new WeakHashMap<>();

    private final CatchUpTime timePerTick = new CatchUpTime();

    CatchUp(ClimateApi climate, SnowLayers snowLayers, WaterIce waterIce, LongSupplier clock) {
        this.climate = climate;
        this.snowLayers = snowLayers;
        this.waterIce = waterIce;
        this.clock = clock;
        chunks = new ChunkCatchUp(climate, snowLayers, waterIce);
    }

    /** What is going on in one dimension. */
    private final class Dimension {
        private final WeatherLogData data;
        private final WeatherLog log;
        private final ClimateHistory history = new ClimateHistory(climate);
        private final Long2ObjectMap<Waiting> waiting = new Long2ObjectOpenHashMap<>();

        /** Chunks that are up to date, but whose light is still being calculated. */
        private final Long2ObjectMap<Waiting> dark = new Long2ObjectOpenHashMap<>();

        private int workedIn = -1;

        Dimension(WeatherLogData data) {
            this.data = data;
            log = data.log();
        }
    }

    private final class Waiting {
        private final long chunk;

        /** When a player would have got the chunk for the first time, or -1. */
        private int askedTick = -1;

        private long askedNanos;

        /** Only its water has to be looked at again, because a neighbour has changed. Players do not wait for that. */
        private final boolean onlyIce;

        /** Whether it matters although no player sees it, because the game gives it turns. */
        private boolean ticking;

        private int notBefore;
        private int distance;
        private CompletableFuture<?> light;

        Waiting(long chunk, boolean onlyIce) {
            this.chunk = chunk;
            this.onlyIce = onlyIce;
        }

        /** The time begins with the first question. */
        boolean holdsBack(int tick) {
            if (askedTick < 0) {
                askedTick = tick;
                askedNanos = clock.getAsLong();
            }
            return !onlyIce
                    && tick - askedTick < LONGEST_WAIT
                    && clock.getAsLong() - askedNanos < LONGEST_WAIT_NANOS;
        }
    }

    private boolean isOn(ServerLevel level) {
        return snowLayers.isOn(level) || waterIce.isOn(level);
    }

    private Dimension dimension(ServerLevel level) {
        return dimensions.computeIfAbsent(
                level, key -> new Dimension(WeatherLogData.of(level.getDataStorage())));
    }

    // Finding chunks

    /** Called by the mixin when the game gives a random column its turn. */
    public static void onTurn(ServerLevel level, BlockPos column) {
        INSTANCE.turn(level, column.getX() >> 4, column.getZ() >> 4);
    }

    private void turn(ServerLevel level, int x, int z) {
        LevelChunk chunk = isOn(level) ? level.getChunkSource().getChunkNow(x, z) : null;
        if (chunk == null) {
            return;
        }
        long now = climate.calendarTime(level);
        Dimension dimension = dimension(level);
        GroundTime time = chunk.getExistingDataOrNull(GroundTime.TYPE);
        if (time == null || time.isStale(now, dimension.log.era(), SHORTEST)) {
            add(dimension, chunk.getPos().toLong(), false).ticking = true;
        } else {
            time.live(now);
        }
    }

    void onLoad(ChunkEvent.Load event) {
        if (event.isNewChunk()
                && event.getLevel() instanceof ServerLevel level
                && event.getChunk() instanceof LevelChunk chunk
                && isOn(level)) {
            chunk.setData(GroundTime.TYPE, GroundTime.ofNewChunk());
        }
    }

    /** The game only saves a chunk if something in it has changed. */
    void onUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level
                && event.getChunk() instanceof LevelChunk chunk
                && isOn(level)) {
            GroundTime time = chunk.getExistingDataOrNull(GroundTime.TYPE);
            if (time != null && time.isSavedOlderThan(OLDEST_SAVED_TIME)) {
                chunk.setUnsaved(true);
            }
        }
    }

    /** Just before the game puts a chunk on the list of those that it sends to a player. */
    void onWatch(ChunkWatchEvent.Watch event) {
        if (isOn(event.getLevel())) {
            Dimension dimension = dimension(event.getLevel());
            check(event.getLevel(), dimension, event.getChunk(), SHORTEST);
            GroundTime time = event.getChunk().getExistingDataOrNull(GroundTime.TYPE);
            if (time != null && time.streamsWait) {
                // Its neighbour may be there now.
                add(dimension, event.getPos().toLong(), true);
            }
        }
    }

    private void check(ServerLevel level, Dimension dimension, LevelChunk chunk, int most) {
        GroundTime time = chunk.getExistingDataOrNull(GroundTime.TYPE);
        if (time == null || time.isStale(climate.calendarTime(level), dimension.log.era(), most)) {
            add(dimension, chunk.getPos().toLong(), false);
        }
    }

    private Waiting add(Dimension dimension, long chunk, boolean onlyIce) {
        Waiting before = dimension.waiting.get(chunk);
        if (before != null && (onlyIce || !before.onlyIce)) {
            return before;
        }
        Waiting waiting = new Waiting(chunk, onlyIce);
        dimension.waiting.put(chunk, waiting);
        return waiting;
    }

    /**
     * Also finds chunks that are too far away for turns, and all chunks after the date was changed. Only from time to time,
     * and not for all players in the same tick.
     */
    private void lookAround(ServerLevel level, Dimension dimension, int tick) {
        for (ServerPlayer player : level.players()) {
            if ((tick + player.getId()) % LOOK_AROUND == 0) {
                player.getChunkTrackingView().forEach(pos -> {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                    if (chunk != null) {
                        check(level, dimension, chunk, DISTANT);
                    }
                });
            }
        }
    }

    // Sending

    /**
     * Called by the mixin with the chunks that a player would get now. Those that have to wait go back to the list of the
     * game, which asks for them again in the next tick. So none is lost, whatever happens to the player or the chunk.
     */
    public static List<LevelChunk> readyToSend(PlayerChunkSender sender, List<LevelChunk> chunks) {
        List<LevelChunk> ready = null;
        for (int i = 0; i < chunks.size(); i++) {
            LevelChunk chunk = chunks.get(i);
            boolean waits = INSTANCE.holdsBack(chunk);
            if (waits && ready == null) {
                ready = new ArrayList<>(chunks.subList(0, i));
            }
            if (waits) {
                sender.markChunkPendingToSend(chunk);
            } else if (ready != null) {
                ready.add(chunk);
            }
        }
        return ready == null ? chunks : ready;
    }

    boolean holdsBack(LevelChunk chunk) {
        if (!(chunk.getLevel() instanceof ServerLevel level)) {
            return false;
        }
        Dimension dimension = dimensions.get(level);
        if (dimension == null || !isOn(level)) {
            return false;
        }
        int tick = level.getServer().getTickCount();
        long pos = chunk.getPos().toLong();
        Waiting waiting = dimension.waiting.get(pos);
        Waiting dark = dimension.dark.get(pos);
        return waiting != null && waiting.holdsBack(tick)
                || dark != null && dark.holdsBack(tick) && !dark.light.isDone();
    }

    // Working

    /** The game sends chunks after this, at the very end of the tick. */
    void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            tick(level, event.hasTime());
        }
    }

    void tick(ServerLevel level, boolean hasTime) {
        SeasonInfo date = isOn(level) ? climate.season(level) : null;
        if (date == null) {
            dimensions.remove(level);
            return;
        }
        Dimension dimension = dimension(level);
        dimension.log.record(
                climate.calendarTime(level),
                date.seasonLength(),
                climate.isNight(level),
                Blizzard.falling(climate, level));
        dimension.data.setDirty();

        int tick = level.getServer().getTickCount();
        lookAround(level, dimension, tick);
        dimension.dark.values().removeIf(waiting -> waiting.light.isDone() || !waiting.holdsBack(tick));
        if (dimension.waiting.isEmpty()) {
            return;
        }
        long start = clock.getAsLong();
        long share = share(level, dimension, tick, hasTime);
        work(level, dimension, tick, start + share);
        timePerTick.use(clock.getAsLong() - start);
    }

    private long share(ServerLevel level, Dimension dimension, int tick, boolean hasTime) {
        int others = 0;
        for (Dimension other : dimensions.values()) {
            others += other != dimension && other.workedIn != tick && !other.waiting.isEmpty() ? 1 : 0;
        }
        dimension.workedIn = tick;
        return timePerTick.share(tick, level.getServer().getAverageTickTimeNanos(), hasTime, others);
    }

    /** At least one chunk, so that all are finished some day. */
    private void work(ServerLevel level, Dimension dimension, int tick, long end) {
        List<Waiting> next = nearest(level, dimension, tick);
        while (!next.isEmpty()) {
            for (Waiting waiting : next) {
                work(level, dimension, waiting, tick);
                if (clock.getAsLong() >= end) {
                    return;
                }
            }
            next = nearest(level, dimension, tick);
        }
    }

    /** Forgets all chunks that nobody sees any more. They are found again when somebody comes. */
    private List<Waiting> nearest(ServerLevel level, Dimension dimension, int tick) {
        PriorityQueue<Waiting> nearest = new PriorityQueue<>(
                Comparator.comparingInt((Waiting waiting) -> waiting.distance).reversed());
        for (Iterator<Waiting> all = dimension.waiting.values().iterator(); all.hasNext(); ) {
            Waiting waiting = all.next();
            waiting.distance = distance(level, waiting.chunk);
            if (waiting.distance == Integer.MAX_VALUE && !waiting.ticking) {
                all.remove();
            } else if (waiting.notBefore <= tick
                    && (nearest.size() < BATCH || waiting.distance < nearest.peek().distance)) {
                nearest.add(waiting);
                if (nearest.size() > BATCH) {
                    nearest.remove();
                }
            }
        }
        List<Waiting> sorted = new ArrayList<>(nearest);
        sorted.sort(Comparator.comparingInt(waiting -> waiting.distance));
        return sorted;
    }

    /** Squared number of chunks to the nearest player who sees it. */
    private static int distance(ServerLevel level, long chunk) {
        int x = ChunkPos.getX(chunk);
        int z = ChunkPos.getZ(chunk);
        int nearest = Integer.MAX_VALUE;
        for (ServerPlayer player : level.players()) {
            if (player.getChunkTrackingView().contains(x, z)) {
                nearest = Math.min(nearest, player.chunkPosition().distanceSquared(chunk));
            }
        }
        return nearest;
    }

    private void work(ServerLevel level, Dimension dimension, Waiting waiting, int tick) {
        LevelChunk chunk =
                level.getChunkSource().getChunkNow(ChunkPos.getX(waiting.chunk), ChunkPos.getZ(waiting.chunk));
        if (chunk == null) {
            dimension.waiting.remove(waiting.chunk);
            return;
        }
        // Creatures only matter where water freezes, so that none gets caught in the ice. They can take much longer.
        if (!areAllAroundLoaded(level, chunk.getPos(), false)
                || !areAllAroundLoaded(level, chunk.getPos(), true) && chunks.isWaterFreezing(level, chunk)) {
            waiting.notBefore = tick + RETRY;
            return;
        }
        dimension.waiting.remove(waiting.chunk);
        GroundTime time = chunk.getExistingDataOrNull(GroundTime.TYPE);
        if (time == null) {
            time = chunk.getData(GroundTime.TYPE);
            chunk.setUnsaved(true);
        }
        long now = climate.calendarTime(level);
        // A neighbour can ask a chunk to go on that nobody has brought up to date yet.
        boolean onlyIce = waiting.onlyIce && !time.isStale(now, dimension.log.era(), SHORTEST);
        time.enter(now, dimension.log.era());
        dimension.history.prepare(level, chunk.getPos().getMiddleBlockPosition(0), dimension.log);
        boolean ice;
        boolean changed;
        if (onlyIce) {
            ice = chunks.goOn(level, chunk, time, dimension.history, level.random);
            changed = ice;
        } else {
            ChunkCatchUp.Result result = chunks.run(level, chunk, time, dimension.history, level.random);
            ice = result.ice();
            changed = ice || result.snow();
        }
        if (changed) {
            CompletableFuture<?> light = level.getChunkSource()
                    .getLightEngine()
                    .waitForPendingTasks(chunk.getPos().x, chunk.getPos().z);
            Waiting before = dimension.dark.get(waiting.chunk);
            if (before != null && onlyIce) {
                before.light = light; // a player may already wait for this chunk
            } else {
                Waiting dark = waiting.onlyIce == onlyIce ? waiting : new Waiting(waiting.chunk, onlyIce);
                dark.light = light;
                dimension.dark.put(waiting.chunk, dark);
            }
        }
        if (ice || !onlyIce) {
            forEachAround(chunk.getPos(), pos -> goOn(level, dimension, pos));
        }
        forget(level, dimension, waiting.chunk);
        forEachAround(chunk.getPos(), pos -> forget(level, dimension, pos));
    }

    /** Streams and lakes go on in the next chunk. */
    private void goOn(ServerLevel level, Dimension dimension, long neighbour) {
        GroundTime time = time(level, neighbour);
        if (time != null && (time.rest != null || time.streamsWait)) {
            add(dimension, neighbour, true);
        }
    }

    /** If nothing more can come from the chunks around it, a chunk does not have to remember what was left. */
    private static void forget(ServerLevel level, Dimension dimension, long chunk) {
        GroundTime time = time(level, chunk);
        if (time != null && time.rest != null && !dimension.waiting.containsKey(chunk)) {
            boolean[] waits = new boolean[1];
            forEachAround(new ChunkPos(chunk), pos -> waits[0] |= dimension.waiting.containsKey(pos));
            if (!waits[0]) {
                time.rest = null;
            }
        }
    }

    @Nullable
    private static GroundTime time(ServerLevel level, long pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(pos), ChunkPos.getZ(pos));
        return chunk == null ? null : chunk.getExistingDataOrNull(GroundTime.TYPE);
    }

    private static void forEachAround(ChunkPos pos, LongConsumer action) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x != 0 || z != 0) {
                    action.accept(ChunkPos.asLong(pos.x + x, pos.z + z));
                }
            }
        }
    }

    private static boolean areAllAroundLoaded(ServerLevel level, ChunkPos pos, boolean withCreatures) {
        for (int x = pos.x - 1; x <= pos.x + 1; x++) {
            for (int z = pos.z - 1; z <= pos.z + 1; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null
                        || withCreatures && !level.areEntitiesLoaded(ChunkPos.asLong(x, z))) {
                    return false;
                }
            }
        }
        return true;
    }
}
