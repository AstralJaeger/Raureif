package io.github.astraljaeger.raureif.zeit.platform;


import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.jetbrains.annotations.Nullable;

/**
 * A place for buildings, for tests that run within one tick of the server: a floor of stone high above the ground, default
 * settings, plains in summer, clear weather, and nothing protected. {@link #age} lets blocks age as fast as possible, and
 * {@link #step} lets time pass for the whole server. On close, also after a failure, it undoes all changes.
 */
final class AgingSession implements AutoCloseable {
    /** Not at the same time as other tests, which could build something close by. */
    static final String BATCH = "zeit";

    /** Nothing around it is updated. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final int BOTTOM = 150;

    final GameTestHelper helper;
    final MinecraftServer server;
    final ServerLevel level;
    final ChunkPos chunk;

    private final Deque<Runnable> restore = new ArrayDeque<>();
    private final Map<UUID, EmbeddedChannel> channels = new HashMap<>();
    private boolean movesTicks;

    AgingSession(GameTestHelper helper) {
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
        restore.push(this::forgetHoneycombs);
        forgetHoneycombs();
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
        restore.push(() -> {
            TestMachine.reset();
            AgingRules.setOtherMod(false);
            Shown.INSTANCE.forget();
        });
        Shown.INSTANCE.forget();
        long time = level.getDayTime();
        restore.push(() -> KernCalendar.setDayTime(level, time));
        KernCalendar.setDayTime(level, 6_000);
        override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
        override(KernCalendar.setting("calendar.pauseWhenEmpty"), false);
        override(KernCalendar.setting("climate.altitudeCooling"), false);
        resetAll(ZeitConfig.SPEC.getValues());
        override(ZeitConfig.ACID_RAIN, List.of(TestMachine.ACID_RAIN.toString()));
        setBiome(Biomes.PLAINS);
        fill(at(-16, -1, -16), at(31, -1, 31), Blocks.STONE.defaultBlockState());
        setRain(false);
        command("raureif season set summer 19");
        step(1); // so that Kern knows the weather
    }

    private void forgetHoneycombs() {
        loadedAround().forEach(loaded -> loaded.removeData(Honeycombs.TYPE));
    }

    /** All chunks that this or an earlier test can have built in. */
    List<LevelChunk> loadedAround() {
        return ChunkPos.rangeClosed(chunk, 32)
                .map(pos -> level.getChunkSource().getChunkNow(pos.x, pos.z))
                .filter(Objects::nonNull)
                .toList();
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

    // Aging

    LevelChunk chunk() {
        return level.getChunk(chunk.x, chunk.z);
    }

    @Nullable
    AgingRules.Plan plan(BlockPos pos) {
        AgingBlocks.Forms forms = AgingBlocks.forms(level.getBlockState(pos).getBlock());
        return forms == null ? null : AgingRules.INSTANCE.plan(level, pos, forms);
    }

    /** Gives every block between two corners many turns, as fast as the settings allow. */
    void age(BlockPos from, BlockPos to, int turns) {
        for (int i = 0; i < turns; i++) {
            for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                BlockState state = level.getBlockState(pos);
                AgingBlocks.Forms forms = AgingBlocks.forms(state.getBlock());
                if (forms != null) {
                    AgingRules.INSTANCE.turn(level, pos.immutable(), state, forms);
                }
            }
        }
    }

    /** As much and as fast as possible. */
    void hurry() {
        override(ZeitConfig.SPEED, 100.0);
        override(ZeitConfig.AMOUNT, 4.0);
    }

    /** A block that will age, in the middle of a place where only it stands. The place depends on the seed of the world. */
    BlockPos chosen(BlockState state, AgingKind kind) {
        return place(state, "becomes " + kind, pos -> {
            AgingRules.Plan plan = plan(pos);
            return plan != null && plan.kind() == kind;
        });
    }

    /** The same for a block that will stay as it is for ever. */
    BlockPos ignored(BlockState state) {
        return place(state, "stays", pos -> AgingBlocks.origin(state.getBlock()) != null
                ? AgingRules.INSTANCE.renewed(level, pos, state) == null
                : plan(pos) == null);
    }

