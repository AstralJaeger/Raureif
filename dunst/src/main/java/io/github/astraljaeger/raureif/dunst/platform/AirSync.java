package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.domain.AirClock;
import io.github.astraljaeger.raureif.dunst.domain.Stages;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells each player about the air around them. It compares it with what was sent last, and sends only a difference. This also
 * covers players who join, travel or come back to life.
 */
final class AirSync {
    static final AirSync INSTANCE = new AirSync();

    /** Ticks between two messages for the same player. */
    static final int PAUSE = 1_200;

    // By connection, which stays the same when a player respawns or travels, and is forgotten when the player has left.
    private final Map<ServerGamePacketListenerImpl, AirPayload> sent = new WeakHashMap<>();

    /** Ticks after which every rain is over. */
    static final int LONGEST_RAIN = 72_000;

    /** By player, so that nobody is told twice after coming back. Only as long as the rain can last. */
    final Map<UUID, Told> told = new HashMap<>();

    /** The last message of a player: for which rain, and in which tick of the server. */
    record Told(AirClockKey rain, int tick) {}

    record AirClockKey(int era, int rain) {}

    private AirSync() {}

    /** In singleplayer, the next world is another server. */
    void forget() {
        told.clear();
    }

    /** @param players all of the server. The lists of the dimensions leave out those on the death screen. */
    void tick(List<ServerPlayer> players) {
        // A copy, because an advancement can run a function that removes a player.
        for (ServerPlayer player : List.copyOf(players)) {
            AirPayload now = measure(player);
            // Every real client has the channel. Players that other mods or their tests create may not, and would throw.
            AirPayload last = sent.get(player.connection);
            if ((last == null ? !now.isClear() : !now.equals(last))
                    && player.connection.hasChannel(AirPayload.TYPE)) {
                sent.put(player.connection, now);
                PacketDistributor.sendToPlayer(player, now);
            }
            if (now.acidRain() && player.isAlive() && !player.isSpectator()) {
                AcidRain.IN_ACID_RAIN.trigger(player);
            }
            if (now.stage() >= Stages.SMOG) {
                warn(player);
            }
        }
    }

    private static AirPayload measure(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        LevelChunk chunk = AirRules.chunk(level, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !AirRules.INSTANCE.isOn() || !AirRules.hasAir(level)) {
            return new AirPayload(level.dimension(), 0, Stages.CLEAR, false);
        }
        double around = blended(level, chunk, player.getX(), player.getZ());
        int stage = AirRules.INSTANCE.stage(level, chunk);
        return new AirPayload(
                level.dimension(),
                (int) Math.round(100 * AirRules.stages().thickness(around)),
                stage,
                stage >= Stages.SMOG && AcidRain.INSTANCE.falls(level, chunk, pos.above()));
    }

    /** Smoke at a place, evenly from the middle of one chunk to that of the next, so that nobody sees a border. */
    static double blended(ServerLevel level, LevelChunk own, double x, double z) {
        double chunkX = x / 16 - 0.5;
        double chunkZ = z / 16 - 0.5;
        int west = Mth.floor(chunkX);
        int north = Mth.floor(chunkZ);
        double east = chunkX - west;
        double south = chunkZ - north;
        return (1 - south) * ((1 - east) * smoke(level, own, west, north) + east * smoke(level, own, west + 1, north))
                + south * ((1 - east) * smoke(level, own, west, north + 1) + east * smoke(level, own, west + 1, north + 1));
    }

    /** What is not loaded counts like the chunk of the player. */
    private static double smoke(ServerLevel level, LevelChunk own, int x, int z) {
        LevelChunk chunk = AirRules.chunk(level, x, z);
        return AirRules.INSTANCE.smoke(level, chunk == null ? own : chunk);
    }

    /** One message per rain. */
    private void warn(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        // Where the player could be rained on, so also if they stand below a roof.
        BlockPos pos = player.blockPosition();
        LevelChunk chunk = AirRules.chunk(level, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null
                || !DunstConfig.MESSAGES.getAsBoolean()
                || !level.isRaining()
                || player.isFakePlayer()
                || !AcidRain.isComing(level, chunk)
                || !level.isRainingAt(AirRules.surface(chunk))) {
            return;
        }
        AirClock clock = AirClockData.clock(level);
        boolean falling = clock.rainingFor() >= AcidRain.WARNING;
        if (clock.rainingFor() == 0 || !AcidRain.isAllowed(level, chunk)) {
            return; // another mod has prevented it
        }
        AirClockKey rain = new AirClockKey(clock.era(), clock.rain());
        int now = player.server.getTickCount();
        Told last = told.get(player.getUUID());
        if (last != null && (last.rain.equals(rain) || now - last.tick < PAUSE)
                || !player.connection.hasChannel(RainWarning.TYPE)) {
            return;
        }
        told.values().removeIf(old -> now - old.tick > LONGEST_RAIN);
        told.put(player.getUUID(), new Told(rain, now));
        PacketDistributor.sendToPlayer(player, new RainWarning(falling));
    }
}
