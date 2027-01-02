package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.LongConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * All networks of a dimension. They are only in memory, and a network is searched once after a change, however much has changed. Pipes
 * do nothing at all in between.
 */
final class Networks {
    /** Stored in the dimension itself, so nothing is left of it when that is closed. */
    static final AttachmentType<Networks> TYPE =
            AttachmentType.builder(Networks::new).build();

    static final String NAME = "networks";

    /** Pieces in one network, so that a search never takes long. */
    static final int MOST_PIECES = 1_024;

    private final Long2ObjectMap<Network> byPiece = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectMap<List<Network>> byChunk = new Long2ObjectOpenHashMap<>();
    private final List<Network> all = new ArrayList<>();

    /** Sprinklers that run, by the chunks of their fields. */
    private final Long2ObjectMap<List<SprinklerBlockEntity>> running = new Long2ObjectOpenHashMap<>();

    // What has to be done in the next tick
    private final LongSet changed = new LongOpenHashSet();
    private final LongSet loaded = new LongOpenHashSet();
    private final LongSet unloaded = new LongOpenHashSet();
    private final LongLinkedOpenHashSet asked = new LongLinkedOpenHashSet();

    private Networks() {}

    static Networks of(ServerLevel level) {
        return level.getData(TYPE);
    }

    /** Something at this place can have another effect on its neighbours than before. */
    void changed(BlockPos pos) {
        changed.add(pos.asLong());
    }

    /** Somebody needs the network of this place, if there is a piece of one. */
    void ask(BlockPos pos) {
        if (!byPiece.containsKey(pos.asLong())) {
            asked.add(pos.asLong());
        }
    }

    void serve(ServerLevel level, BlockPos sprinkler) {
        Network network = byPiece.get(sprinkler.asLong());
        if (network != null) {
            network.serve(level, sprinkler, level.getGameTime());
        }
    }

    // Events

