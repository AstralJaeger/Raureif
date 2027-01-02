package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.domain.EventNotice;
import io.github.astraljaeger.raureif.wetter.domain.Falling;
import io.github.astraljaeger.raureif.wetter.domain.PlannedEvent;
import io.github.astraljaeger.raureif.wetter.domain.SeasonSchedule;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.minecraft.Util;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Reads what the server sends to players without a real client. Each test runs within one tick of the server and moves
 * the clocks of the game itself, so it does not affect other tests. {@link Session} undoes all changes.
 */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class EventWarningGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "event_warnings";
    private static final int WARNING = 2_400;
    private static final int STORM = 6_000;
    private static final String PREFIX = "commands.raureif_wetter.event.";

    /** In a class file, a name ends with something that is not a letter. */
    private static final Pattern CLIENT_CLASS = Pattern.compile("net/minecraft/client/|net/neoforged/neoforge/client/"
            + "|platform/(BlizzardOnScreen|CameraSound|EventHud|EventSky|FrostedLeaves|HailOnScreen|HoarFrostOnScreen|RealCats|SnowOnScreen"
            + "|WetterClient)(?![A-Za-z])");

    private EventWarningGameTests() {}

    /** One message when the warning starts and one when the event is over. The client does the rest alone. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void stormIsAnnouncedOnce(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client player = session.join();
            session.install(session.storm(1_010));
            session.step(1_009);
            player.assertReceived("before the warning");
            session.step(1);
            player.assertReceived("with the warning", "1010: thunderstorm 3410 to 9410");
            EventNotice notice = player.last;
            helper.assertValueEqual(notice.secondsLeft(session.gameTime()), 120L, "warning in seconds");
            session.step(WARNING - 1);
            helper.assertFalse(session.level.getLevelData().isThundering(), "thunder before the start");
            helper.assertFalse(notice.isRunning(session.gameTime()), "running before the start");
            session.step(1);
            // The client switches at the same moment as the server.
            helper.assertTrue(session.level.getLevelData().isThundering(), "thunder at the start");
            helper.assertTrue(notice.isRunning(session.gameTime()), "running at the start");
            session.step(STORM - 1);
            helper.assertTrue(session.level.getLevelData().isThundering(), "thunder until the end");
            helper.assertTrue(notice.isRunning(session.gameTime()), "running until the end");
            player.assertReceived("during the event");
            session.step(1);
            helper.assertTrue(notice.isOver(session.gameTime()), "over at the end");
            player.assertReceived("at the end", "9410: nothing");
            session.step(1_000);
            player.assertReceived("afterwards");
        }
        helper.succeed();
    }

    /** At its start, a client takes over the fog and the wind from the same message. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void eachEventIsAnnounced(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client player = session.join();
            for (WeatherEvent type : WeatherEvent.values()) {
                session.install(session.event(type, 10));
                session.step(WARNING + 100);
                player.assertReceived("for " + type, "10: " + type.id() + " 2410 to 8410");
                session.run(null, "event stop");
                session.step(1);
                player.assertReceived("after " + type, "2501: nothing");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void joiningPlayersLearnAboutTheEvent(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.install(session.storm(10));
            session.step(5);
            Client early = session.join();
            session.step(1);
            early.assertReceived("on join without an event");
            session.step(100);
            early.assertReceived("with the warning", "10: thunderstorm 2410 to 8410");

            Client during = session.join();
            session.step(1);
            during.assertReceived("on join during the warning", "107: thunderstorm 2410 to 8410");
            session.step(WARNING);
            Client late = session.join();
            session.step(1);
            late.assertReceived("on join during the event", "2508: thunderstorm 2410 to 8410");

            // The same player again. The client has forgotten everything.
            session.leave(during);
            Client again = session.join();
            session.step(1);
            again.assertReceived("after joining again", "2509: thunderstorm 2410 to 8410");
            session.step(100);
            early.assertReceived("to those who know it");
            late.assertReceived("to those who know it");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void eventStaysInItsDimension(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client player = session.join();
            session.install(session.storm(10));
            session.step(50);
            player.assertReceived("in the Overworld", "10: thunderstorm 2410 to 8410");
            player.travel(Level.NETHER);
            session.step(1);
            player.assertReceived("in the Nether", "51: nothing");
            session.step(100);
            player.assertReceived("later in the Nether");
            player.travel(Level.OVERWORLD);
            session.step(1);
            player.assertReceived("back in the Overworld", "152: thunderstorm 2410 to 8410");
            // There and back within one tick.
            player.travel(Level.END);
            player.travel(Level.OVERWORLD);
            player.respawn();
            session.step(10);
            player.assertReceived("after a respawn in the same dimension");

            // The event ends while the player is away.
            player.travel(Level.END);
            session.step(1);
            player.assertReceived("in the End", "163: nothing");
            session.step(9_000);
            player.travel(Level.OVERWORLD);
            session.step(10);
            player.assertReceived("back after the event");
        }
        helper.succeed();
    }

    /** Whatever ends an event early, its warning must be gone in the same tick. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void cancelledEventDisappearsAtOnce(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client player = session.join();
            Map<String, Runnable> reasons = new HashMap<>();
            reasons.put("stop", () -> session.run(null, "event stop"));
            reasons.put("date ahead", () -> session.setDate("spring", 9));
            reasons.put("date back", () -> session.setDate("spring", 1));
            reasons.put("other season", () -> session.setDate("winter", 1));
            reasons.put("other season length", () -> session.override(KernCalendar.setting("calendar.seasonLengthDays"), 40));
            reasons.put(
                    "limit", () -> session.override(WetterConfig.MAXIMUM.get(WeatherEvent.THUNDERSTORM), 0));
            reasons.put("rain", () -> session.override(WetterConfig.RAIN, false));
            for (int ticks : new int[] {100, WARNING + 100}) {
                reasons.forEach((name, reason) -> {
                    session.resetPlan();
                    session.step(1);
                    player.receive();
                    session.install(session.storm(10));
                    session.step(ticks);
                    player.assertReceived("before " + name, "10: thunderstorm 2410 to 8410");
                    reason.run();
                    session.step(1);
                    player.assertReceived("after " + name, ticks + 1 + ": nothing");
                    session.step(20);
                    player.assertReceived("later after " + name);
                });
            }
        }
        helper.succeed();
    }

    /** An operator starts one without a warning, also as a replacement for another. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void startedEventIsShownAsRunning(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client player = session.join();
            session.install();
            session.step(10);
            session.run(null, "event start thunderstorm");
            session.step(1);
            player.assertReceived("after the start", "11: thunderstorm 10 to 9010");
            helper.assertTrue(player.last.isRunning(session.gameTime()), "running at once");
            session.step(99);
            session.run(null, "event start thunderstorm");
            session.step(1);
            player.assertReceived("after a second start", "111: thunderstorm 110 to 9110");
            session.run(null, "event start blizzard");
            session.step(1);
            player.assertReceived("after another event", "112: blizzard 111 to 18111");
        }
        helper.succeed();
    }

    /** No false alarm: only what the player can see or will see. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void stormThatIsKeptAwayIsNotShown(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client player = session.join();
            GameRules.BooleanValue rule = session.level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE);
            session.install(session.storm(10));
            session.step(100);
            player.receive();
            rule.set(false, session.server);
            session.step(1);
            player.assertReceived("after the game rule is off", "101: nothing");
            rule.set(true, session.server);
            session.step(1);
            player.assertReceived("after the game rule is on", "102: thunderstorm 2410 to 8410");

            session.step(WARNING);
            player.assertReceived("at the start");
            session.runVanilla("weather clear 600");
            session.step(1);
            player.assertReceived("after clear weather", "2503: nothing");
            session.step(700);
            player.assertReceived("after its time", "3102: thunderstorm 2410 to 8410");
            session.runVanilla("weather rain 600");
            session.step(1);
            player.assertReceived("in rain without thunder", "3204: nothing");
            session.step(700);
            player.receive();

            // The game does this when all players have slept.
            helper.assertTrue(session.level.getLevelData().isThundering(), "thunder before sleeping");
            session.level.resetWeatherCycle();
            session.step(1);
            player.assertReceived("after sleeping", "3905: nothing");

            // Thunder that Wetter has not planned.
            session.runVanilla("weather thunder 600");
            session.step(100);
            helper.assertTrue(session.level.getLevelData().isThundering(), "thunder by command");
            player.assertReceived("in thunder by command");
        }
        helper.succeed();
    }

    /** Weather by command can start and end at any time before the storm. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void stormIsOnlyAnnouncedIfACommandLeavesRoomForIt(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client player = session.join();
            // The storm starts 2300 ticks after the command and ends 6000 ticks later.
            for (String weather : List.of("clear", "rain")) {
                session.resetPlan();
                session.step(1);
                player.receive();
                session.install(session.storm(10));
                session.step(110);
                player.assertReceived("before " + weather, "10: thunderstorm 2410 to 8410");
                session.runVanilla("weather " + weather + " 1000");
                session.step(2_300);
                player.assertReceived("with " + weather + " that ends before the storm");
                helper.assertTrue(session.level.getLevelData().isThundering(), "the storm must come after " + weather);

                session.resetPlan();
                session.step(1);
                player.receive();
                session.install(session.storm(10));
                session.step(110);
                player.receive();
                session.runVanilla("weather " + weather + " 2500");
                session.step(2_299);
                player.assertReceived("with " + weather + " that ends during the storm");
                session.step(300);
                // Rain ends one tick earlier, because Wetter takes over before the game would roll a new time.
                int late = weather.equals("clear") ? 2_610 : 2_609;
                player.assertReceived(
                        "with a storm that starts late", "2410: nothing", late + ": thunderstorm 2410 to 8410");
                helper.assertTrue(session.level.getLevelData().isThundering(), "a late storm after " + weather);

                session.resetPlan();
                session.step(1);
                player.receive();
                session.install(session.storm(10));
                session.step(110);
                player.receive();
                session.runVanilla("weather " + weather + " 9000");
                session.step(1);
                player.assertReceived("with " + weather + " that lasts longer", "111: nothing");
                session.step(8_500);
                player.assertReceived("while it lasts");
                helper.assertFalse(session.level.getLevelData().isThundering(), "no storm in " + weather);

                // Before the warning has even begun.
                session.resetPlan();
                session.step(1);
                player.receive();
                session.install(session.storm(1_000));
                session.runVanilla("weather " + weather + " 12000");
                session.step(9_500);
                player.assertReceived("with a storm that is kept away by " + weather);
            }
            // Thunder by command is still a storm when the planned one takes over.
            session.resetPlan();
            session.step(1);
            player.receive();
            session.install(session.storm(10));
            session.step(110);
            session.runVanilla("weather thunder 4000");
            session.step(5_000);
            player.assertReceived("with thunder by command", "10: thunderstorm 2410 to 8410");
        }
        helper.succeed();
    }

    /** A dead player is no longer in the dimension after a second, but still sees its sky behind the death screen. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void deathScreenIsUpToDate(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client player = session.join();
            session.install(session.storm(10));
            player.connection.player.remove(Entity.RemovalReason.KILLED);
            helper.assertFalse(session.level.players().contains(player.connection.player), "must have left the level");
            session.step(20);
            player.assertReceived("on the death screen", "10: thunderstorm 2410 to 8410");
            session.run(null, "event stop");
            session.step(1);
            player.assertReceived("after the end", "21: nothing");
            player.respawn();
            session.step(5);
            player.assertReceived("after the respawn");
        }
        helper.succeed();
    }

    /** The server of the tests only has the dimensions of the game, so this creates another one with seasons. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void otherDimensionsWithTheRainOfTheOverworldAreWarned(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            ServerLevel other = session.createDimension();
            session.install(session.storm(10));
            session.step(100);
            EventNotice notice = WeatherSchedules.INSTANCE.notice(session.level);
            helper.assertTrue(notice != null && !notice.isRunning(session.gameTime()), "warning in the Overworld");
            helper.assertValueEqual(WeatherSchedules.INSTANCE.notice(other), notice, "warning in the other dimension");
            session.step(WARNING);
            helper.assertValueEqual(WeatherSchedules.INSTANCE.notice(other), notice, "storm in the other dimension");
            for (ResourceKey<Level> without : List.of(Level.NETHER, Level.END)) {
                helper.assertTrue(
                        WeatherSchedules.INSTANCE.notice(session.server.getLevel(without)) == null,
                        "no storm in " + without.location());
            }
            session.run(null, "event stop");
            session.step(1);
            helper.assertTrue(WeatherSchedules.INSTANCE.notice(other) == null, "after the end");
            // The snow of a blizzard falls there too, but as usual snow, and nobody freezes.
            session.run(null, "event start blizzard");
            session.step(2);
            helper.assertTrue(WeatherSchedules.INSTANCE.notice(session.level) != null, "blizzard in the Overworld");
            helper.assertTrue(WeatherSchedules.INSTANCE.notice(other) == null, "blizzard in the other dimension");
            helper.assertFalse(
                    WeatherSchedules.INSTANCE.isRunning(other, WeatherEvent.BLIZZARD), "cold in the other dimension");
            session.setDate("winter", 3);
            helper.assertTrue(
                    WeatherSchedules.INSTANCE.current(session.level).orElseThrow().events().stream()
                            .anyMatch(event -> event.type() == WeatherEvent.BLIZZARD),
                    "blizzards in the plan of the Overworld");
            helper.assertTrue(
                    WeatherSchedules.INSTANCE.current(other).orElseThrow().events().isEmpty(),
                    "none in the plan of the other dimension");
            for (ServerLevel each : List.of(session.level, other)) {
                Set<Falling> planned = EnumSet.noneOf(Falling.class);
                WeatherSchedules.INSTANCE
                        .planned(each, 36)
                        .visit(108 * 24_000, 144 * 24_000, (from, to, night, falling) -> planned.add(falling));
                helper.assertValueEqual(planned.contains(Falling.HEAVY), each == session.level, "planned blizzards");
                helper.assertTrue(planned.contains(Falling.USUAL), "planned snowfall");
            }
        }
        helper.succeed();
    }

    /** Both clocks must go on and stop together, or the time left would be wrong. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void timeLeftStopsWithTheCalendar(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client player = session.join();
            session.install(session.storm(10));
            session.step(410);
            player.receive();
            EventNotice notice = player.last;
            helper.assertValueEqual(notice.secondsLeft(session.gameTime()), 100L, "seconds left");

            session.freeze(true);
            long calendar = session.time();
            session.step(500);
            helper.assertValueEqual(session.time(), calendar, "calendar while frozen");
            helper.assertValueEqual(notice.secondsLeft(session.gameTime()), 100L, "seconds left while frozen");
            session.freeze(false);

            // Sleeping changes the time of day only.
            KernCalendar.setDayTime(session.level, session.level.getDayTime() + 10_000);
            helper.assertValueEqual(notice.secondsLeft(session.gameTime()), 100L, "seconds left after sleeping");
            session.step(20);
            helper.assertValueEqual(notice.secondsLeft(session.gameTime()), 99L, "seconds left");
            player.assertReceived("while frozen and after sleeping");

            session.freeze(true);
            session.run(null, "event stop");
            session.step(1);
            player.assertReceived("after a command while frozen", "931: nothing");
        }
        helper.succeed();
    }

    /** Servers run for years, and other mods or commands can change one of the clocks. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void anyGameTimeIsRight(GameTestHelper helper) {
        for (long start : new long[] {0, 5_000_000_000L}) {
            try (Session session = new Session(helper)) {
                session.data.setGameTime(start);
                session.install(session.storm(10));
                session.step(410);
                Client player = session.join();
                session.step(1);
                player.receive();
                helper.assertValueEqual(player.last.start(), start + 2_410, "start in game time");
                helper.assertValueEqual(player.last.secondsLeft(session.gameTime()), 100L, "seconds left");
                session.data.setGameTime(start + 7_000_000);
                session.step(1);
                player.receive();
                helper.assertValueEqual(player.last.secondsLeft(session.gameTime()), 100L, "seconds left after a jump");
                session.step(100);
                player.assertReceived("afterwards");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void previewIsForOnePlayer(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client operator = session.join();
            Client other = session.join();
            session.install();
            SeasonSchedule plan = session.schedule();
            for (WeatherEvent type : WeatherEvent.values()) {
                for (ResourceKey<Level> dimension : List.of(Level.OVERWORLD, Level.NETHER)) {
                    if (operator.connection.player.level().dimension() != dimension) {
                        operator.travel(dimension);
                    }
                    session.tick = 0;
                    session.base = session.gameTime();
                    session.assertAnswer(
                            operator, "event preview " + type.id(), text("preview", EventTexts.name(type), 15));
                    session.step(1);
                    operator.assertReceived("with the preview", "1: " + type.id() + " 300 to 600");
                    helper.assertValueEqual(operator.last.secondsLeft(session.gameTime()), 15L, "seconds");
                    session.step(598);
                    operator.assertReceived("during the preview");
                    session.step(1);
                    operator.assertReceived("after the preview", "600: nothing");
                }
            }
            session.run(operator, "event preview hail");
            session.step(10);
            session.run(operator, "event preview blizzard");
            session.step(700);
            helper.assertValueEqual(operator.receive().size(), 3, "messages for two previews, one after the other");
            other.assertReceived("to the other player");
            helper.assertTrue(session.schedule() == plan && plan.events().isEmpty(), "the plan must stay the same");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void realEventIsMoreImportantThanAPreview(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client operator = session.join();
            session.install(session.storm(100));
            session.run(operator, "event preview hail");
            session.step(99);
            operator.assertReceived("with the preview", "1: hail 300 to 600");
            session.step(700);
            operator.assertReceived("when the real warning starts", "100: thunderstorm 2500 to 8500");
            session.assertAnswer(operator, "event preview hail", text("preview.real_event"));
            session.step(10);
            operator.assertReceived("after a refused preview");
            // The game has cancelled the real one, so the old preview must not come back.
            session.run(null, "event stop");
            session.step(10);
            operator.assertReceived("after the real event", "810: nothing");
            session.assertAnswer(null, "event preview hail", text("preview.not_a_player"));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void nothingIsSentWhileRaureifIsOff(GameTestHelper helper) {
        ClimateApi switchedOff = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("isActive")) {
                        return false;
                    }
                    throw new AssertionError("must not be called while Raureif is off: " + method);
                });
        try (Session session = new Session(helper)) {
            Client player = session.join();
            session.install();
            session.run(null, "event start thunderstorm");
            session.data.setRaining(true);
            session.data.setThundering(true);
            WeatherSchedules off = new WeatherSchedules(switchedOff);
            for (int i = 0; i < 100; i++) {
                off.onServerTick(new ServerTickEvent.Post(() -> true, session.server));
            }
            player.assertReceived("while off");
            // The same with the real climate, to prove that the check above can fail.
            session.step(1);
            helper.assertValueEqual(player.receive().size(), 1, "messages while on");
        }
        helper.succeed();
    }

    /** Tests and bots of other mods can add players that have no channel. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void playerWithoutChannelIsSkipped(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Client without = session.join(false);
            Client player = session.join();
            session.install(session.storm(10));
            session.step(20);
            without.assertReceived("without a channel");
            player.assertReceived("to the other player", "10: thunderstorm 2410 to 8410");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void payloadSurvivesTheNetwork(GameTestHelper helper) {
        List<Optional<EventNotice>> notices = new ArrayList<>();
        notices.add(Optional.empty());
        for (WeatherEvent type : WeatherEvent.values()) {
            notices.add(Optional.of(new EventNotice(type, 5_000_000_000L, 5_000_003_000L)));
            notices.add(Optional.of(new EventNotice(type, -40_000, 200)));
        }
        for (Optional<EventNotice> notice : notices) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            EventPayload.STREAM_CODEC.encode(buffer, new EventPayload(notice));
            helper.assertValueEqual(EventPayload.STREAM_CODEC.decode(buffer).notice(), notice, "decoded");
            helper.assertValueEqual(buffer.readableBytes(), 0, "bytes left");
        }
        // What the client does with it.
        try {
            ClientEvents.accept(new EventPayload(Optional.of(new EventNotice(WeatherEvent.HAIL, 10, 20))));
            helper.assertTrue(ClientEvents.DISPLAY.current(0) != null, "shown");
            ClientEvents.accept(new EventPayload(Optional.empty()));
            helper.assertTrue(ClientEvents.DISPLAY.current(0) == null, "no longer shown");
        } finally {
            ClientEvents.DISPLAY.clear();
        }
        helper.succeed();
    }

    /** Drawn for this mod, all the same size and all with a shape of their own, not just another colour. */
    @GameTest(template = TEMPLATE)
    public static void eachEventHasAnIcon(GameTestHelper helper) throws IOException {
        List<boolean[]> shapes = new ArrayList<>();
        for (WeatherEvent type : WeatherEvent.values()) {
            BufferedImage icon;
            try (InputStream file = asset("textures/gui/sprites/event/" + type.id() + ".png")) {
                icon = ImageIO.read(file);
            }
            helper.assertValueEqual(icon.getWidth() + " x " + icon.getHeight(), "16 x 16", "size of " + type);
            boolean[] shape = new boolean[256];
            int visible = 0;
            for (int i = 0; i < shape.length; i++) {
                shape[i] = icon.getRGB(i % 16, i / 16) >>> 24 != 0;
                visible += shape[i] ? 1 : 0;
            }
            helper.assertTrue(visible > 60 && visible < 220, "visible pixels of " + type + ": " + visible);
            for (boolean[] other : shapes) {
                int different = 0;
                for (int i = 0; i < shape.length; i++) {
                    different += shape[i] != other[i] ? 1 : 0;
                }
                helper.assertTrue(different > 40, "looks too much like another icon: " + type + ", " + different);
            }
            shapes.add(shape);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void eachEventHasASoundWithSubtitle(GameTestHelper helper) throws IOException {
        JsonObject sounds = json("sounds.json");
        helper.assertValueEqual(sounds.size(), WeatherEvent.values().length + 2, "sounds, with those of falling hail and of the wind");
        JsonObject wind = sounds.getAsJsonObject("weather.blizzard")
                .getAsJsonArray("sounds")
                .get(0)
                .getAsJsonObject();
        helper.assertTrue(
                BuiltInRegistries.SOUND_EVENT.containsKey(ResourceLocation.parse(wind.get("name").getAsString())),
                "unknown sound: " + wind);
        for (WeatherEvent type : WeatherEvent.values()) {
            JsonObject sound = sounds.getAsJsonObject("warning." + type.id());
            helper.assertValueEqual(
                    sound.get("subtitle").getAsString(),
                    "subtitles.raureif_wetter.warning." + type.id(),
                    "subtitle of " + type);
            JsonArray files = sound.getAsJsonArray("sounds");
            helper.assertValueEqual(files.size(), 1, "sounds of " + type);
            JsonObject vanilla = files.get(0).getAsJsonObject();
            // A sound event of the game, so this can be checked on a server. The files are only on clients.
            helper.assertValueEqual(vanilla.get("type").getAsString(), "event", "type of " + type);
            helper.assertTrue(
                    BuiltInRegistries.SOUND_EVENT.containsKey(
                            ResourceLocation.parse(vanilla.get("name").getAsString())),
                    "unknown sound: " + vanilla);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void allTextsExist(GameTestHelper helper) throws IOException {
        List<String> keys = new ArrayList<>(List.of(
                PREFIX + "preview",
                PREFIX + "preview.not_a_player",
                PREFIX + "preview.real_event",
                PREFIX + "sky_held",
                "hud.raureif_wetter.event.announced",
                "hud.raureif_wetter.event.running",
                "hud.raureif_wetter.event.with_hint",
                "hud.raureif_wetter.event.hint.heatwave",
                "hud.raureif_wetter.event.hint.blizzard",
                "subtitles.raureif_wetter.weather.blizzard",
                "raureif_wetter.configuration.blizzard",
                "raureif_wetter.configuration.fog",
                "raureif_wetter.configuration.fog.tooltip",
                "raureif_wetter.configuration.hoarfrost",
                "raureif_wetter.configuration.hoarfrost.enabled",
                "raureif_wetter.configuration.hoarfrost.enabled.tooltip",
                "raureif_wetter.configuration.warnings",
                "raureif_wetter.configuration.warnings.tooltip",
                "raureif_wetter.configuration.cats",
                "raureif_wetter.configuration.seekWarmth",
                "raureif_wetter.configuration.seekWarmth.tooltip"));
        for (WeatherEvent type : WeatherEvent.values()) {
            keys.add("weather_event.raureif_wetter." + type.id());
            keys.add("subtitles.raureif_wetter.warning." + type.id());
        }
        for (ModConfigSpec.BooleanValue setting :
                List.of(WetterClientConfig.HUD, WetterClientConfig.SOUND, WetterClientConfig.SKY)) {
            helper.assertTrue(setting.getDefault(), setting.getPath() + " must be on by default");
            // The settings screen looks up the last part of the name.
            String name = setting.getPath().getLast();
            keys.add("raureif_wetter.configuration." + name);
            keys.add("raureif_wetter.configuration." + name + ".tooltip");
        }
        for (String language : List.of("en_us", "de_de")) {
            JsonObject texts = json("lang/" + language + ".json");
            for (String key : keys) {
                helper.assertTrue(texts.has(key), key + " in " + language);
            }
            for (String key : List.of("hud.raureif_wetter.event.announced", "hud.raureif_wetter.event.running")) {
                helper.assertValueEqual(
                        texts.get(key).getAsString().split("%s", -1).length, 3, "event and time in " + key);
            }
        }
        // Above the hotbar, a heatwave and a blizzard also say what helps.
        for (WeatherEvent type : WeatherEvent.values()) {
            EventNotice notice = new EventNotice(type, 1_000, 2_000);
            Component line = EventTexts.line(notice, 0);
            helper.assertValueEqual(
                    EventTexts.announcement(notice, 0),
                    type == WeatherEvent.HEATWAVE || type == WeatherEvent.BLIZZARD
                            ? Component.translatable(
                                    "hud.raureif_wetter.event.with_hint",
                                    line,
                                    Component.translatable("hud.raureif_wetter.event.hint." + type.id()))
                            : line,
                    "announcement of " + type);
        }
        EventNotice hail = new EventNotice(WeatherEvent.HAIL, 1_000, 2_000);
        helper.assertValueEqual(
                EventTexts.line(hail, 0),
                Component.translatable("hud.raureif_wetter.event.announced", EventTexts.name(WeatherEvent.HAIL), "0:50"),
                "line of the warning");
        helper.assertValueEqual(
                EventTexts.line(hail, 1_000),
                Component.translatable("hud.raureif_wetter.event.running", EventTexts.name(WeatherEvent.HAIL), "0:50"),
                "line of the event");
        helper.succeed();
    }

    /** A dedicated server crashes as soon as it loads a client class. */
    @GameTest(template = TEMPLATE)
    public static void onlyTheClientPartUsesClientClasses(GameTestHelper helper) throws IOException {
        Set<String> found = new TreeSet<>();
        for (var data : ModList.get().getModFileById(WetterMod.ID).getFile().getScanResult().getClasses()) {
            String name = data.clazz().getInternalName();
            if (name.contains("GameTest")) {
                continue;
            }
            try (InputStream file = WetterMod.class.getResourceAsStream("/" + name + ".class")) {
                String content = new String(file.readAllBytes(), StandardCharsets.ISO_8859_1);
                // Also those that only use our own client classes.
                if (CLIENT_CLASS.matcher(content).find()) {
                    found.add(name.substring(name.lastIndexOf('/') + 1));
                }
            }
        }
        helper.assertValueEqual(
                found, Set.of(
                        "BiomeMixin",
                        "BlizzardOnScreen",
                        "BlizzardOnScreen$Wind",
                        "CameraSound",
                        "ClientLevelMixin",
                        "EventHud",
                        "EventSky",
                        "FrostedLeaves",
                        "FrostedLeaves$Frost",
                        "HailOnScreen",
                        "HoarFrostOnScreen",
                        "HoarFrostOnScreen$LastPlace",
                        "HoarFrostOnScreen$Leaves",
                        "RealCats",
                        "RealCats$Look",
                        "SnowOnScreen",
                        "WetterClient"), "classes that use the client");
        helper.succeed();
    }

    /**
     * The mixin cannot run on a server. But the method it changes must exist with the same parameters, and it must only
     * be listed for clients.
     */
    @GameTest(template = TEMPLATE)
    public static void skyMixinFitsTheGame(GameTestHelper helper) throws IOException {
        JsonObject config;
        try (InputStreamReader reader = new InputStreamReader(
                WetterMod.class.getResourceAsStream("/raureif_wetter.mixins.json"), StandardCharsets.UTF_8)) {
            config = JsonParser.parseReader(reader).getAsJsonObject();
        }
        helper.assertFalse(config.get("required").getAsBoolean(), "the game must start without the mixins");
        helper.assertValueEqual(
                config.getAsJsonObject("injectors").get("defaultRequire").getAsInt(), 0, "required places");
        helper.assertValueEqual(config.getAsJsonArray("mixins").toString(), "[\"BeehiveBlockEntityMixin\"]", "everywhere");
        helper.assertValueEqual(
                config.getAsJsonArray("client").toString(), "[\"client.ClientLevelMixin\"]", "only on clients");

        String vec = "Lnet/minecraft/world/phys/Vec3;";
        ClassNode target = read("net/minecraft/client/multiplayer/ClientLevel");
        helper.assertTrue(
                target.methods.stream()
                        .anyMatch(method ->
                                method.name.equals("getSkyColor") && method.desc.equals("(" + vec + "F)" + vec)),
                "getSkyColor in the game");
        ClassNode mixin = read("io/github/astraljaeger/raureif/wetter/mixin/client/ClientLevelMixin");
        MethodNode handler = mixin.methods.stream()
                .filter(method -> method.visibleAnnotations != null)
                .findFirst()
                .orElseThrow();
        helper.assertValueEqual(
                handler.desc,
                "(" + vec + "FLorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V",
                "parameters of the mixin");
        AnnotationNode inject = handler.visibleAnnotations.getFirst();
        helper.assertValueEqual(
                inject.values.get(inject.values.indexOf("method") + 1), List.of("getSkyColor"), "changed method");
        helper.succeed();
    }

    /** Reads the file only, because a server must not load the class. */
    private static ClassNode read(String name) throws IOException {
        ClassNode node = new ClassNode();
        try (InputStream file = MinecraftServer.class.getClassLoader().getResourceAsStream(name + ".class")) {
            new ClassReader(file).accept(node, ClassReader.SKIP_CODE);
        }
        return node;
    }

    private static InputStream asset(String path) {
        return WetterMod.class.getResourceAsStream("/assets/raureif_wetter/" + path);
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStreamReader reader = new InputStreamReader(asset(path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }

    /** A player whose packets can be read. */
    private static final class Client {
        private final Session session;
        private final EmbeddedChannel channel;
        private final ServerGamePacketListenerImpl connection;

        /** The event that a real client would show now. */
        private EventNotice last;

        Client(Session session, EmbeddedChannel channel, ServerGamePacketListenerImpl connection) {
            this.session = session;
            this.channel = channel;
            this.connection = connection;
        }

        /** Everything about events since the last call, with the tick in which it was sent. */
        private final List<String> received = new ArrayList<>();

        /** Must be called in each tick, to know when something was sent. */
        void read() {
            for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
                if (message instanceof ClientboundCustomPayloadPacket packet
                        && packet.payload() instanceof EventPayload payload) {
                    last = payload.notice().orElse(null);
                    received.add(session.tick + ": "
                            + (last == null
                                    ? "nothing"
                                    : last.type().id() + " " + (last.start() - session.base) + " to "
                                            + (last.end() - session.base)));
                }
            }
        }

        List<String> receive() {
            List<String> result = List.copyOf(received);
            received.clear();
            return result;
        }

        void assertReceived(String when, String... expected) {
            session.helper.assertValueEqual(receive(), List.of(expected), "sent " + when);
        }

        void travel(ResourceKey<Level> dimension) {
            ServerLevel level = session.server.getLevel(dimension);
            connection.player.changeDimension(new DimensionTransition(
                    level, new Vec3(0, 100, 0), Vec3.ZERO, 0f, 0f, DimensionTransition.DO_NOTHING));
            session.helper.assertTrue(connection.player.level() == level, "must be in " + dimension.location());
        }

        void respawn() {
            ServerPlayer before = connection.player;
            connection.player = session.server.getPlayerList().respawn(before, false, Entity.RemovalReason.KILLED);
            session.helper.assertTrue(connection.player != before, "respawn must create a new player");
        }
    }

    /**
     * Day 3 of spring with clear weather that is allowed to change, a calendar that runs, and default settings whatever
     * the config files say. On close, also after a failure, it undoes all changes and removes the players.
     */
    private static final class Session implements AutoCloseable {
        private static final Method ADVANCE_WEATHER =
                ObfuscationReflectionHelper.findMethod(ServerLevel.class, "advanceWeatherCycle");
        private static final Method TICK_TIME = ObfuscationReflectionHelper.findMethod(ServerLevel.class, "tickTime");

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerLevel level;
        private final ServerLevelData data;
        private final Deque<Runnable> restore = new ArrayDeque<>();
        private final List<Client> clients = new ArrayList<>();

        /** Ticks since the plan was installed, and the game time back then. */
        private int tick;

        private long base;

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            data = (ServerLevelData) level.getLevelData();
            DimensionDataStorage storage = level.getDataStorage();
            WeatherData plan = WeatherData.of(storage);
            restore.push(() -> storage.set(WeatherData.FILE, plan));
            storage.set(WeatherData.FILE, new WeatherData());

            // Kern notices the end of a frost or blizzard at the end of a tick. Runs after everything else is undone.
            restore.addLast(() -> EventHooks.fireServerTickPost(() -> true, server));
            restore.push(KernCalendar.rememberDay(level));
            boolean frozen = server.tickRateManager().isFrozen();
            restore.push(() -> freeze(frozen));
            long gameTime = level.getGameTime();
            long dayTime = level.getDayTime();
            restore.push(() -> {
                data.setGameTime(gameTime);
                KernCalendar.setDayTime(level, dayTime);
            });
            restoreWeather();
            for (String setting : List.of("calendar.seasonLengthDays", "calendar.pauseWhenEmpty")) {
                restoreLater(KernCalendar.setting(setting));
            }
            // Otherwise, hail would leave ice around the players, who are far away from the test.
            GameRules.BooleanValue loot = level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT);
            boolean drops = loot.get();
            restore.push(() -> loot.set(drops, server));
            loot.set(false, server);
            restoreLater(WetterConfig.WARNING_MINUTES);
            restoreLater(WetterConfig.RAIN);
            WetterConfig.MAXIMUM.values().forEach(this::restoreLater);
            resetPlan();
        }

        private void restoreWeather() {
            GameRules.BooleanValue rule = level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE);
            boolean cycle = rule.get();
            int clear = data.getClearWeatherTime();
            int rain = data.getRainTime();
            int thunder = data.getThunderTime();
            boolean raining = data.isRaining();
            boolean thundering = data.isThundering();
            float rainLevel = level.getRainLevel(1f);
            // The getter would multiply it with the rain.
            float thunderLevel = ObfuscationReflectionHelper.getPrivateValue(Level.class, level, "thunderLevel");
            restore.push(() -> {
                rule.set(cycle, server);
                level.setWeatherParameters(clear, rain, raining, thundering);
                data.setThunderTime(thunder);
                level.setRainLevel(rainLevel);
                level.setThunderLevel(thunderLevel);
            });
        }

        /** Back to the start: day 3 of spring, default settings, clear weather and no events. */
        void resetPlan() {
            KernCalendar.setting("calendar.seasonLengthDays").set(12);
            KernCalendar.setting("calendar.pauseWhenEmpty").set(false);
            WetterConfig.WARNING_MINUTES.set(2);
            WetterConfig.RAIN.set(true);
            WetterConfig.MAXIMUM.values().forEach(setting -> setting.set(setting.getDefault()));
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(true, server);
            level.setWeatherParameters(0, 0, false, false);
            level.setRainLevel(0f);
            level.setThunderLevel(0f);
            level.getDataStorage().set(WeatherData.FILE, new WeatherData());
            setDate("spring", 3);
            install();
        }

        private <T> void restoreLater(ModConfigSpec.ConfigValue<T> setting) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
        }

        /** In memory only. */
        <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            setting.set(value);
        }

        void setDate(String season, int day) {
            runSeasonCommand(season, day);
            SeasonInfo date = ClimateApi.get().season(level);
            helper.assertValueEqual(
                    date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason(),
                    season + " " + day,
                    "date");
        }

        private void runSeasonCommand(String season, int day) {
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set " + season + " " + day);
        }

        long time() {
            return ClimateApi.get().calendarTime(level);
        }

        long gameTime() {
            return level.getGameTime();
        }

        /** With the usual warning, which starts in the given number of ticks. */
        PlannedEvent event(WeatherEvent type, long warning) {
            long start = time() + warning + WARNING;
            return new PlannedEvent(type, time() + warning, start, start + STORM, false);
        }

        PlannedEvent storm(long warning) {
            return event(WeatherEvent.THUNDERSTORM, warning);
        }

        /** Replaces the plan of the current season, without rain. The ticks count from here. */
        void install(PlannedEvent... events) {
            WeatherData.of(level.getDataStorage())
                    .setSchedule(new SeasonSchedule(time() / (12 * 24_000), 12, List.of(events)));
            tick = 0;
            base = gameTime();
        }

        SeasonSchedule schedule() {
            return WeatherData.of(level.getDataStorage()).schedule();
        }

        /** What the server does in each tick with weather, time and calendar. */
        void step(int count) {
            for (int i = 0; i < count; i++) {
                tick++;
                if (server.tickRateManager().runsNormally()) {
                    invoke(ADVANCE_WEATHER);
                    invoke(TICK_TIME);
                }
                EventHooks.fireServerTickPost(() -> true, server);
                clients.forEach(Client::read);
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

        Client join() {
            return join(true);
        }

        /** Always with the same names, because NeoForge keeps a list of all it has seen. */
        Client join(boolean withChannel) {
            int number = 0;
            while (server.getPlayerList().getPlayer(profile(number).getId()) != null) {
                number++;
            }
            GameProfile profile = profile(number);
            restore.push(() -> remove(profile.getId()));
            Connection network = new Connection(PacketFlow.SERVERBOUND);
            EmbeddedChannel channel = new EmbeddedChannel(network);
            if (withChannel) {
                NetworkRegistry.configureMockConnection(network);
            }
            CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
            ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation());
            server.getPlayerList().placeNewPlayer(network, player, cookie);
            Client client = new Client(this, channel, player.connection);
            helper.assertTrue(player.level() == level, "must join in the Overworld");
            clients.add(client);
            return client;
        }

        private static GameProfile profile(int number) {
            String name = "warning-test-" + number;
            return new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        }

        void leave(Client client) {
            clients.remove(client);
            remove(client.connection.player.getUUID());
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

        /** Not known to the server, so nothing ticks it. Its folder is deleted afterwards. */
        ServerLevel createDimension() {
            ResourceKey<Level> key = ResourceKey.create(
                    Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("raureif_wetter_gametest", "warned"));
            LevelStorageSource.LevelStorageAccess storage =
                    ObfuscationReflectionHelper.getPrivateValue(MinecraftServer.class, server, "storageSource");
            Path folder = storage.getDimensionPath(key).getParent();
            helper.assertFalse(Files.exists(folder), "left behind by another test: " + folder);
            // The folder for all dimensions of mods may not exist yet either.
            Path created = Files.exists(folder.getParent()) ? folder : folder.getParent();
            restore.push(() -> deleteFolder(created));
            ServerLevel other = new ServerLevel(
                    server,
                    Util.backgroundExecutor(),
                    storage,
                    new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()),
                    key,
                    new LevelStem(level.dimensionTypeRegistration(), level.getChunkSource().getGenerator()),
                    LoggerChunkProgressListener.createCompleted(),
                    false,
                    0,
                    List.of(),
                    false,
                    null);
            restore.push(() -> {
                try {
                    other.close();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
            return other;
        }

        private static void deleteFolder(Path folder) {
            if (!Files.exists(folder)) {
                return;
            }
            try (Stream<Path> files = Files.walk(folder)) {
                for (Path file : files.sorted((a, b) -> b.compareTo(a)).toList()) {
                    Files.delete(file);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        /** @param client who runs it, or null for the console */
        List<Component> run(Client client, String command) {
            List<Component> answers = new ArrayList<>();
            CommandSource output = new CommandSource() {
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
            CommandSourceStack source = client == null
                    ? server.createCommandSourceStack().withLevel(level)
                    : client.connection.player.createCommandSourceStack().withPermission(2);
            server.getCommands().performPrefixedCommand(source.withSource(output), "raureif " + command);
            return answers;
        }

        void runVanilla(String command) {
            server.getCommands()
                    .performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
        }

        void assertAnswer(Client client, String command, Component... expected) {
            // Errors are packed into another component and coloured, so this compares the text.
            helper.assertValueEqual(
                    run(client, command).stream().map(Component::getString).toList(),
                    Arrays.stream(expected).map(Component::getString).toList(),
                    "answer to " + command);
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
