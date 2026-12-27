package io.github.astraljaeger.raureif.kern.platform;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sends the date to players when they join and when it changes, but not otherwise. */
final class CalendarSync {
    private CalendarSync() {}

    /**
     * Sends the date to all players if it is not the one they already have. Cheap enough for every tick.
     *
     * @return whether it was sent
     */
    static boolean sendIfChanged(MinecraftServer server) {
        CalendarData data = CalendarData.of(server);
        int seasonLength = KernConfig.SEASON_LENGTH.getAsInt();
        if (!data.markSent(seasonLength)) {
            return false;
        }
        CalendarPayload payload = new CalendarPayload(data.calendar().date(seasonLength));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            send(player, payload);
        }
        return true;
    }

    static void onLogin(ServerPlayer player) {
        // The player is already in the player list here, so a change is sent to them as well.
        if (!sendIfChanged(player.server)) {
            int seasonLength = KernConfig.SEASON_LENGTH.getAsInt();
            send(
                    player,
                    new CalendarPayload(CalendarData.of(player.server).calendar().date(seasonLength)));
        }
    }

    private static void send(ServerPlayer player, CalendarPayload payload) {
        // Every real client has the channel. Players that other mods or their tests create may not, and would throw.
        if (player.connection.hasChannel(CalendarPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }
}