    static void onLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            of(level).loaded.add(event.getChunk().getPos().toLong());
        }
    }

    static void onUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            Networks networks = of(level);
            networks.loaded.remove(event.getChunk().getPos().toLong());
            networks.unloaded.add(event.getChunk().getPos().toLong());
        }
    }

    static void onTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.hasData(TYPE)) {
            of(level).tick(level, level.getGameTime());
        }
    }

    void tick(ServerLevel level, long now) {
        update(level, now);
        if (level.tickRateManager().runsNormally() && ClimateApi.get().isActive()) {
            for (int i = 0; i < all.size(); i++) {
                all.get(i).tick(level, now);
            }
        }
    }

    private void update(ServerLevel level, long now) {
        unloaded.forEach(this::dropIn);
        unloaded.clear();
        for (LongIterator each = loaded.iterator(); each.hasNext(); ) {
            long chunk = each.nextLong();
            // The event comes a moment before everybody else can see the chunk.
            if (level.getChunkSource().getChunkNow(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) != null) {
                dropIn(chunk);
                each.remove();
            }
        }
        changed.forEach(packed -> {
            BlockPos pos = BlockPos.of(packed);
            drop(byPiece.get(packed));
            asked.add(packed);
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                drop(byPiece.get(next.asLong()));
                asked.add(next.asLong());
            }
        });
        changed.clear();
        while (!asked.isEmpty()) {
            long pos = asked.removeFirstLong();
            if (!byPiece.containsKey(pos)) {
                search(level, BlockPos.of(pos), now);
            }
        }
    }

    private void dropIn(long chunk) {
        List<Network> networks = byChunk.get(chunk);
        if (networks != null) {
            List.copyOf(networks).forEach(this::drop);
        }
    }

    /** Everybody who needs it asks for a new one. */
    private void drop(@Nullable Network network) {
        if (network == null) {
            return;
        }
        all.remove(network);
        network.pieces.forEach(byPiece::remove);
        network.chunks.forEach(chunk -> {
            List<Network> others = byChunk.get(chunk);
            others.remove(network);
            if (others.isEmpty()) {
                byChunk.remove(chunk);
            }
        });
        network.sprinklers.forEach(pos -> asked.add(pos.asLong()));
        network.sources.forEach(source -> asked.add(source.piece().asLong()));
    }

    /** Null if its chunk is not loaded. */
    @Nullable
    private static BlockState state(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(pos);
    }

    private static boolean isPiece(@Nullable BlockState state) {
        return state != null && state.getBlock() instanceof PieceBlock;
    }

    /** From the nearest piece to the farthest one. What belongs to a full network already is left to it. */
    private void search(ServerLevel level, BlockPos start, long now) {
        if (!isPiece(state(level, start))) {
            return;
        }
        Network network = new Network(now);
        Queue<BlockPos> next = new ArrayDeque<>(List.of(start));
        network.pieces.add(start.asLong());
        while (!next.isEmpty()) {
            BlockPos pos = next.remove();
            BlockState piece = state(level, pos);
            byPiece.put(pos.asLong(), network);
            network.chunks.add(ChunkPos.asLong(pos));
            if (piece.getBlock() instanceof SprinklerBlock) {
                network.sprinklers.add(pos);
            } else {
                Direction end = BambooPipeBlock.end(piece);
                if (end != null && end != Direction.UP) {
                    double reach = piece.getBlock() instanceof PipeInWallBlock ? 0.6 : 0.4;
                    network.ends.add(new Network.End(pos, pos.getCenter().relative(end, reach).add(0, -0.2, 0)));
                }
            }
            for (Direction side : Direction.values()) {
                BlockPos beside = pos.relative(side);
                BlockState state = state(level, beside);
                network.chunks.add(ChunkPos.asLong(beside));
                if (isPiece(state)) {
                    if (network.pieces.size() < MOST_PIECES
                            && !byPiece.containsKey(beside.asLong())
                            && network.pieces.add(beside.asLong())) {
                        next.add(beside);
                    }
                } else if (state != null && state.getBlock() instanceof ReservoirBlock) {
                    if (PieceBlock.isOutlet(state, side)) {
                        network.sources.add(new Network.Source(pos, beside));
                    }
                } else if (state != null && piece.getValue(PieceBlock.SIDES.get(side))) {
                    network.outlets.add(new Network.Outlet(beside, side.getOpposite()));
                }
            }
        }
        all.add(network);
        network.chunks.forEach(chunk -> byChunk.computeIfAbsent(chunk, key -> new ArrayList<>(1)).add(network));
    }

    // Fields

    void start(SprinklerBlockEntity sprinkler) {
        forChunks(sprinkler, chunk -> running.computeIfAbsent(chunk, key -> new ArrayList<>(1)).add(sprinkler));
    }

    void stop(SprinklerBlockEntity sprinkler) {
        forChunks(sprinkler, chunk -> {
            List<SprinklerBlockEntity> others = running.get(chunk);
            others.remove(sprinkler);
            if (others.isEmpty()) {
                running.remove(chunk);
            }
        });
    }

    private static void forChunks(SprinklerBlockEntity sprinkler, LongConsumer action) {
        BlockPos pos = sprinkler.getBlockPos();
        int reach = SprinklerBlockEntity.REACH;
        for (int x = pos.getX() - reach >> 4; x <= pos.getX() + reach >> 4; x++) {
            for (int z = pos.getZ() - reach >> 4; z <= pos.getZ() + reach >> 4; z++) {
                action.accept(ChunkPos.asLong(x, z));
            }
        }
    }

    /** Whether a sprinkler rains on a plant at this place. Roofs do not count, because others know them better. */
    static boolean isSprinkled(ServerLevel level, BlockPos pos) {
        List<SprinklerBlockEntity> near = of(level).running.get(ChunkPos.asLong(pos));
        if (near != null) {
            for (SprinklerBlockEntity sprinkler : near) {
                if (sprinkler.field.contains(pos.getX() + 0.5, pos.getY() - 0.5, pos.getZ() + 0.5)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** For tests. */
    List<Network> all() {
        return all;
    }
}
