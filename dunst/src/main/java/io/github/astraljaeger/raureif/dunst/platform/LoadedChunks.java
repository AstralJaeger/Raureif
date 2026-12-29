package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import it.unimi.dsi.fastutil.HashCommon;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * The loaded chunks of a dimension, spread over the ticks of a minute. Each has its turn in the same tick of every minute, which
 * only depends on its position. So nothing has to be searched, and the work is about the same in every tick.
 */
final class LoadedChunks {
    /** Stored in the dimension itself, so nothing is left of it when that is closed. */
    static final AttachmentType<LoadedChunks> TYPE =
            AttachmentType.builder(LoadedChunks::new).build();
    static final String NAME = "loaded_chunks";

    static final int TICKS_PER_ROUND = 1_200;

    private final List<List<LevelChunk>> turns = new ArrayList<>(TICKS_PER_ROUND);

    private LoadedChunks() {
        for (int i = 0; i < TICKS_PER_ROUND; i++) {
            turns.add(new ArrayList<>(0));
        }
    }

    static int turnOf(ChunkPos chunk) {
        return (int) Math.floorMod(HashCommon.mix(chunk.toLong()), (long) TICKS_PER_ROUND);
    }

    static void onLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level
                && AirRules.hasAir(level)
                && event.getChunk() instanceof LevelChunk chunk) {
            List<LevelChunk> turn = level.getData(TYPE).turns.get(turnOf(chunk.getPos()));
            turn.removeIf(other -> other.getPos().equals(chunk.getPos()));
            turn.add(chunk);
        }
    }

    /** The game saves the chunk right after this. */
    static void onUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level && level.hasData(TYPE)) {
            level.getData(TYPE).turns.get(turnOf(event.getChunk().getPos())).remove(event.getChunk());
            if (event.getChunk() instanceof LevelChunk chunk) {
                save(chunk);
            }
        }
    }

    /** Then the game saves all chunks without unloading them. */
    static void onStopping(ServerStoppingEvent event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (level.hasData(TYPE)) {
                all(level).forEach(LoadedChunks::save);
            }
        }
    }

    static List<LevelChunk> all(ServerLevel level) {
        return level.getData(TYPE).turns.stream().flatMap(List::stream).toList();
    }

    private static void save(LevelChunk chunk) {
        if (ClimateApi.get().isActive() && chunk.hasData(ChunkAir.TYPE)) {
            chunk.setUnsaved(true);
        }
    }

    static void tick(ServerLevel level, long tick) {
        List<LevelChunk> turn = level.getData(TYPE).turns.get((int) (tick % TICKS_PER_ROUND));
        if (turn.isEmpty()) {
            return;
        }
        // Without players or forced chunks, the game stops all machines of a dimension.
        boolean isAwake = !level.players().isEmpty() || ForcedChunkManager.hasForcedChunks(level);
        // A copy, because a listener of an event could load a chunk.
        for (LevelChunk chunk : List.copyOf(turn)) {
            long pos = chunk.getPos().toLong();
            boolean burns = isAwake && level.shouldTickBlocksAt(pos) && level.areEntitiesLoaded(pos);
            AirRules.INSTANCE.turn(level, chunk, burns);
        }
    }
}
