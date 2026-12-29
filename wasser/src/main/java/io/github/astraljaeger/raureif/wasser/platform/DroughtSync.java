package io.github.astraljaeger.raureif.wasser.platform;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells each player whether there is a drought. It compares it with what was sent last, and sends only a difference. This also
 * covers players who join, travel or come back to life.
 */
final class DroughtSync {
    static final DroughtSync INSTANCE = new DroughtSync();

    // By connection, which stays the same when a player respawns or travels, and is forgotten when the player has left.
    private final Map<ServerGamePacketListenerImpl, Boolean> sent = new WeakHashMap<>();

    /** @param players all of the server. The lists of the dimensions leave out those on the death screen. */
    void tick(List<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            boolean active = Droughts.INSTANCE.isDrought(player.serverLevel());
            // Every real client has the channel. Players that other mods or their tests create may not, and would throw.
            if (active != sent.getOrDefault(player.connection, false)
                    && player.connection.hasChannel(DroughtPayload.TYPE)) {
                sent.put(player.connection, active);
                PacketDistributor.sendToPlayer(player, new DroughtPayload(active));
            }
        }
    }
}
