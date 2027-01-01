package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.brigadier.context.CommandContextBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.CommandEvent;

/**
 * A short pause between two commands of the suite for each player. The game only counts a command after it has run, and still runs
 * those that wait after it has kicked the player for them. So a changed client could make the server do thousands at once.
 */
final class CommandPause {
    /** Ticks. Nobody types faster. */
    static final int LENGTH = 10;

    /** The tick from which a player may use the next one. */
    private final Map<UUID, Integer> waiting = new HashMap<>();

    /** Only for what players type themselves. Operators, command blocks and functions are free. */
    void onCommand(CommandEvent event) {
        CommandContextBuilder<CommandSourceStack> command = event.getParseResults().getContext();
        CommandSourceStack source = command.getSource();
        if (!(source.source instanceof ServerPlayer player)
                || source.hasPermission(Commands.LEVEL_GAMEMASTERS)
                || command.getNodes().isEmpty()
                || !command.getNodes().getFirst().getNode().getName().equals("raureif")) {
            return;
        }
        int now = player.server.getTickCount();
        waiting.values().removeIf(end -> end <= now);
        if (waiting.putIfAbsent(player.getUUID(), now + LENGTH) != null) {
            event.setCanceled(true);
            source.sendFailure(Component.translatable("commands.raureif_kern.wait"));
        }
    }

    /** In singleplayer, the next world counts its ticks from the beginning. */
    void forget() {
        waiting.clear();
    }
}
