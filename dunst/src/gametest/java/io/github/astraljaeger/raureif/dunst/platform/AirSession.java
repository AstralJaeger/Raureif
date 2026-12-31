package io.github.astraljaeger.raureif.dunst.platform;


import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.dunst.domain.AirClock;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Air for tests that run within one tick of the server, on a floor of stone high above the ground: default settings, plains in
 * summer, clear weather, clean air and a new clock. {@link #minutes} lets time pass for the smoke alone, and {@link #step} for
 * the whole server. On close, also after a failure, it undoes all changes.
 */
final class AirSession implements AutoCloseable {
    static final int MINUTE = 1_200;

    /** Not at the same time as other tests, which could light a campfire in the same chunk. */
    static final String BATCH = "dunst";

    /** Nothing around it is updated. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final int BOTTOM = 150;

    final GameTestHelper helper;
    final MinecraftServer server;
    final ServerLevel level;
    final ChunkPos chunk;

    private final Deque<Runnable> restore = new ArrayDeque<>();
    private final Map<UUID, EmbeddedChannel> channels = new HashMap<>();
    private final Random random = new Random(1);

    AirSession(GameTestHelper helper) {
        this.helper = helper;
        level = helper.getLevel();
        server = level.getServer();
        chunk = new ChunkPos(helper.absolutePos(BlockPos.ZERO));
        try {
            prepare();
        } catch (Throwable e) {
            close();
            throw e;
        }
    }

    private void prepare() {
        TestChunks.loadAround(helper, 3);
        restore.push(this::cleanAir);
        cleanAir();
        DimensionDataStorage storage = level.getDataStorage();
        AirClockData clock = AirClockData.of(storage);
        restore.push(() -> storage.set(AirClockData.FILE, clock));
        storage.set(AirClockData.FILE, AirClockData.fresh());
        ServerLevelData data = (ServerLevelData) level.getLevelData();
        int clear = data.getClearWeatherTime();
        int rain = data.getRainTime();
        int thunder = data.getThunderTime();
        boolean raining = data.isRaining();
        boolean thundering = data.isThundering();
        float rainLevel = level.getRainLevel(1f);
        restore.push(() -> {
            level.setWeatherParameters(clear, rain, raining, thundering);
            data.setThunderTime(thunder);
            level.setRainLevel(rainLevel);
            EventHooks.fireServerTickPost(() -> true, server);
        });
        // Undone before the tick above, so that all mods see the old date in it.
        restore.push(KernCalendar.rememberDay(level));
        Burning.Reader reader = Burning.reader;
        restore.push(() -> {
            TestConditions.reset();
            AirSync.INSTANCE.forget();
            AirRules.setOtherMod(false);
            Burning.reader = reader;
            Burning.forgetFailures();
        });
        long time = level.getDayTime();
        restore.push(() -> KernCalendar.setDayTime(level, time));
        KernCalendar.setDayTime(level, 6_000);
        override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
        override(KernCalendar.setting("calendar.pauseWhenEmpty"), false);
        override(KernCalendar.setting("climate.altitudeCooling"), false);
        resetAll(DunstConfig.SPEC.getValues());
        // Not the frosts of Wetter, which can come at any time in the run with all mods.
        override(DunstConfig.FROSTS, List.of(TestConditions.FROST.toString(), TestConditions.SECOND_FROST.toString()));
        setBiome(Biomes.PLAINS);
        fill(at(-16, -1, -16), at(31, -1, 31), Blocks.STONE.defaultBlockState());
        setRain(false);
        command("raureif season set summer 19");
        step(1); // so that Kern knows the weather
        for (LevelChunk near : List.of(chunk(), chunk(1, 0), chunk(0, 1))) {
            helper.assertTrue(Burning.sources(near).isEmpty(), "something else burns in the chunk of the test");
        }
    }

    private void cleanAir() {
        LoadedChunks.all(level).forEach(loaded -> loaded.removeData(ChunkAir.TYPE));
    }

    private void resetAll(Object setting) {
        if (setting instanceof ModConfigSpec.ConfigValue<?> value) {
            reset(value);
        } else if (setting instanceof UnmodifiableConfig section) {
            section.entrySet().forEach(entry -> resetAll(entry.getValue()));
        }
    }

    private <T> void reset(ModConfigSpec.ConfigValue<T> setting) {
        override(setting, setting.getDefault());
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

    // Blocks

    BlockPos at(int x, int y, int z) {
        return chunk.getBlockAt(0, BOTTOM + y, 0).offset(x, 0, z);
    }

    void set(BlockPos pos, BlockState state) {
        BlockState previous = level.getBlockState(pos);
        BlockPos place = pos.immutable();
        restore.push(() -> level.setBlock(place, previous, FLAGS));
        level.setBlock(place, state, FLAGS);
    }

    void fill(BlockPos from, BlockPos to, BlockState state) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (level.getBlockState(pos) != state) {
                set(pos, state);
            }
        }
    }

    static BlockState lit(Block block) {
        return block.defaultBlockState().setValue(BlockStateProperties.LIT, true);
    }

    /** Burning furnaces in a row, in the chunk of a position. */
    void furnaces(BlockPos from, int count) {
        for (int i = 0; i < count; i++) {
            set(from.offset(i % 16, i / 16, 0), lit(Blocks.FURNACE));
        }
    }

    void setBiome(ResourceKey<Biome> biome) {
        ResourceKey<Biome> before = level.getBiome(at(8, 0, 8)).unwrapKey().orElseThrow();
        restore.push(() -> fillBiome(before));
        fillBiome(biome);
        helper.assertTrue(level.getBiome(at(8, 0, 8)).is(biome), "biome must be " + biome.location());
    }

    private void fillBiome(ResourceKey<Biome> biome) {
        FillBiomeCommand.fill(
                        level,
                        at(-16, -6, -16),
                        at(31, 9, 31),
                        level.registryAccess()
                                .registryOrThrow(Registries.BIOME)
                                .getHolderOrThrow(biome))
                .orThrow();
    }

    // Air

    LevelChunk chunk() {
        return chunk(0, 0);
    }

    /** @param x chunks to the east of the test */
    LevelChunk chunk(int x, int z) {
        return level.getChunk(chunk.x + x, chunk.z + z);
    }

    double smoke() {
        return smoke(chunk());
    }

    double smoke(LevelChunk where) {
        return AirRules.INSTANCE.smoke(level, where);
    }

    void setSmoke(double smoke) {
        setSmoke(chunk(), smoke);
    }

    void setSmoke(LevelChunk where, double smoke) {
        AirRules.INSTANCE.add(level, where, smoke - smoke(where));
    }

    int stage() {
        return AirRules.INSTANCE.stage(level, chunk());
    }

    /** As it is saved, without letting time pass for it. */
    static double raw(LevelChunk where) {
        ChunkAir air = where.getExistingDataOrNull(ChunkAir.TYPE);
        return air == null ? 0 : air.air.smoke();
    }

    /** In all loaded chunks of the dimension. */
    double sum() {
        return LoadedChunks.all(level).stream().mapToDouble(AirSession::raw).sum();
    }

    AirClock clock() {
        return AirClockData.clock(level);
    }

    /** Lets time pass for the smoke. Every loaded chunk has one turn in each minute, each time in another order. */
    void minutes(int count) {
        List<LevelChunk> chunks = new ArrayList<>(LoadedChunks.all(level));
        for (int i = 0; i < count; i++) {
            Collections.shuffle(chunks, random);
            pass(MINUTE);
            for (LevelChunk each : chunks) {
                AirRules.INSTANCE.turn(level, each, true);
            }
        }
    }

    /** Only the clock, as for chunks that are not loaded. */
    void pass(int ticks) {
        AirClockData.of(level.getDataStorage()).advance(ticks, level.isRaining());
    }

    void setRain(boolean raining) {
        level.setWeatherParameters(raining ? 0 : 1_000_000, raining ? 1_000_000 : 0, raining, false);
        level.setRainLevel(raining ? 1 : 0);
    }

    /** Rain that is old enough to be acid. */
    void acidRain() {
        setRain(true);
        step(1);
        pass(AcidRain.WARNING);
    }

    /** Everything that happens at the end of this many ticks of the server. */
    void step(int ticks) {
        for (int i = 0; i < ticks; i++) {
            EventHooks.fireServerTickPost(() -> true, server);
        }
    }

    float temperature(BlockPos pos) {
        return ClimateApi.get().dayTemperature(level, pos);
    }

    CompoundTag saved(LevelChunk of) {
        CompoundTag all = of.writeAttachmentsToNBT(level.registryAccess());
        return all == null ? new CompoundTag() : all.getCompound(DunstMod.ID + ":" + ChunkAir.NAME);
    }

    // Players

    /** Always with the same names, because NeoForge keeps a list of all it has seen. */
    ServerPlayer join(BlockPos pos) {
        return join(pos, false);
    }

    /** @param automatic a machine that acts as a player, but with a connection, so that it could get messages */
    ServerPlayer join(BlockPos pos, boolean automatic) {
        return join("air-test-" + channels.size(), pos, automatic);
    }

    /** The same player with a new connection, after leaving. */
    ServerPlayer rejoin(ServerPlayer player) {
        return join(player.getGameProfile().getName(), at(8, 0, 8), false);
    }

    private ServerPlayer join(String name, BlockPos pos, boolean automatic) {
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        restore.push(() -> remove(profile.getId()));
        Connection network = new Connection(PacketFlow.SERVERBOUND);
        channels.put(profile.getId(), new EmbeddedChannel(network));
        NetworkRegistry.configureMockConnection(network);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation()) {
            @Override
            public boolean isFakePlayer() {
                return automatic;
            }
        };
        server.getPlayerList().placeNewPlayer(network, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        move(player, pos);
        return player;
    }

    void move(ServerPlayer player, BlockPos pos) {
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    /** What Dunst has sent since the last call. */
    List<CustomPacketPayload> sent(ServerPlayer player) {
        EmbeddedChannel channel = channels.get(player.getUUID());
        List<CustomPacketPayload> result = new ArrayList<>();
        for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
            if (message instanceof ClientboundCustomPayloadPacket packet
                    && packet.payload().type().id().getNamespace().equals(DunstMod.ID)) {
                result.add(packet.payload());
            }
        }
        return result;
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

    void command(String command) {
        server.getCommands()
                .performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    /** The answers to a command that somebody runs at a position. */
    List<Component> ask(BlockPos pos, int permission, String command) {
        List<Component> answers = new ArrayList<>();
        CommandSource chat = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                answers.add(message);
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
                .performPrefixedCommand(
                        server.createCommandSourceStack()
                                .withLevel(level)
                                .withPermission(permission)
                                .withSource(chat)
                                .withPosition(Vec3.atBottomCenterOf(pos)),
                        command);
        return answers;
    }

    /** The key of a text without its beginning, and its arguments, with those of texts inside. */
    static String shorten(Component text, String prefix) {
        if (!(text.getContents() instanceof TranslatableContents contents)) {
            return text.getString();
        }
        List<Object> arguments = new ArrayList<>();
        for (Object argument : contents.getArgs()) {
            arguments.add(argument instanceof Component inner ? shorten(inner, "air.raureif_dunst.") : argument);
        }
        String key = contents.getKey();
        if (key.startsWith("number.")) {
            return text.getString();
        }
        return (key.startsWith(prefix) ? key.substring(prefix.length()) : key)
                + (arguments.isEmpty() ? "" : arguments.toString());
    }

    /** What the command for everybody says. */
    List<String> report(BlockPos pos) {
        return ask(pos, 0, "raureif air").stream()
                .map(line -> shorten(line, "commands.raureif_dunst.air."))
                .toList();
    }

    @Override
    public void close() {
        RuntimeException first = null;
        while (!restore.isEmpty()) {
            try {
                restore.pop().run();
            } catch (RuntimeException e) {
                first = first == null ? e : first; // the rest must be undone all the same
            }
        }
        if (first != null) {
            throw first;
        }
    }
}