    /** Never above or below another block, because a player who looks down would only see the upper one. */
    private BlockPos place(BlockState state, String fate, Predicate<BlockPos> hasFate) {
        int ground = at(0, 0, 0).getY();
        for (int i = 0; i < 1_152; i++) {
            BlockPos pos = at(2 + i % 12, 1 + i / 144, 2 + i / 12 % 12);
            if (level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) > ground) {
                continue;
            }
            BlockState before = level.getBlockState(pos);
            level.setBlock(pos, state, FLAGS);
            boolean isRight = hasFate.test(pos);
            level.setBlock(pos, before, FLAGS);
            if (isRight) {
                set(pos, state);
                return pos;
            }
        }
        throw new IllegalStateException("no place where " + state + " " + fate);
    }

    void setRain(boolean raining) {
        level.setWeatherParameters(raining ? 0 : 1_000_000, raining ? 1_000_000 : 0, raining, false);
        level.setRainLevel(raining ? 1 : 0);
    }

    /** The number of the current tick, which goes on from there. */
    void setTick(int tick) {
        int before = server.getTickCount();
        ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, server, tick, "tickCount");
        if (!movesTicks) {
            movesTicks = true;
            restore.push(() -> ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, server, before, "tickCount"));
        }
    }

    /** Everything that happens at the end of this many ticks of the server. */
    void step(int ticks) {
        for (int i = 0; i < ticks; i++) {
            EventHooks.fireServerTickPost(() -> true, server);
        }
    }

    CompoundTag saved(LevelChunk of) {
        CompoundTag all = of.writeAttachmentsToNBT(level.registryAccess());
        return all == null ? new CompoundTag() : all.getCompound(ZeitMod.ID + ":" + Honeycombs.NAME);
    }

    // Axes and honeycomb

    /** What the server does when a player right-clicks a block with what is in the main hand. */
    InteractionResult click(ServerPlayer player, BlockPos pos) {
        return click(player, pos, InteractionHand.MAIN_HAND);
    }

    InteractionResult click(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        return player.gameMode.useItemOn(
                player,
                level,
                player.getItemInHand(hand),
                hand,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
    }

    // Players

    /** Always with the same names, because NeoForge keeps a list of all it has seen. */
    ServerPlayer join(BlockPos pos) {
        return join(pos, false);
    }

    /** @param automatic a machine that acts as a player, but with a connection, so that it could get messages */
    ServerPlayer join(BlockPos pos, boolean automatic) {
        return join("aging-test-" + channels.size(), pos, automatic);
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

    /** What the server has sent since the last call. */
    <T> List<T> sent(ServerPlayer player, Class<T> type) {
        EmbeddedChannel channel = channels.get(player.getUUID());
        List<T> result = new ArrayList<>();
        for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
            if (type.isInstance(message)) {
                result.add(type.cast(message));
            } else if (message instanceof ClientboundBundlePacket bundle) {
                bundle.subPackets().forEach(packet -> {
                    if (type.isInstance(packet)) {
                        result.add(type.cast(packet));
                    }
                });
            }
        }
        return result;
    }

    /** The keys of the texts above the hotbar since the last call. */
    List<String> told(ServerPlayer player) {
        return sent(player, ClientboundSystemChatPacket.class).stream()
                .filter(ClientboundSystemChatPacket::overlay)
                .map(packet -> shorten(packet.content(), "message.raureif_zeit."))
                .toList();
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

    /** The answers to a command that a player gives, with a permission. */
    List<String> ask(ServerPlayer player, int permission, String command) {
        List<String> answers = new ArrayList<>();
        CommandSource chat = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                answers.add(shorten(message, "commands.raureif_zeit.aging."));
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
                .performPrefixedCommand(player.createCommandSourceStack().withPermission(permission).withSource(chat), command);
        return answers;
    }

    /** Lets a player look at the middle of a block. */
    void look(ServerPlayer player, BlockPos at) {
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(at));
    }

    /** The key of a text without its beginning, and its arguments, with those of texts inside. */
    static String shorten(Component text, String prefix) {
        if (!(text.getContents() instanceof TranslatableContents contents)) {
            return text.getString();
        }
        List<Object> arguments = new ArrayList<>();
        for (Object argument : contents.getArgs()) {
            arguments.add(argument instanceof Component inner ? shorten(inner, "") : argument);
        }
        String key = contents.getKey();
        return (key.startsWith(prefix) ? key.substring(prefix.length()) : key)
                + (arguments.isEmpty() ? "" : arguments.toString());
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
