package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.kern.application.CalendarService;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sends the date to players when they join and when it changes, but not otherwise. Advancements hear of it then too. */
final class CalendarSync {
    /**
     * Players whose client does not know any advancements yet. It shows nothing for those that it gets together with the
     * first list, so they have to wait until after their first tick.
     */
    private static final Set<UUID> JOINED = new LinkedHashSet<>();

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
        CalendarDate date = data.calendar().date(seasonLength);
        // A copy, because an advancement can run a function that removes a player.
        for (ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            send(player, date);
            if (!JOINED.contains(player.getUUID())) {
                SeasonTrigger.INSTANCE.trigger(player, CalendarService.toApi(date));
            }
        }
        return true;
    }

    static void onLogin(ServerPlayer player) {
        JOINED.add(player.getUUID());
        // The player is already in the player list here, so a change is sent to them as well.
        if (!sendIfChanged(player.server)) {
            int seasonLength = KernConfig.SEASON_LENGTH.getAsInt();
            send(player, CalendarData.of(player.server).calendar().date(seasonLength));
        }
    }

    /** Tells advancements about players who have joined. Must be called in every tick. */
    static void welcome(MinecraftServer server) {
        if (JOINED.isEmpty()) {
            return;
        }
        int seasonLength = KernConfig.SEASON_LENGTH.getAsInt();
        SeasonInfo date = CalendarService.toApi(CalendarData.of(server).calendar().date(seasonLength));
        // A copy, because an advancement can run a function that lets a player leave.
        for (UUID id : List.copyOf(JOINED)) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) {
                JOINED.remove(id); // has left, maybe to another world in singleplayer
            } else if (player.tickCount > 0) {
                JOINED.remove(id);
                SeasonTrigger.INSTANCE.trigger(player, date);
            }
        }
    }

    private static void send(ServerPlayer player, CalendarDate date) {
        // Every real client has the channel. Players that other mods or their tests create may not, and would throw.
        if (player.connection.hasChannel(CalendarPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, new CalendarPayload(date));
        }
    }
}
