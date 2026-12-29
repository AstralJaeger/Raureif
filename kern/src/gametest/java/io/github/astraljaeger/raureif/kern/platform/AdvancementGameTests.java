package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.Season;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** The tab of Raureif and its seasons, which only need Kern. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class AdvancementGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "advancements";

    private AdvancementGameTests() {}

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void tabIsComplete(GameTestHelper helper) {
        TestAdvancements.assertShown(
                helper,
                KernMod.ID,
                Set.of("kern root", "kern spring", "kern summer", "kern fall", "kern winter"),
                Set.of());
        helper.succeed();
    }

    /** Being online is enough, in every dimension and game mode. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void seasonsCount(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.moveTo(Season.SUMMER, 6);
            ServerPlayer player = session.join();
            session.assertDone(player, "in the moment of joining");
            session.tick(player);
            session.assertDone(player, "after joining in the middle", "root", "summer");

            player.changeDimension(new DimensionTransition(
                    session.server.getLevel(Level.NETHER),
                    new Vec3(0, 100, 0),
                    Vec3.ZERO,
                    0f,
                    0f,
                    DimensionTransition.DO_NOTHING));
            player.setGameMode(GameType.SPECTATOR);
            session.command("raureif season set fall");
            session.tick(player);
            session.assertDone(player, "after a command", "root", "summer", "fall");

            // Without a command, at the end of the last day.
            session.moveTo(Season.FALL, Session.LENGTH);
            session.tick(player);
            for (int i = 1; i < WorldCalendar.TICKS_PER_DAY; i++) {
                session.calendar.advance();
            }
            session.assertDone(player, "on the last day", "root", "summer", "fall");
            session.tick(player);
            session.assertDone(player, "on the first day", "root", "summer", "fall", "winter");
        }
        helper.succeed();
    }

    /** The client shows no toast for what comes together with the first list of advancements. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void toastIsShownAfterJoining(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.moveTo(Season.SPRING, 3);
            ServerPlayer player = session.join();
            for (int i = 0; i < 3; i++) {
                session.tick();
            }
            session.assertDone(player, "before the first tick of the player");
            player.getAdvancements().flushDirty(player);
            session.assertSent(true, false);
            session.tick(player);
            player.getAdvancements().flushDirty(player);
            session.assertSent(false, true);
        }
        helper.succeed();
    }

    /** Such as with a mod that sends players somewhere else at once. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void respawnBeforeTheFirstTick(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.moveTo(Season.SPRING, 3);
            ServerPlayer before = session.join();
            ServerPlayer player = session.server.getPlayerList().respawn(before, false, Entity.RemovalReason.KILLED);
            player.connection.player = player;
            session.tick();
            session.assertDone(player, "before the first tick of the player");
            session.tick(player);
            session.assertDone(player, "after it", "root", "spring");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void nothingCountsWhileSwitchedOff(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            OtherSeasonMods.setInstalled(List.of("sereneseasons"));
            ServerPlayer player = session.join();
            for (int i = 0; i < 10; i++) {
                session.tick(player);
            }
            session.assertDone(player, "next to another season mod");
            player.getAdvancements().flushDirty(player);
            session.assertSent(true, false);
        } finally {
            OtherSeasonMods.setInstalled(List.of());
        }
        helper.succeed();
    }

    /** Saved by another version, or with a pack that is gone. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void otherSavedAdvancementsDoNoHarm(GameTestHelper helper) {
        String time = "\"2026-12-29 12:00:00 +0000\"";
        for (String saved : List.of(
                "{}",
                "{\"raureif_kern:raureif/gone\": {\"criteria\": {\"any\": " + time + "}, \"done\": true},"
                        + "\"yourpack:gone\": {\"criteria\": {\"any\": " + time + "}, \"done\": true},"
                        + "\"raureif_kern:raureif/winter\": {\"criteria\": {\"old_name\": " + time
                        + "}, \"done\": true}, \"DataVersion\": 3955}")) {
            try (Session session = new Session(helper)) {
                session.save(saved);
                session.moveTo(Season.SPRING, 3);
                ServerPlayer player = session.join();
                session.tick(player);
                session.assertDone(player, "with " + saved, "root", "spring");
                session.moveTo(Season.WINTER, 3);
                session.tick(player);
                session.assertDone(player, "in winter, with " + saved, "root", "spring", "winter");
            }
        }
        helper.succeed();
    }

    /** What is left out does not matter. The last one is the example of the README. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void conditionsOfTheTrigger(GameTestHelper helper) {
        Map<String, List<Integer>> cases = new LinkedHashMap<>();
        // The days of a year with 10 days per season
        cases.put("{}", List.of(1, 5, 10, 31, 35, 40));
        cases.put("{\"season\": \"winter\"}", List.of(31, 35, 40));
        cases.put("{\"day\": 5}", List.of(5, 35));
        cases.put("{\"season\": \"spring\", \"day\": {\"max\": 5}}", List.of(1, 5));
        cases.put("{\"player\": {\"location\": {\"dimension\": \"minecraft:the_nether\"}}}", List.of());
        cases.put("{\"season\": \"winter\", \"day\": {\"min\": 5}}", List.of(35, 40));
        cases.forEach((conditions, days) -> {
            for (int day : List.of(1, 5, 10, 31, 35, 40)) {
                try (Session session = new Session(helper)) {
                    session.moveTo(Season.values()[(day - 1) / Session.LENGTH], (day - 1) % Session.LENGTH + 1);
                    ServerPlayer player = session.join();
                    AdvancementHolder advancement =
                            TestAdvancements.listen(player, "raureif_kern:season", conditions);
                    session.tick(player);
                    helper.assertValueEqual(
                            TestAdvancements.isDone(player, advancement),
                            days.contains(day),
                            conditions + " on day " + day);
                    AdvancementHolder example = session.server
                            .getAdvancements()
                            .get(ResourceLocation.fromNamespaceAndPath("yourpack", "long_winter"));
                    helper.assertValueEqual(
                            TestAdvancements.isDone(player, example), day >= 35, "example on day " + day);
                }
            }
        });
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void wrongConditionsAreRejected(GameTestHelper helper) {
        Map<String, String> wrong = new LinkedHashMap<>();
        wrong.put("{\"season\": \"autumn\"}", "Unknown name \"autumn\", only [spring, summer, fall, winter] exist");
        wrong.put("{\"season\": \"WINTER\"}", "Unknown name \"WINTER\"");
        wrong.put("{\"season\": 3}", "Not a string");
        wrong.put("{\"seasons\": \"winter\"}", "Unknown fields [seasons], only [player, season, day] exist");
        wrong.put("{\"day\": \"first\"}", "Not a number");
        wrong.put("{\"day\": 0}", "Days start at 1");
        wrong.put("{\"day\": {\"min\": 9, \"max\": 3}}", "9 to 3");
        wrong.put("{\"day\": {\"from\": 3}}", "Unknown fields [from], only [min, max] exist");
        TestAdvancements.assertRejected(helper, "raureif_kern:season", wrong);
        helper.succeed();
    }

    /** Ten days per season, in the first year. */
    private static final class Session implements AutoCloseable {
        private static final int LENGTH = 10;

        // Always the same ID, because NeoForge keeps a list of all names it has seen.
        private static final GameProfile PLAYER = new GameProfile(
                UUID.nameUUIDFromBytes("advancement-test".getBytes(StandardCharsets.UTF_8)), "advancement-test");

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final WorldCalendar calendar;
        private final int previousLength;
        private final CalendarDate previousDate;
        private final long previousTicks;
        private EmbeddedChannel channel;

        private Session(GameTestHelper helper) {
            this.helper = helper;
            server = helper.getLevel().getServer();
            calendar = CalendarData.of(server).calendar();
            previousLength = KernConfig.SEASON_LENGTH.getAsInt();
            previousDate = calendar.date(previousLength);
            previousTicks = calendar.elapsedTicks();
            KernConfig.SEASON_LENGTH.set(LENGTH);
            moveTo(Season.SPRING, 1);
        }

        private void moveTo(Season season, int day) {
            calendar.moveTo(new CalendarDate(1, season, day, LENGTH));
        }

        private void command(String command) {
            server.getCommands()
                    .performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
        }

        private Path file() {
            return server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(PLAYER.getId() + ".json");
        }

        private void save(String advancements) {
            try {
                Files.createDirectories(file().getParent());
                Files.writeString(file(), advancements);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private ServerPlayer join() {
            Connection network = new Connection(PacketFlow.SERVERBOUND);
            channel = new EmbeddedChannel(network);
            NetworkRegistry.configureMockConnection(network);
            CommonListenerCookie cookie = CommonListenerCookie.createInitial(PLAYER, false);
            ServerPlayer player = new ServerPlayer(server, helper.getLevel(), PLAYER, cookie.clientInformation());
            server.getPlayerList().placeNewPlayer(network, player, cookie);
            return player;
        }

        /** Of the server, while the player is not there yet. */
        private void tick() {
            EventHooks.fireServerTickPost(() -> true, server);
        }

        private void tick(ServerPlayer player) {
            player.tickCount++;
            tick();
        }

        private void assertDone(ServerPlayer player, String when, String... names) {
            Set<String> expected = new TreeSet<>();
            for (String name : names) {
                expected.add("kern " + name);
            }
            Set<String> done = TestAdvancements.done(player);
            done.removeIf(name -> !name.startsWith("kern "));
            helper.assertValueEqual(done, expected, "advancements " + when);
        }

        /** The last list of advancements that was sent: whether it is the first one, and whether spring is done in it. */
        private void assertSent(boolean first, boolean spring) {
            List<ClientboundUpdateAdvancementsPacket> sent = new ArrayList<>();
            for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
                if (message instanceof ClientboundUpdateAdvancementsPacket packet) {
                    sent.add(packet);
                }
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(KernMod.ID, "raureif/spring");
            boolean done = !sent.isEmpty()
                    && Optional.ofNullable(sent.getLast().getProgress().get(id))
                            .filter(progress -> progress.isDone())
                            .isPresent();
            helper.assertValueEqual(done, spring, "spring in the packet");
            helper.assertTrue(
                    sent.isEmpty() ? !spring : sent.getLast().shouldReset() == first, "first packet: " + sent.size());
        }

        @Override
        public void close() {
            KernConfig.SEASON_LENGTH.set(previousLength);
            calendar.moveTo(previousDate);
            while (calendar.elapsedTicks() < previousTicks) {
                calendar.advance();
            }
            ServerPlayer player = server.getPlayerList().getPlayer(PLAYER.getId());
            if (player != null) {
                server.getPlayerList().remove(player);
            }
            try {
                Files.deleteIfExists(file());
                for (String ending : List.of(".dat", ".dat_old")) {
                    Files.deleteIfExists(
                            server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(PLAYER.getId() + ending));
                }
                Files.deleteIfExists(
                        server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(PLAYER.getId() + ".json"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
