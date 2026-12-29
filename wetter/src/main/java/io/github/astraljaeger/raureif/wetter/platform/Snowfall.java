package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.SnowRule;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Lets rain fall as snow where it is cold, on the server, and tells clients whether they should show it. */
public final class Snowfall {
    static final Snowfall INSTANCE = new Snowfall(ClimateApi.get());

    private final ClimateApi climate;

    // By connection, which stays the same when a player respawns or travels, and is forgotten when the player has left.
    private final Map<ServerGamePacketListenerImpl, SnowPayload> sent = new WeakHashMap<>();

    /** Whether the temperature is being asked for. */
    private boolean asking;

    Snowfall(ClimateApi climate) {
        this.climate = climate;
    }

    /**
     * Called by the mixins when the game has asked a biome for rain or snow.
     *
     * @param vanilla the answer of the game. On a client, SnowOnScreen may have changed it already.
     */
    public static Precipitation rainOrSnow(Level level, BlockPos pos, Precipitation vanilla) {
        return level instanceof ServerLevel serverLevel
                ? INSTANCE.change(serverLevel, pos, vanilla)
                : ClientSnow.inRules(ClimateApi.get(), level, pos, vanilla);
    }

    Precipitation change(ServerLevel level, BlockPos pos, Precipitation vanilla) {
        // A modifier of another mod can depend on rain, and would then ask itself for ever.
        if (vanilla == Precipitation.NONE || asking || !isByTemperature(level)) {
            return vanilla;
        }
        asking = true;
        try {
            return SnowRule.isSnow(climate.temperature(level, pos)) ? Precipitation.SNOW : Precipitation.RAIN;
        } finally {
            asking = false;
        }
    }

    /** Whether it would be rain that falls here, if there is any. Without looking for a roof. */
    boolean isRainy(ServerLevel level, BlockPos pos) {
        Precipitation vanilla = level.getBiome(pos).value().getPrecipitationAt(pos);
        return change(level, pos, vanilla) == Precipitation.RAIN;
    }

    boolean isByTemperature(ServerLevel level) {
        return climate.isActive()
                && WetterConfig.SNOW.getAsBoolean()
                && SnowMixinPlugin.isInPlace()
                && climate.hasSeasons(level);
    }

    void onServerTick(ServerTickEvent.Post event) {
        if (climate.isActive()) {
            tick(event.getServer().getPlayerList().getPlayers());
        }
    }

    /** Sends only a difference. A client that knows nothing about its dimension shows vanilla. */
    private void tick(List<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            ServerLevel level = player.serverLevel();
            SnowPayload last = sent.get(player.connection);
            boolean known = last != null && last.dimension() == level.dimension() && last.byTemperature();
            boolean now = isByTemperature(level);
            // Every real client has the channel. Players that other mods or their tests create may not.
            if (now != known && player.connection.hasChannel(SnowPayload.TYPE)) {
                SnowPayload payload = new SnowPayload(level.dimension(), now);
                sent.put(player.connection, payload);
                PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }
}
