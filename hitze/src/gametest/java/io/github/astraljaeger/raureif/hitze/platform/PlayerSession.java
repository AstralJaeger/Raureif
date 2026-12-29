package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModList;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Players with real connections, for tests that run within one tick of the server. All settings are the default ones and the
 * difficulty is Hard. On close, also after a failure, it undoes all changes and removes the players.
 */
final class PlayerSession implements AutoCloseable {
    /** Nothing around it is updated, so nothing flows, falls or breaks. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    final GameTestHelper helper;
    final MinecraftServer server;
    final ServerLevel level;

    private final ChunkPos chunk;
    private final Deque<Runnable> restore = new ArrayDeque<>();
    private final Map<UUID, EmbeddedChannel> channels = new HashMap<>();
    private final List<String> installed = OtherTemperatureMods.find(ModList.get()::isLoaded);

    PlayerSession(GameTestHelper helper) {
        this.helper = helper;
        level = helper.getLevel();
        server = level.getServer();
        chunk = new ChunkPos(helper.absolutePos(BlockPos.ZERO));
        Difficulty difficulty = level.getDifficulty();
        restore.push(() -> server.setDifficulty(difficulty, true));
        server.setDifficulty(Difficulty.HARD, true);
        restore.push(() -> {
            TestClimate.fix(null);
            setDanger(0);
        });
        restore.push(() -> OtherTemperatureMods.setInstalled(installed));
        installOtherMods();
        override(HitzeConfig.MODE, HitzeConfig.Mode.AUTO);
        override(HitzeConfig.RATE, 1.0);
        override(HitzeConfig.DAMAGE, true);
        // Only the tests about animals switch this on.
        override(HitzeConfig.ANIMALS, false);
        override(HitzeConfig.ANIMAL_SPEED, HitzeConfig.ANIMAL_SPEED.getDefault());
        TestClimate.fix(15f);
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

    /** As if these temperature mods were installed, and no others. */
    void installOtherMods(String... ids) {
        OtherTemperatureMods.setInstalled(List.of(ids));
    }

    /** As if another season mod were installed. This is not part of Kern's API, so it finds it by name. */
    void switchRaureifOff() {
        restore.push(() -> setOtherSeasonMods(List.of()));
        setOtherSeasonMods(List.of("sereneseasons"));
        helper.assertFalse(ClimateApi.get().isActive(), "Raureif must be off");
    }

