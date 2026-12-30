package io.github.astraljaeger.raureif.zeit.platform;

import it.unimi.dsi.fastutil.HashCommon;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Gives each loaded chunk near a player one turn per second, spread evenly over all ticks. Never loads a chunk. */
final class LoadedChunks {
    /** Stored in the dimension itself, so nothing is left of it when that is closed. */
    static final AttachmentType<LoadedChunks> TYPE =
            AttachmentType.builder(LoadedChunks::new).build();
    static final String NAME = "loaded_chunks";

    static final int TICKS_PER_ROUND = 20;

    /** Blocks from a player to the middle of a chunk. */
    private static final double NEAR = 128;

    private final List<List<LevelChunk>> turns = new ArrayList<>(TICKS_PER_ROUND);

    private LoadedChunks() {
        for (int i = 0; i < TICKS_PER_ROUND; i++) {
            turns.add(new ArrayList<>());
        }
    }

    private static int turnOf(ChunkPos chunk) {
        return (int) Math.floorMod(HashCommon.mix(chunk.toLong()), (long) TICKS_PER_ROUND);
    }

    static void onLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level
                && AgingRules.hasAging(level)
                && event.getChunk() instanceof LevelChunk chunk) {
            List<LevelChunk> turn = level.getData(TYPE).turns.get(turnOf(chunk.getPos()));
            turn.removeIf(other -> other.getPos().equals(chunk.getPos()));
            turn.add(chunk);
        }
    }

    static void onUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level && level.hasData(TYPE)) {
            level.getData(TYPE).turns.get(turnOf(event.getChunk().getPos())).remove(event.getChunk());
        }
    }

    static List<LevelChunk> all(ServerLevel level) {
        return level.getData(TYPE).turns.stream().flatMap(List::stream).toList();
    }

    /** The game counts spectators above, but not for random ticks. */
    private static boolean isNearPlayer(ServerLevel level, ChunkPos chunk) {
        for (ServerPlayer player : level.players()) {
            double x = player.getX() - chunk.getMiddleBlockX();
            double z = player.getZ() - chunk.getMiddleBlockZ();
            if (x * x + z * z < NEAR * NEAR && !player.isSpectator()) {
                return true;
            }
        }
        return false;
    }

    static void tick(ServerLevel level, long tick) {
        if (level.players().isEmpty()) {
            return;
        }
        List<LevelChunk> turn = level.getData(TYPE).turns.get((int) (tick % TICKS_PER_ROUND));
        DistanceManager distances = level.getChunkSource().chunkMap.getDistanceManager();
        // By number, because a listener of an event could load a chunk.
        for (int i = 0; i < turn.size(); i++) {
            LevelChunk chunk = turn.get(i);
            long pos = chunk.getPos().toLong();
            // As for random ticks: up to 8 chunks from a player who is not a spectator, and less with a small simulation distance.
            if (distances.hasPlayersNearby(pos) && level.shouldTickBlocksAt(pos) && isNearPlayer(level, chunk.getPos())) {
                AgingRules.INSTANCE.turn(level, chunk);
            }
        }
    }
}
