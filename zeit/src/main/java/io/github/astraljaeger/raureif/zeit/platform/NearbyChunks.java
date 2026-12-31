package io.github.astraljaeger.raureif.zeit.platform;

import io.github.astraljaeger.raureif.zeit.domain.ChunkRound;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/**
 * Gives each loaded chunk near a player one turn in {@value #SECONDS_PER_ROUND} seconds. It finds them from the players and
 * not among all loaded chunks, which can be ten times as many. Never loads a chunk.
 */
final class NearbyChunks {
    static final int SECONDS_PER_ROUND = ChunkRound.TICKS / 20;

    /** Blocks from a player to the middle of a chunk. */
    private static final double NEAR = 128;

    private NearbyChunks() {}

    /** @param turn what to do with each chunk that has its turn in this tick */
    static void tick(ServerLevel level, long tick, Consumer<LevelChunk> turn) {
        // By number, because a listener of an event can move or remove a player.
        for (int i = 0; i < level.players().size(); i++) {
            int number = i;
            ServerPlayer player = level.players().get(i);
            ChunkPos middle = player.chunkPosition();
            ChunkRound.visit(middle.x, middle.z, ChunkRound.MOST_REACH, tick, (x, z) -> {
                LevelChunk chunk = isNear(player, x, z) && !hasHadTurn(level, number, x, z) ? ticking(level, x, z) : null;
                if (chunk != null) {
                    turn.accept(chunk);
                }
            });
        }
    }

    /** Whether a player with a lower number is near the same chunk. */
    private static boolean hasHadTurn(ServerLevel level, int player, int x, int z) {
        for (int i = 0; i < player && i < level.players().size(); i++) {
            if (isNear(level.players().get(i), x, z)) {
                return true;
            }
        }
        return false;
    }

    /** The game counts spectators in its own lists, but not for random ticks. */
    private static boolean isNear(ServerPlayer player, int chunkX, int chunkZ) {
        double x = player.getX() - (chunkX * 16 + 8);
        double z = player.getZ() - (chunkZ * 16 + 8);
        return x * x + z * z < NEAR * NEAR && !player.isSpectator();
    }

    /** As for random ticks, so there are less with a small simulation distance. Null if the chunk has none. */
    @Nullable
    private static LevelChunk ticking(ServerLevel level, int x, int z) {
        long pos = ChunkPos.asLong(x, z);
        return level.shouldTickBlocksAt(pos)
                        && level.getChunkSource().chunkMap.getDistanceManager().hasPlayersNearby(pos)
                ? level.getChunkSource().getChunkNow(x, z)
                : null;
    }
}
