package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.RainSpell;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Weather events for tests that run within one tick of the server: a plan without events, clear weather, a calendar that
 * runs without players and default settings, whatever the config files say. It is 15 °C everywhere, and the random numbers of the level start from a
 * fixed seed. On close, also after a
 * failure, it undoes all changes and removes the players.
 */
final class EventSession implements AutoCloseable {
    static final long DAY = 24_000;
    static final int WARNING = 2_400;

    /** Days per season. */
    static final int LENGTH = 36;

    /** Nothing around it is updated, so nothing flows, falls or breaks. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final Method ADVANCE_WEATHER =
            ObfuscationReflectionHelper.findMethod(ServerLevel.class, "advanceWeatherCycle");
    private static final Method TICK_TIME = ObfuscationReflectionHelper.findMethod(ServerLevel.class, "tickTime");

    final GameTestHelper helper;
    final MinecraftServer server;
    final ServerLevel level;

    /** The chunk of the test, which the game keeps ticking. */
    final ChunkPos chunk;

    private final Deque<Runnable> restore = new ArrayDeque<>();
    private final List<ServerPlayer> players = new ArrayList<>();

    EventSession(GameTestHelper helper) {
        this.helper = helper;
        level = helper.getLevel();
        server = level.getServer();
        chunk = new ChunkPos(helper.absolutePos(BlockPos.ZERO));
        helper.assertTrue(level.shouldTickBlocksAt(chunk.toLong()), "the chunk of a test must tick");
        TestChunks.settle(helper, at(-1, 0, -1), at(16, 0, 16));

        restore.push(() -> items().forEach(ItemEntity::discard));
        DimensionDataStorage storage = level.getDataStorage();
        WeatherData plan = WeatherData.of(storage);
        restore.push(() -> storage.set(WeatherData.FILE, plan));
        storage.set(WeatherData.FILE, new WeatherData());
        restore.push(KernCalendar.rememberDay(level));
        boolean frozen = server.tickRateManager().isFrozen();
        long gameTime = level.getGameTime();
        long dayTime = level.getDayTime();
        ServerLevelData data = (ServerLevelData) level.getLevelData();
        int clear = data.getClearWeatherTime();
        int rain = data.getRainTime();
        int thunder = data.getThunderTime();
        boolean raining = data.isRaining();
        boolean thundering = data.isThundering();
        float rainLevel = level.getRainLevel(1f);
        // The getter would multiply it with the rain.
        float thunderLevel = ObfuscationReflectionHelper.getPrivateValue(Level.class, level, "thunderLevel");
        restore.push(() -> {
            freeze(frozen);
            data.setGameTime(gameTime);
            KernCalendar.setDayTime(level, dayTime);
            level.setWeatherParameters(clear, rain, raining, thundering);
            data.setThunderTime(thunder);
            level.setRainLevel(rainLevel);
            level.setThunderLevel(thunderLevel);
            TestClimate.fix(null);
            level.random.setSeed(RandomSource.create().nextLong());
        });
        level.random.setSeed(20261229L);
        override(KernCalendar.setting("calendar.seasonLengthDays"), LENGTH);
        override(KernCalendar.setting("calendar.pauseWhenEmpty"), false);
        override(KernCalendar.setting("climate.altitudeCooling"), false);
        for (ModConfigSpec.ConfigValue<Boolean> setting : List.of(
                WetterConfig.GROWTH, WetterConfig.BEES_REST, WetterConfig.CATS, WetterConfig.DOGS_PLAY, WetterConfig.DOGS_SEEK_SHADE, WetterConfig.VILLAGERS, WetterConfig.RAIN, WetterConfig.SNOW)) {
            override(setting, setting.getDefault());
        }
        override(WetterConfig.SLOWDOWN, WetterConfig.SLOWDOWN.getDefault());
        override(WetterConfig.ICE_DISTANCE, 0);
        override(WetterConfig.WARNING_MINUTES, 2);
        WetterConfig.MAXIMUM.values().forEach(setting -> override(setting, setting.getDefault()));
        rule(GameRules.RULE_WEATHER_CYCLE, true);
        rule(GameRules.RULE_DOMOBLOOT, true);
        level.setWeatherParameters(0, 0, false, false);
        level.setRainLevel(0f);
        level.setThunderLevel(0f);
        KernCalendar.setDayTime(level, 6_000);
        TestClimate.fix(15f);
        setDate("spring", 14);
        install();
        // Kern notices the end of a frost at the end of a tick. Runs after the plan has been put back.
        restore.addLast(() -> EventHooks.fireServerTickPost(() -> true, server));
        step(1);
    }

