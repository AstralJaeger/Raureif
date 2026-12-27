package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.kern.application.CalendarService;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Reads what the server sends to a player without a real client. Each test runs within one tick and fires the end of
 * further server ticks itself, so it does not affect the calendar or the player count of other tests.
 */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class CalendarSyncGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "calendar_sync";
    private static final int LENGTH = 12;

    private CalendarSyncGameTests() {}

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dateIsSentOnceOnJoin(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setSeason("spring 3");
            session.tick();
            session.join();
            session.assertReceived("on join", Season.SPRING, 3, LENGTH);
            session.tick(100);
            session.assertNothingReceived("in the ticks after joining");
        }
        try (Session session = new Session(helper)) {
            session.setSeason("fall 7");
            // No tick in between, so this change was not sent to anyone yet.
            session.join();
            session.tick();
            session.assertReceived("on join right after a change", Season.FALL, 7, LENGTH);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void onlyChangesAreSent(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setSeason("spring 1");
            session.join();
            session.receive();

            session.setSeason("winter 5");
            session.tick();
            session.assertReceived("after the command", Season.WINTER, 5, LENGTH);
            session.setSeason("winter 5");
            session.setSeason("winter 99"); // rejected
            session.tick();
            session.assertNothingReceived("after commands that change nothing");

            session.skipToEndOfDay(2);
            session.tick();
            session.assertNothingReceived("in the last tick of a day");
            session.tick();
            session.assertReceived("on a new day", Season.WINTER, 6, LENGTH);

            // 41 days have passed. With 10 days per season, that is day 2 of the second spring.
            KernConfig.SEASON_LENGTH.set(10);
            session.tick();
            session.assertReceived("after a new season length", Season.SPRING, 2, 10);
            session.tick(100);
            session.assertNothingReceived("afterwards");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void changesAreSentWhileFrozen(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setSeason("summer 2");
            session.join();
            session.receive();
            session.skipToEndOfDay(1);
            session.freeze(true);
            session.tick(100);
            session.assertNothingReceived("while frozen");
            session.setSeason("summer 9");
            session.tick();
            session.assertReceived("after the command while frozen", Season.SUMMER, 9, LENGTH);
            KernConfig.SEASON_LENGTH.set(30);
            session.tick();
            session.assertReceived("after a new season length while frozen", Season.SPRING, 21, 30);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void respawnAndDimensionChangeSendNothing(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setSeason("fall 4");
            session.join();
            session.receive();
            session.respawn();
            session.tick();
            session.assertNothingReceived("on respawn");
            session.changeDimension(Level.NETHER);
            session.changeDimension(Level.OVERWORLD);
            session.tick();
            session.assertNothingReceived("on dimension change");
        }
        helper.succeed();
    }

    /** Tests and bots of other mods can add players that have no channel for the date. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void playerWithoutChannelIsSkipped(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setSeason("spring 1");
            session.tick(); // from here on, a player who joins is sent the date directly
            session.joinWithoutChannel();
            session.join();
            session.receive();
            session.setSeason("summer 1");
            session.tick();
            session.assertReceived("to the other player", Season.SUMMER, 1, LENGTH);
        }
        helper.succeed();
    }

    /** Each start of a world has its own storage, as when a player opens one world after the other. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void lastSentDateBelongsToTheRunningWorld(GameTestHelper helper) {
        for (String world : List.of("first world", "second world", "first world again")) {
            CalendarData data = CalendarData.of(emptyStorage(helper.getLevel()));
            helper.assertTrue(data.markSent(LENGTH), world + ": the first date must be sent");
            helper.assertFalse(data.markSent(LENGTH), world + ": the same date must not be sent again");
        }
        MinecraftServer server = helper.getLevel().getServer();
        helper.assertTrue(CalendarData.of(server) == CalendarData.of(server), "a running server keeps its data");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void payloadSurvivesTheNetwork(GameTestHelper helper) {
        for (CalendarDate date : List.of(
                new CalendarDate(3, io.github.astraljaeger.raureif.kern.domain.Season.SUMMER, 5, 12),
                new CalendarDate(
                        5_000_000_000L, io.github.astraljaeger.raureif.kern.domain.Season.WINTER, 1000, 1000))) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            CalendarPayload.STREAM_CODEC.encode(buffer, new CalendarPayload(date));
            helper.assertValueEqual(CalendarPayload.STREAM_CODEC.decode(buffer).date(), date, "decoded date");
            helper.assertValueEqual(buffer.readableBytes(), 0, "bytes left");
        }
        helper.succeed();
    }

    /** The server must not hand out a date that belongs to a client. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void serverHasNoClientDate(GameTestHelper helper) {
        helper.assertTrue(ClimateApi.get().clientSeason() == null, "client date on a dedicated server");
        helper.succeed();
    }

    /** Reads from a folder that does not exist, and never saves. */
    private static DimensionDataStorage emptyStorage(ServerLevel level) {
        return new DimensionDataStorage(
                new File("raureif-no-such-folder"), level.getServer().getFixerUpper(), level.registryAccess());
    }

    /**
     * A player whose packets can be read. On close, also after a failure, it restores the calendar, the setting and
     * the freeze, and removes the players and their files.
     */
    private static final class Session implements AutoCloseable {
        // Always the same IDs, because NeoForge keeps a list of all names it has seen.
        private static final GameProfile PLAYER =
                new GameProfile(UUID.fromString("5e6bd2c2-7d0c-4f5e-9d52-3b0e6a1c9f47"), "calendar-test");
        private static final GameProfile WITHOUT_CHANNEL =
                new GameProfile(UUID.fromString("0c1f3a52-94b7-4a0e-8a43-6f2d7be5c810"), "calendar-test-2");

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final WorldCalendar calendar;
        private final int previousLength;
        private final CalendarDate previousDate;
        private final long previousTicks;
        private final boolean previouslyFrozen;
        private EmbeddedChannel channel;
        private ServerGamePacketListenerImpl connection;

        Session(GameTestHelper helper) {
            this.helper = helper;
            server = helper.getLevel().getServer();
            calendar = CalendarData.of(server).calendar();
            previousLength = KernConfig.SEASON_LENGTH.getAsInt();
            previousDate = calendar.date(previousLength);
            previousTicks = calendar.elapsedTicks();
            previouslyFrozen = server.tickRateManager().isFrozen();
            KernConfig.SEASON_LENGTH.set(LENGTH);
            // The world may be in a later year, and the command stays within the year.
            calendar.moveTo(new CalendarDate(1, io.github.astraljaeger.raureif.kern.domain.Season.SPRING, 1, LENGTH));
        }

        void join() {
            Connection network = new Connection(PacketFlow.SERVERBOUND);
            channel = new EmbeddedChannel(network);
            NetworkRegistry.configureMockConnection(network);
            connection = place(network, PLAYER);
        }

        void joinWithoutChannel() {
            Connection network = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(network);
            place(network, WITHOUT_CHANNEL);
        }

        private ServerGamePacketListenerImpl place(Connection network, GameProfile profile) {
            CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
            ServerPlayer player =
                    new ServerPlayer(server, helper.getLevel(), profile, cookie.clientInformation());
            server.getPlayerList().placeNewPlayer(network, player, cookie);
            return player.connection;
        }

        void respawn() {
            ServerPlayer before = connection.player;
            connection.player = server.getPlayerList().respawn(before, false, Entity.RemovalReason.KILLED);
            helper.assertTrue(connection.player != before, "respawn must create a new player");
        }

        void changeDimension(ResourceKey<Level> dimension) {
            ServerLevel level = server.getLevel(dimension);
            connection.player.changeDimension(new DimensionTransition(
                    level, new Vec3(0, 100, 0), Vec3.ZERO, 0f, 0f, DimensionTransition.DO_NOTHING));
            helper.assertTrue(connection.player.level() == level, "the player must be in " + dimension.location());
        }

        void setSeason(String arguments) {
            server.getCommands()
                    .performPrefixedCommand(server.createCommandSourceStack(), "raureif season set " + arguments);
        }

        /** Moves on until the given number of ticks is left before the next day. */
        void skipToEndOfDay(int ticksLeft) {
            while ((calendar.elapsedTicks() + ticksLeft) % WorldCalendar.TICKS_PER_DAY != 0) {
                calendar.advance();
            }
        }

        void freeze(boolean frozen) {
            server.tickRateManager().setFrozen(frozen);
            server.tickRateManager().tick(); // applies it
        }

        void tick() {
            EventHooks.fireServerTickPost(() -> true, server);
        }

        void tick(int count) {
            for (int i = 0; i < count; i++) {
                tick();
            }
        }

        /** The dates sent since the last call. */
        List<SeasonInfo> receive() {
            List<SeasonInfo> dates = new ArrayList<>();
            for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
                if (message instanceof ClientboundCustomPayloadPacket packet
                        && packet.payload() instanceof CalendarPayload payload) {
                    dates.add(CalendarService.toApi(payload.date()));
                }
            }
            return dates;
        }

        void assertReceived(String when, Season season, int day, int length) {
            List<SeasonInfo> dates = receive();
            helper.assertValueEqual(dates.size(), 1, "dates sent " + when);
            SeasonInfo date = dates.getFirst();
            helper.assertValueEqual(date.season(), season, "season " + when);
            helper.assertValueEqual(date.dayOfSeason(), day, "day " + when);
            helper.assertValueEqual(date.seasonLength(), length, "season length " + when);
            helper.assertValueEqual(date, ClimateApi.get().season(helper.getLevel()), "date " + when);
        }

        void assertNothingReceived(String when) {
            helper.assertValueEqual(receive(), List.of(), "dates sent " + when);
        }

        @Override
        public void close() {
            freeze(previouslyFrozen);
            KernConfig.SEASON_LENGTH.set(previousLength);
            calendar.moveTo(previousDate);
            while (calendar.elapsedTicks() < previousTicks) {
                calendar.advance();
            }
            remove(PLAYER.getId());
            remove(WITHOUT_CHANNEL.getId());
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
