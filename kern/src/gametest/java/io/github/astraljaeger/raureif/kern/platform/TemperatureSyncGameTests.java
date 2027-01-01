package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.kern.api.ClimateModifier;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.Season;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * What the server tells players about the temperature, and what a client makes of it. The test server has no client, so
 * the tests hand the messages to the same class that a client uses. Each test runs within one tick.
 */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class TemperatureSyncGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "temperature_sync";
    private static final int DAY = WorldCalendar.TICKS_PER_DAY;

    private TemperatureSyncGameTests() {}

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void sentOnJoinAndThenOnlyWhenItChanges(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Player player = session.join(true);
            session.tick(1);
            session.assertOffsets(player, "after joining", 0f);
            session.tick(1_000);
            session.assertOffsets(player, "in 50 seconds without a change");
            session.level.setDayTime(13_000);
            session.tick(TemperatureSync.INTERVAL);
            session.assertOffsets(player, "within a second of nightfall", -6f);
            session.level.setDayTime(23_000);
            session.tick(TemperatureSync.INTERVAL);
            session.assertOffsets(player, "in the morning", 0f);
            // Whoever joins later gets it at once, and nobody else.
            Player second = session.join(true);
            session.tick(1);
            session.assertOffsets(second, "after joining", 0f);
            session.assertOffsets(player, "when another player joins");
            // Too small to notice, and then just enough.
            session.startCondition((level, pos) -> 0.24f);
            session.tick(TemperatureSync.INTERVAL);
            session.assertOffsets(player, "after a tiny change");
            session.startCondition((level, pos) -> 0.26f);
            session.tick(TemperatureSync.INTERVAL);
            session.assertOffsets(player, "after a small change", 0.26f);
            KernConfig.ALTITUDE_COOLING.set(false);
            session.tick(TemperatureSync.INTERVAL);
            helper.assertValueEqual(player.receive().size(), 1, "messages after a changed setting");
        }
        helper.succeed();
    }

    /** At the start of spring, when the temperature changes fastest. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aWholeDayTakesAFewMessages(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            KernConfig.SEASON_LENGTH.set(36);
            session.calendar.moveTo(new CalendarDate(1, Season.SPRING, 19, 36));
            Player player = session.join(true);
            session.tick(1);
            player.receive();
            session.freeze(false); // the calendar runs while a player is online
            for (int time = 0; time < DAY; time++) {
                session.level.setDayTime(time);
                session.tick(1);
            }
            int messages = player.receive().size();
            helper.assertTrue(messages >= 3 && messages <= 5, "messages in a day: " + messages);
        }
        helper.succeed();
    }

    /** The client must know as much as the server, everywhere around the player. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void clientAgreesWithTheServer(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            ClimateApi climate = ClimateApi.get();
            for (boolean altitudeCooling : new boolean[] {true, false}) {
                KernConfig.ALTITUDE_COOLING.set(altitudeCooling);
                for (float condition : new float[] {0f, -8f}) {
                    session.startCondition((level, pos) -> condition);
                    for (Season season : Season.values()) {
                        session.calendar.moveTo(new CalendarDate(1, season, 4, Session.LENGTH));
                        for (int time : new int[] {6_000, 18_000}) {
                            session.level.setDayTime(time);
                            ClientClimate.clear();
                            ClientClimate.accept(TemperatureSync.measure(session.level, session.pos));
                            for (int y : new int[] {0, 80, 81, 150, 300}) {
                                BlockPos place = session.pos.offset(7, 0, -9).atY(y);
                                float server = climate.temperature(session.level, place);
                                float client = ClientClimate.temperature(session.level, place);
                                helper.assertTrue(
                                        Math.abs(server - client) < 1e-3f,
                                        "client " + client + ", server " + server + " in " + season + " at " + time
                                                + ", y " + y);
                            }
                        }
                    }
                }
            }
            // The average of the biome comes from the data map. Without it, clients would use vanilla's temperature.
            helper.assertTrue(BiomeClimate.DATA_MAP.networkCodec() != null, "the data map must be synced");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void travellersLearnAboutTheirNewDimensionAtOnce(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Player player = session.join(true);
            session.tick(1);
            player.receive();
            player.travel(Level.NETHER);
            session.tick(1);
            List<TemperaturePayload> nether = player.receive();
            helper.assertValueEqual(nether.size(), 1, "messages in the Nether");
            helper.assertTrue(nether.getFirst().dimension() == Level.NETHER, "the message must be for the Nether");
            session.tick(100);
            session.assertOffsets(player, "later in the Nether");
            player.travel(Level.OVERWORLD);
            session.tick(1);
            session.assertOffsets(player, "back in the Overworld", 0f);
            // Within one tick, the client still knows the right value for the Overworld.
            player.travel(Level.END);
            player.travel(Level.OVERWORLD);
            player.respawn();
            session.tick(TemperatureSync.INTERVAL);
            session.assertOffsets(player, "there and back within one tick, and after a respawn");
        }
        helper.succeed();
    }

    /** Conditions and modifiers can depend on the place, and count at the position of the player. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void farTeleportIsNoticedWithinASecond(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.startCondition((level, pos) -> pos.getX() > session.pos.getX() + 50 ? -10f : 0f);
            Player player = session.join(true);
            player.moveTo(session.pos);
            session.tick(TemperatureSync.INTERVAL);
            session.assertOffsets(player, "at first", 0f);
            player.moveTo(session.pos.east(100));
            session.tick(TemperatureSync.INTERVAL);
            session.assertOffsets(player, "after the teleport", -10f);
        }
        helper.succeed();
    }

    /** No longer than 10 seconds in all, and no easing where the player has never seen anything else. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void clientEasesOnlyWithinADimension(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            helper.assertTrue(TemperatureSync.INTERVAL + ClientClimate.EASING_TICKS <= 200, "at most 10 seconds");
            BlockPos pos = session.pos;
            ServerLevel nether = session.server.getLevel(Level.NETHER);
            helper.assertTrue(Float.isNaN(ClientClimate.temperature(session.level, pos)), "unknown before the first message");

            session.accept(Level.OVERWORLD, 5f);
            float warm = ClientClimate.temperature(session.level, pos);
            helper.assertFalse(Float.isNaN(warm), "known after the first message");
            helper.assertTrue(Float.isNaN(ClientClimate.temperature(nether, pos)), "not known for another dimension");

            session.accept(Level.OVERWORLD, -5f);
            helper.assertValueEqual(ClientClimate.temperature(session.level, pos), warm, "right after the change");
            for (int i = 0; i < ClientClimate.EASING_TICKS / 2; i++) {
                ClientClimate.tick();
            }
            session.assertClose(ClientClimate.temperature(session.level, pos), warm - 5f, "half way");
            for (int i = 0; i < ClientClimate.EASING_TICKS / 2; i++) {
                ClientClimate.tick();
            }
            session.assertClose(ClientClimate.temperature(session.level, pos), warm - 10f, "at the end");
            // What stays the same in a place, so without the change of the last seconds.
            float base = ClientClimate.baseTemperature(session.level, session.level.getBiome(pos), pos.getY());
            session.assertClose(base, warm - 5f, "without what changes");
            session.assertClose(ClientClimate.generalOffset(session.level), -6f, "without what is only here");
            helper.assertTrue(Float.isNaN(ClientClimate.generalOffset(nether)), "what another dimension adds");
            helper.assertTrue(
                    Float.isNaN(ClientClimate.baseTemperature(nether, nether.getBiome(pos), pos.getY())), "without another dimension");

            session.accept(Level.NETHER, 1f);
            helper.assertTrue(Float.isNaN(ClientClimate.temperature(session.level, pos)), "the old dimension is forgotten");
            session.accept(Level.OVERWORLD, 5f);
            helper.assertValueEqual(ClientClimate.temperature(session.level, pos), warm, "back, without easing");
            ClientClimate.clear();
            helper.assertTrue(Float.isNaN(ClientClimate.temperature(session.level, pos)), "after leaving the server");
            session.accept(Level.OVERWORLD, 3f);
            session.assertClose(ClientClimate.temperature(session.level, pos), warm - 2f, "on another server, no easing");
            // A server must not get an answer that belongs to a client.
            helper.assertTrue(Float.isNaN(ClimateApi.get().clientTemperature(session.level, pos)), "for a server");
        }
        helper.succeed();
    }

    /** Such as smoke, which is only in one place. A client must be able to leave it out for everything farther away. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void modifiersAreSentOnTheirOwn(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            TemperaturePayload before = TemperatureSync.measure(session.level, session.pos);
            session.setModifier((level, pos) -> pos.equals(session.pos) ? 8f : 0f);
            TemperaturePayload here = TemperatureSync.measure(session.level, session.pos);
            session.assertClose(here.local() - before.local(), 8f, "what the modifier adds");
            session.assertClose(here.offset() - here.local(), before.offset() - before.local(), "the rest");
            TemperaturePayload beside = TemperatureSync.measure(session.level, session.pos.east());
            session.assertClose(beside.local(), before.local(), "beside it");
        }
        helper.succeed();
    }

    /** A mistake of another mod must neither stop the server nor throw players out. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aModifierWithoutANumberIsLeftOut(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            for (float wrong : new float[] {Float.NaN, Float.POSITIVE_INFINITY}) {
                session.setModifier((level, pos) -> wrong);
                TemperaturePayload sent = TemperatureSync.measure(session.level, session.pos);
                helper.assertValueEqual(sent.offset(), 0f, "all with " + wrong);
                helper.assertValueEqual(sent.local(), 0f, "the modifier with " + wrong);
            }
        }
        helper.succeed();
    }

    /** Tests and bots of other mods can add players that have no channel. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void playerWithoutChannelIsSkipped(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Player without = session.join(false);
            Player player = session.join(true);
            session.tick(100);
            session.assertOffsets(without, "without a channel");
            session.assertOffsets(player, "to the other player", 0f);
        }
        helper.succeed();
    }

    /** From a hostile server. Such a number would stay on the screen after all later ones. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void onlyNumbersAreTemperatures(GameTestHelper helper) {
        for (float wrong : new float[] {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
            for (boolean isLocal : new boolean[] {false, true}) {
                FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
                buffer.writeResourceKey(Level.OVERWORLD);
                buffer.writeFloat(isLocal ? 1 : wrong);
                buffer.writeFloat(isLocal ? wrong : 1);
                buffer.writeBoolean(true);
                boolean isRejected = false;
                try {
                    TemperaturePayload.STREAM_CODEC.decode(buffer);
                } catch (IllegalArgumentException e) {
                    isRejected = true;
                }
                helper.assertTrue(isRejected, wrong + " was accepted");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void payloadSurvivesTheNetwork(GameTestHelper helper) {
        for (TemperaturePayload payload : List.of(
                new TemperaturePayload(Level.OVERWORLD, -12.25f, 1.5f, true),
                new TemperaturePayload(Level.NETHER, 0f, 0f, false))) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            TemperaturePayload.STREAM_CODEC.encode(buffer, payload);
            helper.assertTrue(buffer.readableBytes() < 34, "bytes: " + buffer.readableBytes());
            TemperaturePayload decoded = TemperaturePayload.STREAM_CODEC.decode(buffer);
            helper.assertValueEqual(decoded, payload, "decoded");
            // The client compares it without looking at the text.
            helper.assertTrue(decoded.dimension() == payload.dimension(), "the same key object");
            helper.assertValueEqual(buffer.readableBytes(), 0, "bytes left");
        }
        helper.succeed();
    }

    private interface Offset {
        float at(ServerLevel level, BlockPos pos);
    }

    private static final class Player {
        private final GameTestHelper helper;
        private final EmbeddedChannel channel;
        private final ServerGamePacketListenerImpl connection;

        Player(GameTestHelper helper, EmbeddedChannel channel, ServerGamePacketListenerImpl connection) {
            this.helper = helper;
            this.channel = channel;
            this.connection = connection;
        }

        List<TemperaturePayload> receive() {
            List<TemperaturePayload> received = new ArrayList<>();
            for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
                if (message instanceof ClientboundCustomPayloadPacket packet
                        && packet.payload() instanceof TemperaturePayload payload) {
                    received.add(payload);
                }
            }
            return received;
        }

        void travel(ResourceKey<Level> dimension) {
            ServerLevel level = connection.player.getServer().getLevel(dimension);
            connection.player.changeDimension(new DimensionTransition(
                    level, new Vec3(0, 100, 0), Vec3.ZERO, 0f, 0f, DimensionTransition.DO_NOTHING));
            helper.assertTrue(connection.player.level() == level, "must be in " + dimension.location());
        }

        void moveTo(BlockPos pos) {
            connection.player.setPos(Vec3.atBottomCenterOf(pos));
        }

        void respawn() {
            ServerPlayer before = connection.player;
            connection.player = before.getServer()
                    .getPlayerList()
                    .respawn(before, false, Entity.RemovalReason.KILLED);
            helper.assertTrue(connection.player != before, "respawn must create a new player");
        }
    }

    /**
     * The middle of spring at noon with 12 days per season, when every biome is at its yearly average, so all offsets
     * are 0. The calendar stands still. On close, also after a failure, it undoes everything and removes the players.
     */
    private static final class Session implements AutoCloseable {
        private static final int LENGTH = 12;

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerLevel level;
        private final BlockPos pos;
        private final WorldCalendar calendar;
        private final Deque<Runnable> restore = new ArrayDeque<>();
        private int joined;

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            pos = helper.absolutePos(BlockPos.ZERO);
            calendar = CalendarData.of(server).calendar();
            int length = KernConfig.SEASON_LENGTH.getAsInt();
            boolean altitude = KernConfig.ALTITUDE_COOLING.getAsBoolean();
            CalendarDate date = calendar.date(length);
            long ticks = calendar.elapsedTicks();
            long dayTime = level.getDayTime();
            boolean frozen = server.tickRateManager().isFrozen();
            restore.push(() -> {
                KernConfig.SEASON_LENGTH.set(length);
                KernConfig.ALTITUDE_COOLING.set(altitude);
                calendar.moveTo(date);
                while (calendar.elapsedTicks() < ticks) {
                    calendar.advance();
                }
                level.setDayTime(dayTime);
                freeze(frozen);
                TestConditions.COLD.reset();
                ClientClimate.clear();
                EventHooks.fireServerTickPost(() -> true, server); // ends the condition
            });
            KernConfig.SEASON_LENGTH.set(LENGTH);
            KernConfig.ALTITUDE_COOLING.set(true);
            calendar.moveTo(new CalendarDate(1, Season.SPRING, LENGTH / 2 + 1, LENGTH));
            level.setDayTime(6_000);
            freeze(true);
            ClientClimate.clear();
        }

        private void freeze(boolean frozen) {
            server.tickRateManager().setFrozen(frozen);
            server.tickRateManager().tick(); // applies it
        }

        /** Always the same names, because NeoForge keeps a list of all it has seen. */
        /** Until the end of the test. A registered one would stay for good. */
        void setModifier(ClimateModifier added) {
            ClimateApiImpl climate = (ClimateApiImpl) ClimateApi.get();
            ClimateModifier[] before = ObfuscationReflectionHelper.getPrivateValue(ClimateApiImpl.class, climate, "active");
            restore.push(() -> ObfuscationReflectionHelper.setPrivateValue(ClimateApiImpl.class, climate, before, "active"));
            ClimateModifier[] all = Arrays.copyOf(before, before.length + 1);
            all[before.length] = added;
            ObfuscationReflectionHelper.setPrivateValue(ClimateApiImpl.class, climate, all, "active");
        }

        Player join(boolean withChannel) {
            String name = "temperature-" + joined++;
            GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name);
            restore.push(() -> remove(profile.getId()));
            Connection network = new Connection(PacketFlow.SERVERBOUND);
            EmbeddedChannel channel = new EmbeddedChannel(network);
            if (withChannel) {
                NetworkRegistry.configureMockConnection(network);
            }
            CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
            ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation());
            server.getPlayerList().placeNewPlayer(network, player, cookie);
            return new Player(helper, channel, player.connection);
        }

        /** Active from the end of the next tick. */
        void startCondition(Offset offset) {
            TestConditions.COLD.behaviour = new ClimateCondition() {
                @Override
                public boolean isActive(ServerLevel level) {
                    return level.dimension() == Level.OVERWORLD;
                }

                @Override
                public float offset(ServerLevel level, BlockPos pos) {
                    return offset.at(level, pos);
                }
            };
            tick(1);
        }

        void tick(int count) {
            for (int i = 0; i < count; i++) {
                EventHooks.fireServerTickPost(() -> true, server);
            }
        }

        void accept(ResourceKey<Level> dimension, float offset) {
            // One degree of it is only so where the player stands.
            ClientClimate.accept(new TemperaturePayload(dimension, offset, 1f, true));
        }

        void assertOffsets(Player player, String when, Float... expected) {
            List<Float> offsets = player.receive().stream()
                    .map(payload -> Math.round(payload.offset() * 1_000) / 1_000f + 0f)
                    .toList();
            helper.assertValueEqual(offsets, List.of(expected), "offsets sent " + when);
        }

        void assertClose(float actual, float expected, String name) {
            helper.assertTrue(Math.abs(actual - expected) < 0.01f, name + ": " + actual + ", not " + expected);
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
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
    }
}
