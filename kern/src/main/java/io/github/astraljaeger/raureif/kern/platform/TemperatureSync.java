package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.domain.LocalClimate;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells each player about the temperature around them. It looks once per second and only sends a noticeable change, but
 * at once after joining and in a new dimension. With 36 days per season, that is about four small messages per day.
 */
final class TemperatureSync {
    static final TemperatureSync INSTANCE = new TemperatureSync();

    /** Ticks between two looks. Together with the easing of the client, nothing old is visible for over 10 seconds. */
    static final int INTERVAL = 20;

    /** Degrees Celsius. Also keeps a value close to a limit from going back and forth. */
    private static final float SMALLEST_CHANGE = 0.25f;

    // By connection, which stays the same when a player respawns or travels, and is forgotten when the player has left.
    private final Map<ServerGamePacketListenerImpl, TemperaturePayload> sent = new WeakHashMap<>();
    private int ticks;

    /** @param players all of the server, also those on the death screen */
    void tick(List<ServerPlayer> players) {
        boolean due = ++ticks % INTERVAL == 0;
        for (ServerPlayer player : players) {
            TemperaturePayload last = sent.get(player.connection);
            boolean arrived = last == null || last.dimension() != player.serverLevel().dimension();
            if (arrived || due) {
                TemperaturePayload now = measure(player.serverLevel(), player.blockPosition());
                // Every real client has the channel. Players that other mods or their tests create may not.
                if ((arrived || differs(last, now)) && player.connection.hasChannel(TemperaturePayload.TYPE)) {
                    sent.put(player.connection, now);
                    PacketDistributor.sendToPlayer(player, now);
                }
            }
        }
    }

    private static boolean differs(TemperaturePayload last, TemperaturePayload now) {
        return last.altitudeCooling() != now.altitudeCooling()
                || Math.abs(last.offset() - now.offset()) >= SMALLEST_CHANGE
                || Math.abs(last.local() - now.local()) >= SMALLEST_CHANGE;
    }

    static TemperaturePayload measure(ServerLevel level, BlockPos pos) {
        boolean altitudeCooling = KernConfig.ALTITUDE_COOLING.getAsBoolean();
        // What the client works out by itself.
        float known = LocalClimate.temperature(
                BiomeClimate.yearlyAverage(level.getBiome(pos)), 0f, false, pos.getY(), altitudeCooling);
        return new TemperaturePayload(
                level.dimension(),
                finite(ClimateApi.get().temperature(level, pos) - known),
                finite(((ClimateApiImpl) ClimateApi.get()).modifierOffset(level, pos)),
                altitudeCooling);
    }

    /** Another mod can add anything, such as the result of a division by zero. Clients would leave because of it. */
    private static float finite(float offset) {
        return Float.isFinite(offset) ? offset : 0;
    }
}
