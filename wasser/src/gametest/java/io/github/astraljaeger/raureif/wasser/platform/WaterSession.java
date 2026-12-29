package io.github.astraljaeger.raureif.wasser.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wasser.domain.WaterClock;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Water for tests that run within one tick of the server, on a floor of stone high above the ground: default settings, plains,
 * clear weather, a full reserve and a new clock. Players were in all chunks for a long time. {@link #flow} lets the water move
 * as the game does. On close, also after a failure, it undoes all changes.
 */
final class WaterSession implements AutoCloseable {
    static final long MINUTE = 1_200;
    static final long DAY = 24_000;
    static final BlockState WATER = Blocks.WATER.defaultBlockState();
    static final BlockState STONE = Blocks.STONE.defaultBlockState();
    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** Nothing around it is updated. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final int DEEPEST = -4;
    private static final int HIGHEST = 4;

    final GameTestHelper helper;
    final MinecraftServer server;
    final ServerLevel level;
    final ChunkPos chunk;

    private final Deque<Runnable> restore = new ArrayDeque<>();
    private final Map<UUID, EmbeddedChannel> channels = new HashMap<>();
    private final int bottom;

    WaterSession(GameTestHelper helper) {
        this(helper, 150);
    }

    /** @param bottom height of the lowest block above the floor */
    WaterSession(GameTestHelper helper, int bottom) {
        this.helper = helper;
        this.bottom = bottom;
        level = helper.getLevel();
        server = level.getServer();
        chunk = new ChunkPos(helper.absolutePos(BlockPos.ZERO));
        TestChunks.loadAround(helper, 2);
        // Water flows, so more can be left than what a test has placed. From the edge of the area, it goes one block further.
        Map<BlockPos, BlockState> before = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(at(-4, DEEPEST - 1, -4), at(19, HIGHEST + 1, 19))) {
            before.put(pos.immutable(), level.getBlockState(pos));
        }
        restore.push(() -> before.forEach((pos, state) -> level.setBlock(pos, state, FLAGS)));

        restore.push(() -> level.getEntitiesOfClass(ItemEntity.class, new AABB(at(8, 0, 8)).inflate(60, 300, 60))
                .forEach(ItemEntity::discard));
        DimensionDataStorage storage = level.getDataStorage();
        WaterClockData clock = WaterClockData.of(storage);
        restore.push(() -> storage.set(WaterClockData.FILE, clock));
        newClock();
        Droughts.INSTANCE.forgetRain();
        restore.push(Droughts.INSTANCE::forgetRain);
        restore.push(this::forgetSizes);
        forgetSizes();
        ChunkPos.rangeClosed(chunk, 1).forEach(pos -> {
            LevelChunk near = level.getChunk(pos.x, pos.z);
            long inhabited = near.getInhabitedTime();
            restore.push(() -> {
                near.setInhabitedTime(inhabited);
                near.removeData(ChunkWater.TYPE);
            });
            near.setInhabitedTime(1_000_000);
            near.removeData(ChunkWater.TYPE);
        });
        restore.push(KernCalendar.rememberDay(level));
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
        restore.push(() -> {
            TestConditions.reset();
            WaterRules.setCounting(true);
            WaterRules.setFlowingFluids(false);
        });
        override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
        override(KernCalendar.setting("calendar.pauseWhenEmpty"), false);
        useDefaults();
        rule(GameRules.RULE_WEATHER_CYCLE, true);
        rule(GameRules.RULE_WATER_SOURCE_CONVERSION, true);
        restore.push(() -> level.getFluidTicks().clearArea(area()));
        setBiome(Biomes.PLAINS);
        fill(at(-2, -1, -2), at(17, -1, 17), STONE);
        fill(at(-2, 0, -2), at(17, HIGHEST, 17), AIR);
        setRain(false);
        command("raureif season set spring 1");
    }

    private void useDefaults() {
        reset(WasserConfig.LIMITED);
        reset(WasserConfig.RESERVE);
        reset(WasserConfig.REFILL);
        reset(WasserConfig.RAIN_REFILL);
        reset(WasserConfig.LARGE_FROM);
        reset(WasserConfig.SMALLEST_POOL);
        reset(WasserConfig.DROUGHT);
        reset(WasserConfig.DRY_DAYS);
        reset(WasserConfig.HEAT);
        // Not the heatwave of Wetter, which can come at any time in the run with all mods.
        WasserConfig.HEAT.set(List.of(TestConditions.HEAT.toString()));
        reset(WasserConfig.DROUGHT_STOPS_SOURCES);
        reset(WasserConfig.MESSAGES);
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

    BlockPos at(int x, int y, int z) {
        return chunk.getBlockAt(0, bottom + y, 0).offset(x, 0, z);
    }

    private BoundingBox area() {
        return BoundingBox.fromCorners(at(-3, DEEPEST, -3), at(18, HIGHEST, 18));
    }

    LevelChunk chunkAt(BlockPos pos) {
        return level.getChunkAt(pos);
    }

    // Blocks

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

    /** Water in a basin of stone, with its surface one block below the ground. The floor of the session is replaced. */
    void pool(BlockPos from, BlockPos to) {
        fill(from.offset(-1, -1, -1), new BlockPos(to.getX() + 1, to.getY(), to.getZ() + 1), STONE);
        fill(from, to, WATER);
    }

    /** As a player, a command or another mod does it, with updates for the blocks around. */
    void build(BlockPos pos, BlockState state) {
        level.setBlockAndUpdate(pos, state);
    }

    /** What a bucket does to a block. */
    void take(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        ItemStack bucket = ((BucketPickup) state.getBlock()).pickupBlock(null, level, pos, state);
        helper.assertFalse(bucket.isEmpty(), "there must be water to take at " + pos + ": " + state);
    }

    boolean isSource(BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        return fluid.isSource() && fluid.is(Fluids.WATER);
    }

    int sources(BlockPos from, BlockPos to) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            count += isSource(pos) ? 1 : 0;
        }
        return count;
    }

    /** All water moves until nothing changes any more, or for a number of rounds. */
    void flow() {
        flow(300);
    }

    void flow(int rounds) {
        for (int round = 0; round < rounds; round++) {
            LakeSizes.resetBudget();
            Map<BlockPos, Fluid> ready = new LinkedHashMap<>();
            for (BlockPos pos : BlockPos.betweenClosed(at(-3, DEEPEST, -3), at(18, HIGHEST, 18))) {
                for (Fluid fluid : List.of(Fluids.WATER, Fluids.FLOWING_WATER, Fluids.LAVA, Fluids.FLOWING_LAVA)) {
                    if (level.getFluidTicks().hasScheduledTick(pos, fluid)) {
                        ready.put(pos.immutable(), fluid);
                    }
                }
            }
            if (ready.isEmpty()) {
                return;
            }
            level.getFluidTicks().clearArea(area());
            ready.forEach((pos, fluid) -> {
                FluidState state = level.getFluidState(pos);
                if (state.is(fluid)) {
                    state.tick(level, pos);
                }
            });
        }
    }

    void setBiome(ResourceKey<Biome> biome) {
        ResourceKey<Biome> before = level.getBiome(at(8, 0, 8)).unwrapKey().orElseThrow();
        restore.push(() -> fillBiome(before));
        fillBiome(biome);
        helper.assertTrue(level.getBiome(at(8, 0, 8)).is(biome), "biome must be " + biome.location());
    }

    /** Also at sea level, which decides what a chunk has. */
    private void fillBiome(ResourceKey<Biome> biome) {
        for (int y : new int[] {bottom, 64}) {
            BlockPos corner = chunk.getBlockAt(0, y, 0);
            FillBiomeCommand.fill(
                            level,
                            corner.offset(-16, -6, -16),
                            corner.offset(31, 5, 31),
                            level.registryAccess()
                                    .registryOrThrow(Registries.BIOME)
                                    .getHolderOrThrow(biome))
                    .orThrow();
        }
    }

    // Reserve and time

    void forgetSizes() {
        LakeSizes.resetBudget();
        level.removeData(LakeSizes.TYPE);
    }

    void newClock() {
        DimensionDataStorage storage = level.getDataStorage();
        storage.set(WaterClockData.FILE, WaterClockData.fresh());
    }

    WaterClock clock() {
        return WaterRules.clock(level);
    }

    double left() {
        return WaterRules.left(level, level.getChunk(chunk.x, chunk.z));
    }

    /** Sources that the chunk of the test has used, also those that it still owes. */
    double used() {
        left();
        ChunkWater water = level.getChunk(chunk.x, chunk.z).getExistingDataOrNull(ChunkWater.TYPE);
        return water == null ? 0 : water.reserve.used();
    }

    /** As if this many sources had formed in the chunk of the test. */
    void use(int sources) {
        use(level.getChunk(chunk.x, chunk.z), sources);
    }

    void use(LevelChunk where, int sources) {
        for (int i = 0; i < sources; i++) {
            WaterRules.pay(level, where);
        }
    }

    /** Lets time pass for the water alone, and wakes what waits. */
    void pass(long ticks, boolean raining) {
        long now = clock().save().last();
        clock().advance(now < 0 ? 0 : now, Long.MAX_VALUE, weather(raining), () -> true);
        now = clock().save().last();
        clock().advance(now + ticks, Long.MAX_VALUE, weather(raining), () -> true);
        WaitingWater.of(level).wake(level);
        flow();
    }

    private static WaterClock.Weather weather(boolean raining) {
        return new WaterClock.Weather(raining, false, false, true, Long.MAX_VALUE, false);
    }

    void setRain(boolean raining) {
        level.setWeatherParameters(raining ? 0 : 1_000_000, raining ? 1_000_000 : 0, raining, false);
        level.setRainLevel(raining ? 1 : 0);
    }

    /** Everything that happens at the end of this many ticks of the server. */
    void step(int ticks) {
        for (int i = 0; i < ticks; i++) {
            EventHooks.fireServerTickPost(() -> true, server);
        }
    }

    boolean isDrought() {
        helper.assertValueEqual(
                ClimateApi.get().conditions(level).contains(Droughts.ID),
                Droughts.INSTANCE.isDrought(level),
                "Kern knows of the drought");
        return Droughts.INSTANCE.isDrought(level);
    }

    CompoundTag saved(LevelChunk of) {
        CompoundTag all = of.writeAttachmentsToNBT(level.registryAccess());
        return all == null ? new CompoundTag() : all.getCompound(WasserMod.ID + ":" + ChunkWater.NAME);
    }

    // Players

    /** Always with the same names, because NeoForge keeps a list of all it has seen. */
    ServerPlayer join(BlockPos pos) {
        return join(pos, false);
    }

    /** @param automatic a machine that acts as a player, but with a connection, so that it could get messages */
    ServerPlayer join(BlockPos pos, boolean automatic) {
        String name = "water-test-" + channels.size();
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
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return player;
    }

    /** Looks straight at the middle of a block and uses an item, as the game does for a real player. */
    ItemStack use(ServerPlayer player, ItemStack item, BlockPos target) {
        player.lookAt(
                EntityAnchorArgument.Anchor.EYES,
                Vec3.atCenterOf(target).add(0, 0.3, 0));
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        player.gameMode.useItem(player, level, item, InteractionHand.MAIN_HAND);
        return player.getItemInHand(InteractionHand.MAIN_HAND);
    }

    /** What Wasser has sent since the last call. */
    List<CustomPacketPayload> sent(ServerPlayer player) {
        EmbeddedChannel channel = channels.get(player.getUUID());
        List<CustomPacketPayload> result = new ArrayList<>();
        for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
            if (message instanceof ClientboundCustomPayloadPacket packet
                    && packet.payload().type().id().getNamespace().equals(WasserMod.ID)) {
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
    List<Component> ask(BlockPos pos, String command) {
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
                                .withPermission(0)
                                .withSource(chat)
                                .withPosition(Vec3.atBottomCenterOf(pos)),
                        command);
        return answers;
    }

    @Override
    public void close() {
        while (!restore.isEmpty()) {
            restore.pop().run();
        }
    }
}