    private static void setOtherSeasonMods(List<String> ids) {
        try {
            Method method = Class.forName("io.github.astraljaeger.raureif.kern.platform.OtherSeasonMods")
                    .getDeclaredMethod("setInstalled", List.class);
            method.setAccessible(true);
            method.invoke(null, ids);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Kern sees new conditions at the end of a tick. */
    void setDanger(float celsius) {
        TestClimate.setDanger(celsius);
        EventHooks.fireServerTickPost(() -> true, server);
    }

    /** In the chunk of the test, high above the ground and under the open sky. */
    BlockPos at(int x, int y, int z) {
        return chunk.getBlockAt(x, 150 + y, z);
    }

    /** The first minutes without exposure are over. */
    ServerPlayer join() {
        ServerPlayer player = joinForTheFirstTime(true);
        player.setData(ExposureData.TYPE, new PlayerExposure(0, 0));
        return player;
    }

    /** Always with the same names, because NeoForge keeps a list of all it has seen. */
    ServerPlayer joinForTheFirstTime(boolean hasHitze) {
        String name = "exposure-test-" + channels.size();
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        restore.push(() -> remove(profile.getId()));
        Connection network = new Connection(PacketFlow.SERVERBOUND);
        channels.put(profile.getId(), new EmbeddedChannel(network));
        if (hasHitze) {
            NetworkRegistry.configureMockConnection(network);
        }
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation());
        server.getPlayerList().placeNewPlayer(network, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        prepare(player);
        return player;
    }

    /**
     * Puts a new player into place, without the protection against all damage that the game gives for 3 seconds. A second
     * begins now. Otherwise the next step could come in any tick, depending on how many creatures there were before.
     */
    void prepare(ServerPlayer player) {
        player.tickCount = PlayerExposure.TICKS_PER_STEP - player.getId() % PlayerExposure.TICKS_PER_STEP;
        BlockPos pos = at(8, 0, 8);
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, player, 0, "spawnInvulnerableTime");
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

    ServerPlayer respawn(ServerPlayer player, boolean fromTheEnd) {
        ServerPlayer next = server.getPlayerList()
                .respawn(
                        player,
                        fromTheEnd,
                        fromTheEnd ? Entity.RemovalReason.CHANGED_DIMENSION : Entity.RemovalReason.KILLED);
        next.connection.player = next;
        prepare(next);
        return next;
    }

    /** As if it had taken its time to get there. */
    void expose(ServerPlayer player, float value) {
        player.setData(ExposureData.TYPE, new PlayerExposure(value, 0));
    }

    /** Only what Hitze needs of the ticks of a player, and the time that passes after losing health. */
    void ticks(ServerPlayer player, int count) {
        for (int i = 0; i < count; i++) {
            if (player.invulnerableTime > 0) {
                player.invulnerableTime--;
            }
            player.tickCount++;
            EventHooks.firePlayerTickPost(player);
        }
    }

    void seconds(ServerPlayer player, int count) {
        ticks(player, 20 * count);
    }

    void set(BlockPos pos, BlockState state) {
        BlockState previous = level.getBlockState(pos);
        restore.push(() -> level.setBlock(pos, previous, FLAGS));
        level.setBlock(pos, state, FLAGS);
    }

    void removeItems() {
        level.getEntitiesOfClass(ItemEntity.class, new AABB(at(8, 0, 8)).inflate(40, 200, 40)).forEach(Entity::discard);
    }

    void assertExposure(ServerPlayer player, float expected, String when) {
        float actual = ExposureApi.get().exposure(player);
        helper.assertTrue(
                Math.abs(actual - expected) < 0.01, "exposure " + when + ": " + actual + ", not " + expected);
    }

    void assertStage(ServerPlayer player, ExposureStage expected, String when) {
        helper.assertValueEqual(ExposureApi.get().stage(player), expected, "stage " + when);
    }

    /** Value and direction of everything about the exposure that was sent since the last call. */
    List<String> sent(ServerPlayer player) {
        List<String> result = new ArrayList<>();
        for (Object message : packets(player)) {
            if (message instanceof ClientboundCustomPayloadPacket packet
                    && packet.payload() instanceof ExposurePayload payload) {
                result.add(payload.value() + (payload.trend() > 0 ? " worse" : payload.trend() < 0 ? " better" : ""));
            }
        }
        return result;
    }

    /**
     * What was sent since the last call about the temperatures that a player can stand. "none" if they do not matter to the
     * player, and "off" if they do not matter to anybody.
     */
    List<String> sentComfort(ServerPlayer player) {
        List<String> result = new ArrayList<>();
        for (Object message : packets(player)) {
            if (message instanceof ClientboundCustomPayloadPacket packet
                    && packet.payload() instanceof ComfortPayload payload) {
                result.add(
                        switch (payload.state()) {
                            case OFF -> "off";
                            case NOT_NOW -> "none";
                            case COUNTS -> payload.coldest() + " to " + payload.hottest();
                        });
            }
        }
        return result;
    }

    /** From head to feet. Without any, the player takes off everything. */
    void wear(ServerPlayer player, ItemStack... armour) {
        List<EquipmentSlot> slots =
                List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
        for (int i = 0; i < slots.size(); i++) {
            player.setItemSlot(slots.get(i), i < armour.length ? armour[i] : ItemStack.EMPTY);
        }
    }

    /** Everything that was sent since the last call. */
    List<Object> packets(ServerPlayer player) {
        EmbeddedChannel channel = channels.get(player.getUUID());
        List<Object> result = new ArrayList<>();
        for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
            result.add(message);
        }
        return result;
    }

    List<Component> run(ServerPlayer player, String command) {
        List<Component> answers = new ArrayList<>();
        CommandSource listener = new CommandSource() {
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
                        (player == null ? server.createCommandSourceStack() : player.createCommandSourceStack())
                                .withSource(listener),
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
