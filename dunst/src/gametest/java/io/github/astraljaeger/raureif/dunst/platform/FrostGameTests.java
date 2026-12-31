package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.domain.Stages;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Smoke against a frost. It must take away cold and never add warmth. */
@GameTestHolder(DunstMod.ID)
@PrefixGameTestTemplate(false)
public final class FrostGameTests {
    private static final String TEMPLATE = "empty";
    private static final double CLOSE = 0.001;

    private FrostGameTests() {}

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void smokeKeepsOutAFrost(GameTestHelper helper) {
        for (float cold : new float[] {-8, -3}) {
            try (AirSession session = new AirSession(helper)) {
                BlockPos pos = session.at(8, 0, 8);
                float usual = session.temperature(pos);
                float usualNow = ClimateApi.get().temperature(session.level, pos);
                for (int smoke : new int[] {50, 200, 2_000}) {
                    session.setSmoke(smoke);
                    SmokeGameTests.assertClose(helper, session.temperature(pos), usual, 0, "without a frost, smoke " + smoke);
                }
                TestConditions.frost = cold;
                session.step(1);
                double[][] expected = {{0, 1}, {30, 1}, {50, 0.5}, {200, 0}, {2_000, 0}};
                for (double[] place : expected) {
                    session.setSmoke(0);
                    session.setSmoke(place[0]);
                    double degrees = usual + cold * place[1];
                    SmokeGameTests.assertClose(helper, session.temperature(pos), degrees, CLOSE, "by day, smoke " + place[0]);
                    SmokeGameTests.assertClose(
                            helper,
                            ClimateApi.get().temperature(session.level, pos),
                            usualNow + cold * place[1],
                            CLOSE,
                            "now, smoke " + place[0]);
                }
                // Two at once: both are kept out, and not more.
                TestConditions.secondFrost = -5;
                session.step(1);
                SmokeGameTests.assertClose(helper, session.temperature(pos), usual, CLOSE, "two frosts");
                TestConditions.secondFrost = 20; // a pack may choose something strange
                session.step(1);
                SmokeGameTests.assertClose(helper, session.temperature(pos), usual + cold + 20, CLOSE, "warm all in all");
                TestConditions.secondFrost = 0;
                // Right after its end, before Kern has noticed it.
                TestConditions.frost = 0;
                SmokeGameTests.assertClose(helper, session.temperature(pos), usual, CLOSE, "in the tick of its end");
                session.step(1);
                SmokeGameTests.assertClose(helper, session.temperature(pos), usual, 0, "after it");
                TestConditions.frost = cold;
                session.step(1);
                session.override(DunstConfig.FROST, false);
                SmokeGameTests.assertClose(helper, session.temperature(pos), usual + cold, CLOSE, "switched off");
            }
        }
        helper.succeed();
    }

    /** Each side has its own temperature, always the same one, and never more than usual. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void borderOfAChunk(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            float usual = session.temperature(session.at(8, 0, 8));
            session.override(DunstConfig.SPREAD, 0.0);
            session.setSmoke(200);
            TestConditions.frost = -8;
            session.step(1);
            for (int x = 10; x < 22; x++) {
                float expected = x < 16 ? usual : usual - 8;
                SmokeGameTests.assertClose(helper, session.temperature(session.at(x, 0, 8)), expected, CLOSE, "at " + x);
            }
            // Close to a limit, it does not go back and forth.
            session.setSmoke(session.chunk(1, 0), 41);
            float inHaze = session.temperature(session.at(20, 0, 8));
            for (double smoke : new double[] {39, 40.5, 37, 41}) {
                session.setSmoke(session.chunk(1, 0), smoke);
                SmokeGameTests.assertClose(helper, session.temperature(session.at(20, 0, 8)), inHaze, 0, "with " + smoke);
            }
            helper.assertValueEqual(AirRules.INSTANCE.stage(session.level, session.chunk(1, 0)), Stages.HAZE, "stage");
        }
        helper.succeed();
    }

    /** Other conditions, such as a blizzard, are none of its business. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void onlyForFrosts(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            BlockPos pos = session.at(8, 0, 8);
            float usual = session.temperature(pos);
            session.override(DunstConfig.FROSTS, List.of(TestConditions.FROST.toString()));
            session.setSmoke(500);
            TestConditions.secondFrost = -10;
            session.step(1);
            SmokeGameTests.assertClose(helper, session.temperature(pos), usual - 10, CLOSE, "another cold");
            TestConditions.frost = -8;
            session.step(1);
            SmokeGameTests.assertClose(helper, session.temperature(pos), usual - 10, CLOSE, "both");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void commandsShowIt(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            BlockPos pos = session.at(8, 0, 8);
            session.setSmoke(50);
            helper.assertFalse(climate(session, pos).contains("raureif_dunst"), "without a frost: " + climate(session, pos));
            TestConditions.frost = -8;
            session.step(1);
            String climate = climate(session, pos);
            helper.assertTrue(
                    climate.contains("modifiers")
                            && climate.contains("modifier.raureif_dunst.smoke")
                            && climate.contains("literal{+}[siblings=[" + LocalNumbers.exactly(4, 1) + "]]"),
                    "in a frost: " + climate);
            helper.assertTrue(session.report(pos).contains("frost[4]"), "for players: " + session.report(pos));
        }
        helper.succeed();
    }

    private static String climate(AirSession session, BlockPos pos) {
        return session.ask(pos, 2, "raureif climate").stream().map(Component::toString).toList().toString();
    }
}