    <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
        T previous = setting.get();
        restore.push(() -> setting.set(previous));
        setting.set(value); // in memory only
    }

    void rule(GameRules.Key<GameRules.BooleanValue> key, boolean value) {
        GameRules.BooleanValue rule = level.getGameRules().getRule(key);
        boolean previous = rule.get();
        restore.push(() -> rule.set(previous, server));
        rule.set(value, server);
    }

    void later(Runnable undo) {
        restore.push(undo);
    }

    <T extends Event> void listen(Class<T> type, Consumer<T> listener) {
        NeoForge.EVENT_BUS.addListener(type, listener);
        restore.push(() -> NeoForge.EVENT_BUS.unregister(listener));
    }

    void setDate(String season, int day) {
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(),
                        "raureif season set " + season + " " + day);
        helper.assertValueEqual(ClimateApi.get().season(level).dayOfSeason(), day, "date");
    }

    long time() {
        return ClimateApi.get().calendarTime(level);
    }

    /** With the usual warning, which starts in the given number of ticks. */
    PlannedEvent event(WeatherEvent type, long ticksUntilWarning, long duration) {
        long warning = time() + ticksUntilWarning;
        return new PlannedEvent(type, warning, warning + WARNING, warning + WARNING + duration, false);
    }

    /** Replaces the plan of the current season, without rain. */
    void install(PlannedEvent... events) {
        install(List.of(), events);
    }

    void install(List<RainSpell> rain, PlannedEvent... events) {
        WeatherData.of(level.getDataStorage())
                .setSchedule(new SeasonSchedule(time() / (LENGTH * DAY), LENGTH, List.of(events), rain));
    }

    /** From its first tick on, already announced. */
    void begin(WeatherEvent type, int duration) {
        install(event(type, 1, duration));
        step(1 + WARNING);
    }

    /** A whole storm, from its first tick to its end. */
    void hail(int duration) {
        begin(WeatherEvent.HAIL, duration);
        step(duration);
    }

    SeasonSchedule schedule() {
        return WeatherData.of(level.getDataStorage()).schedule();
    }

    /** As after stopping and starting the server: the plan is saved, and everything else is forgotten. */
    void restart() {
        restart(data -> {});
    }

    /** @param damage changes the file while the server is stopped */
    void restart(Consumer<CompoundTag> damage) {
        CompoundTag file = new CompoundTag();
        CompoundTag data = WeatherData.of(level.getDataStorage()).save(new CompoundTag(), level.registryAccess());
        damage.accept(data);
        file.put("data", data);
        Path folder = server.getWorldPath(LevelResource.ROOT).resolve("raureif_wetter_gametest_events");
        Path path = folder.resolve(WeatherData.FILE + ".dat");
        try {
            Files.createDirectory(folder);
            try {
                NbtIo.writeCompressed(file, path);
                WeatherData loaded = WeatherData.of(
                        new DimensionDataStorage(folder.toFile(), server.getFixerUpper(), level.registryAccess()));
                helper.assertTrue(loaded.schedule() != null, "the plan must be loaded");
                level.getDataStorage().set(WeatherData.FILE, loaded);
            } finally {
                IOUtilities.waitUntilIOWorkerComplete(); // it still looks into the folder
                Files.deleteIfExists(path);
                Files.delete(folder);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        HailStorm.INSTANCE.tick(level, null, time());
    }

    /** What the server does in each tick with weather, time and calendar. */
    void step(int count) {
        for (int i = 0; i < count; i++) {
            if (server.tickRateManager().runsNormally()) {
                invoke(ADVANCE_WEATHER);
                invoke(TICK_TIME);
            }
            EventHooks.fireServerTickPost(() -> true, server);
        }
    }

    private void invoke(Method method) {
        try {
            method.invoke(level);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    void freeze(boolean frozen) {
        server.tickRateManager().setFrozen(frozen);
        server.tickRateManager().tick(); // applies it
    }

    /** Always with the same names, because NeoForge keeps a list of all it has seen. */
    ServerPlayer join(BlockPos pos) {
        String name = "event-test-" + players.size();
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        restore.push(() -> remove(profile.getId()));
        Connection network = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(network);
        NetworkRegistry.configureMockConnection(network);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation());
        server.getPlayerList().placeNewPlayer(network, player, cookie);
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        players.add(player);
        return player;
    }

    /** The server saves a player on removal, so the files are deleted afterwards. */
    private void remove(UUID id) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null) {
            server.getPlayerList().remove(player);
        }
        try {
            Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat"));
            Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat_old"));
            Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json"));
            Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(id + ".json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** In the chunk of the test, high above the ground. */
    BlockPos at(int x, int y, int z) {
        return chunk.getBlockAt(x, 150 + y, z);
    }

    void set(BlockPos pos, BlockState state) {
        BlockState previous = level.getBlockState(pos);
        restore.push(() -> level.setBlock(pos, previous, FLAGS));
        level.setBlock(pos, state, FLAGS);
    }

    /** Fills a layer of the chunk. */
    void floor(int y, BlockState state) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                set(at(x, y, z), state);
            }
        }
    }

    void assertBlock(BlockPos pos, Block expected, String what) {
        BlockState state = level.getBlockState(pos);
        helper.assertTrue(state.is(expected), what + " is " + state);
    }

    void setBiome(ResourceKey<Biome> biome) {
        ResourceKey<Biome> before = level.getBiome(at(8, 0, 8)).unwrapKey().orElseThrow();
        restore.push(() -> fillBiome(before));
        fillBiome(biome);
        helper.assertTrue(level.getBiome(at(8, 0, 8)).is(biome), "biome must be " + biome.location());
    }

    /** Only a part of what {@link #setBiome(ResourceKey)} has filled, which also undoes it. */
    void setBiome(ResourceKey<Biome> biome, BlockPos from, BlockPos to) {
        fillBiome(biome, from, to);
    }

    private void fillBiome(ResourceKey<Biome> biome) {
        fillBiome(biome, at(0, -10, 0).offset(-8, 0, -8), at(15, 10, 15).offset(8, 0, 8));
    }

    private void fillBiome(ResourceKey<Biome> biome, BlockPos from, BlockPos to) {
        FillBiomeCommand.fill(
                        level,
                        from,
                        to,
                        level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(biome))
                .orThrow();
    }

    List<ItemEntity> items() {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(at(8, 0, 8)).inflate(60, 200, 60));
    }

    List<String> run(String command) {
        List<String> answers = new ArrayList<>();
        CommandSource console = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                answers.add(message.getString());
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
        };
        server.getCommands()
                .performPrefixedCommand(server.createCommandSourceStack().withSource(console), command);
        return answers;
    }

    @Override
    public void close() {
        while (!restore.isEmpty()) {
            restore.pop().run();
        }
    }
}
