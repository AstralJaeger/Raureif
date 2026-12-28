package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.Season;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Runs within one tick and undoes everything, also after a failure. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class UsualTemperatureGameTests {
    private static final int LENGTH = 36;
    private static final long DAY = WorldCalendar.TICKS_PER_DAY;

    private UsualTemperatureGameTests() {}

    @GameTest(template = "empty", batch = "usual_temperature")
    public static void sameAsTheDayItselfButWithoutEvents(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ClimateApi climate = ClimateApi.get();
        WorldCalendar calendar = CalendarData.of(level.getServer()).calendar();
        int length = KernConfig.SEASON_LENGTH.getAsInt();
        CalendarDate date = calendar.date(length);
        long ticks = calendar.elapsedTicks();
        long dayTime = level.getDayTime();
        try {
            KernConfig.SEASON_LENGTH.set(LENGTH);
            level.setDayTime(18_000); // at night, which must not count
            BlockPos low = helper.absolutePos(BlockPos.ZERO);
            for (BlockPos pos : new BlockPos[] {low, low.atY(200)}) {
                calendar.moveTo(new CalendarDate(2, Season.SPRING, 1, LENGTH));
                long start = climate.calendarTime(level);
                float[] expected = new float[4];
                for (int i = 0; i < 4; i++) {
                    expected[i] = climate.usualDayTemperature(level, pos, start + i * 30 * DAY);
                }
                float yearBefore = climate.usualDayTemperature(level, pos, start - 20L * 4 * LENGTH * DAY);
                assertClose(helper, yearBefore, expected[0], "long before the world was created");
                for (int i = 0; i < 4; i++) {
                    int day = i * 30;
                    calendar.moveTo(new CalendarDate(2, Season.values()[day / LENGTH], day % LENGTH + 1, LENGTH));
                    assertClose(helper, climate.dayTemperature(level, pos), expected[i], "on day " + day);
                }
            }
            float usual = climate.usualDayTemperature(level, low, climate.calendarTime(level));
            TestConditions.COLD.behaviour = new ClimateCondition() {
                @Override
                public boolean isActive(ServerLevel where) {
                    return where.dimension() == Level.OVERWORLD;
                }

                @Override
                public float offset(ServerLevel where, BlockPos pos) {
                    return -10f;
                }
            };
            EventHooks.fireServerTickPost(() -> true, level.getServer());
            assertClose(helper, climate.dayTemperature(level, low), usual - 10, "now, during an event");
            assertClose(
                    helper,
                    climate.usualDayTemperature(level, low, climate.calendarTime(level)),
                    usual,
                    "usually, during an event");
            ServerLevel nether = level.getServer().getLevel(Level.NETHER);
            assertClose(
                    helper,
                    climate.usualDayTemperature(nether, low, 0),
                    climate.usualDayTemperature(nether, low, 72 * DAY),
                    "in the Nether");
        } finally {
            KernConfig.SEASON_LENGTH.set(length);
            calendar.moveTo(date);
            while (calendar.elapsedTicks() < ticks) {
                calendar.advance();
            }
            level.setDayTime(dayTime);
            TestConditions.COLD.reset();
            EventHooks.fireServerTickPost(() -> true, level.getServer()); // ends the condition
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "usual_temperature")
    public static void nightsAreColderWhereThereAreSeasons(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        ClimateApi climate = ClimateApi.get();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        long dayTime = level.getDayTime();
        try {
            long now = climate.calendarTime(level);
            for (int time : new int[] {0, 12_999, 13_000, 22_999, 23_000, 6 * 24_000 + 18_000}) {
                level.setDayTime(time);
                boolean night = time % 24_000 >= 13_000 && time % 24_000 < 23_000;
                helper.assertValueEqual(climate.isNight(level), night, "night at " + time);
                // Without an event, the usual temperature is the current one.
                assertClose(
                        helper,
                        climate.temperature(level, pos),
                        night
                                ? climate.usualNightTemperature(level, pos, now)
                                : climate.usualDayTemperature(level, pos, now),
                        "at " + time);
                helper.assertFalse(climate.isNight(nether), "night in the Nether at " + time);
            }
            assertClose(
                    helper,
                    climate.usualNightTemperature(level, pos, now + 50 * DAY),
                    climate.usualDayTemperature(level, pos, now + 50 * DAY) - 6,
                    "at night on another date");
            assertClose(
                    helper,
                    climate.usualNightTemperature(nether, pos, now),
                    climate.usualDayTemperature(nether, pos, now),
                    "in the Nether");
        } finally {
            level.setDayTime(dayTime);
        }
        helper.succeed();
    }

    private static void assertClose(GameTestHelper helper, float actual, float expected, String when) {
        helper.assertTrue(Math.abs(actual - expected) < 0.02f, when + ": " + actual + ", not " + expected);
    }
}
