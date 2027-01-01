package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A player with a changed client who sends commands as fast as possible. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class CommandPauseGameTests {
    private static final String TEMPLATE = "empty";

    private CommandPauseGameTests() {}

    private static final class Player extends ServerPlayer {
        final List<String> messages = new ArrayList<>();
        private final int permission;

        Player(ServerLevel level, String name, int permission) {
            super(level.getServer(), level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name), ClientInformation.createDefault());
            this.permission = permission;
        }

        @Override
        protected int getPermissionLevel() {
            return permission;
        }

        @Override
        public void sendSystemMessage(Component message, boolean overlay) {
            Component text = message.getSiblings().getFirst(); // the game puts it into a red one
            messages.add(((TranslatableContents) text.getContents()).getKey());
        }
    }

    /** @return how many of them would run */
    private static int send(Consumer<CommandEvent> pause, CommandSourceStack source, String command, int times) {
        // Not that of the server, because Kern alone has no command for players.
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        List.of("raureif", "help").forEach(name -> dispatcher.register(Commands.literal(name).executes(context -> 1)));
        int allowed = 0;
        for (int i = 0; i < times; i++) {
            CommandEvent event = new CommandEvent(dispatcher.parse(command, source));
            pause.accept(event);
            allowed += event.isCanceled() ? 0 : 1;
        }
        return allowed;
    }

    // In a batch of its own, because it goes on for several ticks.
    @GameTest(template = TEMPLATE, batch = "raureif_kern_command_pause")
    public static void onlyPlayersHaveToWait(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Consumer<CommandEvent> pause = new CommandPause()::onCommand;
        Player player = new Player(level, "pause-player", 0);
        Player other = new Player(level, "pause-other", 0);
        CommandSourceStack source = player.createCommandSourceStack();
        helper.assertValueEqual(send(pause, source, "raureif", 100), 1, "of a hundred at once");
        helper.assertValueEqual(player.messages.size(), 99, "messages");
        helper.assertValueEqual(player.messages.getFirst(), "commands.raureif_kern.wait", "message");
        helper.assertValueEqual(send(pause, other.createCommandSourceStack(), "raureif", 5), 1, "of another player");
        helper.assertValueEqual(send(pause, source, "help", 5), 5, "commands of the game");
        helper.assertValueEqual(
                send(pause, new Player(level, "pause-operator", 2).createCommandSourceStack(), "raureif", 5), 5, "of an operator");
        helper.assertValueEqual(send(pause, level.getServer().createCommandSourceStack(), "raureif", 5), 5, "from the console");
        helper.runAfterDelay(CommandPause.LENGTH - 2, () ->
                helper.assertValueEqual(send(pause, source, "raureif", 5), 0, "a little later"));
        helper.runAfterDelay(CommandPause.LENGTH + 1, () -> {
            helper.assertValueEqual(send(pause, source, "raureif", 5), 1, "after the pause");
            helper.succeed();
        });
    }

    /** With the listener of the mod. The server sends this event before each command. */
    @GameTest(template = TEMPLATE)
    public static void theModListens(GameTestHelper helper) {
        Player player = new Player(helper.getLevel(), "pause-real", 0);
        helper.assertValueEqual(send(NeoForge.EVENT_BUS::post, player.createCommandSourceStack(), "raureif", 3), 1, "of three at once");
        helper.succeed();
    }
}
