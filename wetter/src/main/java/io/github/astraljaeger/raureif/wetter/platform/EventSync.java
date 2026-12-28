package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.EventNotice;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * Tells each player about the event in their dimension. In every tick it compares what a player should see with what was
 * sent to them last, and sends only a difference. This also covers players who join, travel or come back to life, and
 * events that are cancelled.
 */
final class EventSync {
    static final EventSync INSTANCE = new EventSync();

    /** Length of the warning in a preview, and of the event after it. */
    static final int PREVIEW_TICKS = 15 * 20;

    // By connection, which stays the same when a player respawns or travels. Both forget it when the player has left.
    private final Map<ServerGamePacketListenerImpl, EventNotice> sent = new WeakHashMap<>();
    private final Map<ServerGamePacketListenerImpl, EventNotice> previews = new WeakHashMap<>();

    /**
     * @param players all of the server. The lists of the dimensions leave out those on the death screen.
     * @param events the event that players in a dimension should see, or null
     */
    void tick(List<ServerPlayer> players, Function<ServerLevel, EventNotice> events) {
        ServerLevel level = null;
        EventNotice event = null;
        for (ServerPlayer player : players) {
            // Most players are in the same dimension.
            if (player.serverLevel() != level) {
                level = player.serverLevel();
                event = events.apply(level);
            }
            update(player.connection, event, level.getGameTime());
        }
    }

    /** Shows an event to a single player. Real events are more important, so they end it. */
    void preview(ServerPlayer player, WeatherEvent type) {
        long start = player.serverLevel().getGameTime() + PREVIEW_TICKS;
        previews.put(player.connection, new EventNotice(type, start, start + PREVIEW_TICKS));
    }

    private void update(ServerGamePacketListenerImpl connection, @Nullable EventNotice event, long gameTime) {
        EventNotice shown = event;
        EventNotice preview = previews.get(connection);
        if (preview != null) {
            if (event != null || preview.isOver(gameTime)) {
                previews.remove(connection);
            } else {
                shown = preview;
            }
        }
        // Every real client has the channel. Players that other mods or their tests create may not, and would throw.
        if (!Objects.equals(shown, sent.get(connection)) && connection.hasChannel(EventPayload.TYPE)) {
            sent.put(connection, shown);
            PacketDistributor.sendToPlayer(connection.player, new EventPayload(Optional.ofNullable(shown)));
        }
    }
}
