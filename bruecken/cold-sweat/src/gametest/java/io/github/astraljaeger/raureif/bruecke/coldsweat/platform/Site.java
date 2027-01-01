package io.github.astraljaeger.raureif.bruecke.coldsweat.platform;

import com.mojang.authlib.GameProfile;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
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
import java.util.Locale;
import java.util.UUID;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** A place on the ground at noon, with everything that a test changes there. On close, all is as before. */
final class Site implements AutoCloseable {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    static final long NOON = 6_000;
    static final long MIDNIGHT = 18_000;

    final GameTestHelper helper;
    final ServerLevel level;
    final MinecraftServer server;

    /** On the ground, in the middle of a chunk that is loaded, as are those around it. */
    final BlockPos ground;

    private final Deque<Runnable> restore = new ArrayDeque<>();

    Site(GameTestHelper helper) {
        this.helper = helper;
        level = helper.getLevel();
        server = level.getServer();
        ground = helper.absolutePos(new BlockPos(0, 1, 0));
        long time = level.getDayTime();
        SeasonInfo date = ClimateApi.get().season(level);
        boolean cycle = level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE);
        restore.push(() -> {
            TestClimate.fixed = null;
            BrueckeColdSweatConfig.TEMPERATURE.set(true);
            level.setDayTime(time);
            run("raureif season set " + date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason());
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(cycle, server);
        });
        // Cold Sweat looks 30 blocks far.
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                level.getChunk((ground.getX() >> 4) + x, (ground.getZ() >> 4) + z);
            }
        }
        level.setDayTime(NOON);
    }

    void later(Runnable undo) {
        restore.push(undo);
    }

    void set(BlockPos pos, BlockState state) {
        BlockState before = level.getBlockState(pos);
        restore.push(() -> level.setBlock(pos, before, FLAGS));
        level.setBlock(pos, state, FLAGS);
    }

    /** Far enough to all sides, so that everything below it is a cave. */
    void ceiling(int height) {
        for (int x = -40; x <= 40; x++) {
            for (int z = -40; z <= 40; z++) {
                set(ground.offset(x, height, z), Blocks.STONE.defaultBlockState());
            }
        }
        waitForLight();
    }

    void waitForLight() {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                var light = level.getChunkSource().getLightEngine().waitForPendingTasks((ground.getX() >> 4) + x, (ground.getZ() >> 4) + z);
                server.managedBlock(() -> {
                    level.getChunkSource().getLightEngine().tryScheduleUpdate(); // it sleeps between two ticks
                    return light.isDone();
                });
            }
        }
    }

    /** What all mods do in the end of each tick. */
    void step(int ticks) {
        for (int i = 0; i < ticks; i++) {
            EventHooks.fireServerTickPost(() -> true, server);
        }
    }

    /** Starts it as an operator. The game takes some seconds until snow falls everywhere. */
    void startEvent(String season, String event) {
        restore.push(() -> {
            run("raureif event stop");
            step(2);
            // Otherwise, it begins to rain again in the next test, and Cold Sweat cools down a little with each tick of it.
            level.setWeatherParameters(0, 0, false, false);
            level.setRainLevel(0);
            level.setThunderLevel(0);
        });
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(true, server);
        level.setWeatherParameters(0, 0, false, false); // no trace of /weather clear
        run("raureif season set " + season + " 18");
        step(1);
        List<String> answer = run("raureif event start " + event);
        helper.assertTrue(answer.toString().contains("started"), "the event must start: " + answer);
        step(3);
    }

    List<String> run(String command) {
        return run(server.createCommandSourceStack(), command);
    }

    List<String> run(CommandSourceStack who, String command) {
        List<String> lines = new ArrayList<>();
        server.getCommands().performPrefixedCommand(who.withSource(new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                lines.add(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        }), command);
        return lines;
    }

    /** Degrees Celsius of Kern. */
    double kern(BlockPos pos) {
        return ClimateApi.get().temperature(level, pos);
    }

    /** Degrees Celsius that Cold Sweat finds at a place, for everything that needs no player. */
    static double coldSweat(ServerLevel level, BlockPos pos) {
        return celsius(WorldHelper.getTemperatureAt(level, pos));
    }

    double coldSweat(BlockPos pos) {
        return coldSweat(level, pos);
    }

    static double celsius(double units) {
        return Temperature.convert(units, Temperature.Units.MC, Temperature.Units.C, true);
    }

    void assertNear(double actual, double expected, double error, String what) {
        helper.assertTrue(Math.abs(actual - expected) <= error, what + ": expected " + expected + ", but was " + actual);
    }

    /** With a real connection, in survival, and without the protection that Cold Sweat gives to new players. */
    ServerPlayer join(BlockPos pos) {
        String name = "cold-sweat-tester";
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        Connection network = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(network);
        NetworkRegistry.configureMockConnection(network);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation());
        server.getPlayerList().placeNewPlayer(network, player, cookie);
        restore.push(() -> leave(player));
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
        player.removeAllEffects();
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return player;
    }

    /** Lets time pass for the temperature of a player. */
    static void tick(ServerPlayer player, int ticks) {
        for (int i = 0; i < ticks; i++) {
            player.tickCount++;
            EventHooks.fireEntityTickPre(player);
            EventHooks.firePlayerTickPre(player);
        }
    }

    /** Seconds until the body is fully cold or hot, or -1 if that never happens. */
    static double secondsToFull(ServerPlayer player) {
        Temperature.set(player, Temperature.Trait.CORE, 0);
        for (int ticks = 1; ticks <= 20 * 1_200; ticks++) {
            tick(player, 1);
            if (Math.abs(Temperature.get(player, Temperature.Trait.CORE)) >= 100) {
                return ticks / 20.0;
            }
        }
        return -1;
    }

    void leave(ServerPlayer player) {
        UUID id = player.getUUID();
        if (server.getPlayerList().getPlayer(id) == player) {
            server.getPlayerList().remove(player);
        }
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

    @Override
    public void close() {
        while (!restore.isEmpty()) {
            restore.pop().run();
        }
    }
}
