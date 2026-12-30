package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import com.mojang.authlib.GameProfile;
import dev.latvian.mods.kubejs.KubeJSPaths;
import dev.latvian.mods.kubejs.core.ReloadableServerResourcesKJS;
import dev.latvian.mods.kubejs.script.ConsoleJS;
import dev.latvian.mods.kubejs.script.ConsoleLine;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.api.WeatherApi;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Real scripts in the folder of the game, loaded by KubeJS itself. On close, they are gone, and all is as before. */
final class ScriptSession implements AutoCloseable {
    /** Below that of the repository, in the wiki too. */
    static final Path REPOSITORY = Path.of(System.getProperty("raureif.repository"));

    static final Path EXAMPLES = REPOSITORY.resolve("bruecken/kubejs/examples");

    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    final GameTestHelper helper;
    final MinecraftServer server;
    final ServerLevel level;

    /** What the player was told. */
    final List<String> told = new ArrayList<>();

    private final Path folder = KubeJSPaths.SERVER_SCRIPTS.resolve("raureif_tests");
    private final Deque<Runnable> restore = new ArrayDeque<>();
    private int files;

    ScriptSession(GameTestHelper helper) {
        this.helper = helper;
        level = helper.getLevel();
        server = level.getServer();
        Heard.take();
        restore.push(() -> {
            deleteScripts();
            reload();
            Heard.take();
        });
    }

    /** A script that has {@code Heard}, in a file of its own. Its first line is line 1. */
    ScriptSession write(String script) {
        // All files share the names at their top, so each one needs its own.
        String heard = "Heard" + files;
        return writeFile(
                "test_" + files++ + ".js",
                "const " + heard + " = Java.loadClass('" + Heard.class.getName() + "'); " + script.replace("Heard.", heard + "."));
    }

    ScriptSession writeExample(String name) {
        try {
            return writeFile(name, Files.readString(EXAMPLES.resolve(name)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ScriptSession writeFile(String name, String text) {
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve(name), text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return this;
    }

    void deleteScripts() {
        try {
            if (Files.exists(folder)) {
                for (Path file : Files.list(folder).toList()) {
                    Files.delete(file);
                }
                Files.delete(folder);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** As {@code /kubejs reload server-scripts}. Errors are kept from now on. */
    ScriptSession reload() {
        ((ReloadableServerResourcesKJS) server.getServerResources().managers()).kjs$getServerScriptManager().reload();
        ConsoleJS.SERVER.startCapturingErrors();
        return this;
    }

    /** Errors since the scripts were loaded, with file and line. */
    static List<String> errors() {
        return ConsoleJS.SERVER.errors.stream().map(ConsoleLine::getText).toList();
    }

    void assertNoErrors(String when) {
        helper.assertValueEqual(errors(), List.of(), "errors " + when);
    }

    void assertHeard(String when, String... expected) {
        helper.assertValueEqual(Heard.take(), List.of(expected), "heard " + when);
    }

    /** One error that contains all of this. */
    void assertError(String when, String... parts) {
        List<String> errors = errors();
        helper.assertValueEqual(errors.size(), 1, "number of errors " + when + ": " + errors);
        for (String part : parts) {
            helper.assertTrue(errors.getFirst().contains(part), "error " + when + " has no " + part + ": " + errors);
        }
        clearErrors();
    }

    static void clearErrors() {
        ConsoleJS.SERVER.errors.clear();
    }

    void later(Runnable undo) {
        restore.push(undo);
    }

    /** For tests that change the weather. The plan of a season only depends on the world, so a visit to another one renews it. */
    void changesWeather() {
        ServerLevelData data = (ServerLevelData) level.getLevelData();
        int clear = data.getClearWeatherTime();
        int rain = data.getRainTime();
        int thunder = data.getThunderTime();
        boolean isRaining = data.isRaining();
        boolean isThundering = data.isThundering();
        boolean cycle = level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE);
        SeasonInfo now = ClimateApi.get().season(level);
        restore.push(() -> {
            run("raureif event stop");
            run("raureif season set " + (now.season() == Season.SUMMER ? "winter" : "summer") + " 1");
            WeatherApi.get().nextEvent(level);
            run("raureif season set " + KernEvents.text(now.season()) + " " + now.dayOfSeason());
            WeatherApi.get().nextEvent(level);
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(cycle, server);
            level.setWeatherParameters(clear, rain, isRaining, isThundering);
            data.setThunderTime(thunder);
        });
    }

    void run(String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    /** What all mods do in the end of each tick. */
    void step(int ticks) {
        for (int i = 0; i < ticks; i++) {
            EventHooks.fireServerTickPost(() -> true, server);
        }
    }

    /** High above the test, where nothing else is. */
    BlockPos at(int x, int y, int z) {
        return helper.absolutePos(BlockPos.ZERO).offset(x, 120 + y, z);
    }

    void set(BlockPos pos, BlockState state) {
        BlockState before = level.getBlockState(pos);
        restore.push(() -> level.setBlock(pos, before, FLAGS));
        level.setBlock(pos, state, FLAGS);
    }

    /** With a real connection. Stands at the middle of the place. */
    ServerPlayer join(BlockPos pos) {
        String name = "script-tester";
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        Connection network = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(network);
        NetworkRegistry.configureMockConnection(network);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation()) {
            @Override
            public void sendSystemMessage(Component message, boolean overlay) {
                told.add(message.getString());
            }
        };
        server.getPlayerList().placeNewPlayer(network, player, cookie);
        restore.push(() -> remove(player));
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        told.clear();
        return player;
    }

    private void remove(ServerPlayer player) {
        UUID id = player.getUUID();
        server.getPlayerList().remove(player);
        try {
            for (Path file : List.of(
                    server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat"),
                    server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat_old"),
                    server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json"),
                    server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(id + ".json"))) {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** What the player is told after a click with an item. */
    String click(ServerPlayer player, String item) {
        told.clear();
        player.setItemInHand(
                InteractionHand.MAIN_HAND,
                new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(item)).orElseThrow()));
        CommonHooks.onItemRightClick(player, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return String.join(" | ", told);
    }

    @Override
    public void close() {
        while (!restore.isEmpty()) {
            restore.pop().run();
        }
    }
}
