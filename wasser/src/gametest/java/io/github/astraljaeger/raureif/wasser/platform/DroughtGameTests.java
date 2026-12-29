package io.github.astraljaeger.raureif.wasser.platform;

import static io.github.astraljaeger.raureif.wasser.platform.WaterSession.DAY;

import io.github.astraljaeger.raureif.wasser.api.DroughtEndedEvent;
import io.github.astraljaeger.raureif.wasser.api.DroughtStartingEvent;
import io.github.astraljaeger.raureif.wasser.api.WaterApi;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** When there is a drought without any other feature mod, and what it does. */
@GameTestHolder(WasserMod.ID)
@PrefixGameTestTemplate(false)
public final class DroughtGameTests {
    private static final String TEMPLATE = "empty";
    private static final int FOUR_DAYS = (int) (4 * DAY);

    private DroughtGameTests() {}

    /** The calendar runs along, so this is what players see with vanilla weather. */
    @GameTest(template = TEMPLATE)
    public static void startsAfterFourDryDaysInSummer(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            List<String> events = listen(session);
            session.command("raureif season set summer 10");
            session.setRain(true);
            session.step(100);
            session.setRain(false);
            session.step(FOUR_DAYS - 100);
            helper.assertFalse(session.isDrought(), "just before four days");
            session.step(200);
            helper.assertTrue(session.isDrought(), "after four days");
            helper.assertTrue(WaterApi.get().isDrought(session.level), "in the API");
            ServerLevel nether = session.server.getLevel(Level.NETHER);
            helper.assertFalse(WaterApi.get().isDrought(nether), "in the Nether");
            session.setRain(true);
            session.step(40);
            helper.assertFalse(session.isDrought(), "in the rain");
            helper.assertValueEqual(events, List.of("start", "end by rain"), "events");
        }
        helper.succeed();
    }

    private static List<String> listen(WaterSession session) {
        List<String> events = new ArrayList<>();
        session.listen(DroughtStartingEvent.class, event -> events.add("start"));
        session.listen(DroughtEndedEvent.class, event -> events.add(event.isByRain() ? "end by rain" : "end"));
        return events;
    }

    /** A command moves the date, but the days without rain are still those that have really passed. */
    @GameTest(template = TEMPLATE)
    public static void dateSetByCommand(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            List<String> events = listen(session);
            session.command("raureif season set spring 10");
            session.step(FOUR_DAYS + 200);
            helper.assertFalse(session.isDrought(), "in spring");
            session.command("raureif season set summer 1");
            session.step(40);
            helper.assertTrue(session.isDrought(), "in summer, after the same dry days");
            session.command("raureif season set summer 20");
            session.step(40);
            helper.assertTrue(session.isDrought(), "another day in summer");
            session.command("raureif season set fall 1");
            session.step(40);
            helper.assertFalse(session.isDrought(), "in fall");
            helper.assertValueEqual(events, List.of("start", "end"), "events");

            session.setRain(true);
            session.step(40);
            session.setRain(false);
            session.command("raureif season set summer 30");
            session.step(200);
            helper.assertFalse(session.isDrought(), "a jump over many days is no dry time");
        }
        helper.succeed();
    }

    /** With the weather stopped, nobody waits for rain. Only a heat of another mod still counts, as long as it lasts. */
    @GameTest(template = TEMPLATE)
    public static void rainSwitchedOff(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            session.rule(GameRules.RULE_WEATHER_CYCLE, false);
            session.command("raureif season set summer 1");
            session.step(2 * FOUR_DAYS);
            helper.assertFalse(session.isDrought(), "it can never rain");
            TestConditions.hot = true;
            session.step(60);
            helper.assertTrue(session.isDrought(), "in the heat");
            TestConditions.hot = false;
            session.step(60);
            helper.assertFalse(session.isDrought(), "after the heat");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void settingsAndOtherMods(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            session.override(WasserConfig.DRY_DAYS, 1);
            session.command("raureif season set summer 1");
            session.step((int) DAY + 200);
            helper.assertTrue(session.isDrought(), "after one day");
            session.override(WasserConfig.DROUGHT, false);
            session.step(40);
            helper.assertFalse(session.isDrought(), "switched off");
            session.setRain(true);
            session.step(40);
            session.setRain(false);
            session.override(WasserConfig.DROUGHT, true);
            session.listen(DroughtStartingEvent.class, event -> event.setCanceled(true));
            session.step((int) DAY + 400);
            helper.assertFalse(session.isDrought(), "called off by another mod");
        }
        helper.succeed();
    }

    /** What is left can be used, but nothing comes back. With the strict setting, nothing renews at all. */
    @GameTest(template = TEMPLATE)
    public static void whatADroughtDoes(GameTestHelper helper) {
        for (boolean strict : new boolean[] {false, true}) {
            try (WaterSession session = new WaterSession(helper)) {
                session.override(WasserConfig.DROUGHT_STOPS_SOURCES, strict);
                BlockPos corner = session.at(6, -1, 6);
                session.pool(corner, corner.offset(1, 0, 1));
                session.use(100);
                TestConditions.hot = true;
                session.step(60);
                double left = session.left();
                session.step(2_400);
                helper.assertValueEqual(session.left(), left, "nothing comes back");
                session.take(corner);
                session.flow();
                helper.assertValueEqual(session.isSource(corner), !strict, "renews, strict " + strict);
                helper.assertValueEqual(
                        WaterApi.get().canSourceForm(session.level, corner), !strict, "in the API, strict " + strict);
                session.step(2_400);
                session.flow();
                helper.assertValueEqual(session.isSource(corner), !strict, "later, strict " + strict);
                TestConditions.hot = false;
                session.setRain(true);
                session.step(60);
                session.flow();
                helper.assertTrue(session.isSource(corner), "in the rain, strict " + strict);
                helper.assertTrue(session.left() > 99, "at the usual price: " + session.left());
            }
        }
        // The chunk has not changed while its holes wait, so the game must not save it again.
        try (WaterSession session = new WaterSession(helper)) {
            session.override(WasserConfig.DROUGHT_STOPS_SOURCES, true);
            BlockPos corner = session.at(6, -1, 6);
            session.pool(corner, corner.offset(1, 0, 1));
            session.use(100);
            TestConditions.hot = true;
            session.step(60);
            session.take(corner);
            session.flow();
            helper.assertTrue(session.chunkAt(corner).getData(ChunkWater.TYPE).isWaiting(), "the hole waits");
            session.chunkAt(corner).setUnsaved(false);
            session.step(200);
            helper.assertFalse(session.chunkAt(corner).isUnsaved(), "nothing to save");
        }
        // Also in a chunk that nobody has used before.
        try (WaterSession session = new WaterSession(helper)) {
            session.override(WasserConfig.DROUGHT_STOPS_SOURCES, true);
            BlockPos corner = session.at(6, -1, 6);
            session.pool(corner, corner.offset(1, 0, 1));
            TestConditions.hot = true;
            session.step(60);
            session.take(corner);
            session.flow();
            helper.assertFalse(session.isSource(corner), "in an untouched chunk");
        }
        // In a cellar, nobody notices it.
        try (WaterSession session = new WaterSession(helper, 30)) {
            session.override(WasserConfig.DROUGHT_STOPS_SOURCES, true);
            BlockPos corner = session.at(6, -1, 6);
            session.pool(corner, corner.offset(1, 0, 1));
            TestConditions.hot = true;
            session.step(60);
            session.take(corner);
            session.flow();
            helper.assertTrue(session.isSource(corner), "below y = 40");
        }
        helper.succeed();
    }

    /** Each player hears of it once, also after joining or travelling. */
    @GameTest(template = TEMPLATE)
    public static void playersAreTold(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            ServerPlayer player = session.join(session.at(8, 0, 8));
            session.step(60);
            helper.assertValueEqual(session.sent(player), List.of(), "without a drought");
            TestConditions.hot = true;
            session.step(200);
            helper.assertValueEqual(session.sent(player), List.of(new DroughtPayload(true)), "when it starts");
            ServerPlayer late = session.join(session.at(8, 0, 8));
            session.step(200);
            helper.assertValueEqual(session.sent(late), List.of(new DroughtPayload(true)), "after joining");
            List<String> events = listen(session);
            session.override(WasserConfig.LIMITED, false);
            session.step(60);
            helper.assertValueEqual(session.sent(player), List.of(new DroughtPayload(false)), "when it does not matter");
            helper.assertValueEqual(events, List.of("end"), "other mods hear of it too");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void rainAtLast(GameTestHelper helper) {
        for (String place : List.of("open", "roof", "no drought", "ended without rain", "too late")) {
            try (WaterSession session = new WaterSession(helper)) {
                // Otherwise it could snow so high up, next to Wetter.
                session.command("raureif season set summer 19");
                BlockPos pos = session.at(8, 0, 8);
                ServerPlayer player = place.equals("too late") ? null : session.join(pos);
                if (place.equals("roof")) {
                    session.set(pos.above(4), Blocks.GLASS.defaultBlockState());
                }
                TestConditions.hot = !place.equals("no drought");
                session.step(60);
                TestConditions.hot = false;
                if (place.equals("ended without rain")) {
                    session.override(WasserConfig.DROUGHT, false);
                    session.step(60);
                }
                session.setRain(true);
                session.step(60);
                if (player == null) {
                    ServerLevelData data = (ServerLevelData) session.level.getLevelData();
                    long time = data.getGameTime();
                    session.later(() -> data.setGameTime(time));
                    data.setGameTime(time + 1_300);
                    player = session.join(pos);
                    session.step(60);
                }
                helper.assertValueEqual(
                        TestAdvancements.done(player).contains("wasser rain_at_last"), place.equals("open"), place);
            }
        }
        helper.succeed();
    }
}
