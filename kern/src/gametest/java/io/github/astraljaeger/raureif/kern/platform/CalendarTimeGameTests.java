package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Runs within one tick, and restores calendar, settings and time afterwards, also after a failure. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class CalendarTimeGameTests {
    private CalendarTimeGameTests() {}

    /** Whatever the config file of the test world says. The README and the numbers in Wetter are made for it. */
    @GameTest(template = "empty")
    public static void seasonHas36DaysByDefault(GameTestHelper helper) {
        helper.assertValueEqual(KernConfig.SEASON_LENGTH.getDefault(), 36, "default days per season");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "calendar_time")
    public static void calendarTimeKeepsItsPromises(GameTestHelper helper) {
        ClimateApi climate = ClimateApi.get();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        WorldCalendar calendar = CalendarData.of(server).calendar();
        long previousTicks = calendar.elapsedTicks();
        int previousLength = KernConfig.SEASON_LENGTH.getAsInt();
        boolean previousPause = KernConfig.PAUSE_WHEN_EMPTY.getAsBoolean();
        boolean previouslyFrozen = server.tickRateManager().isFrozen();
        long previousDayTime = level.getDayTime();
        try {
            KernConfig.SEASON_LENGTH.set(12);
            KernConfig.PAUSE_WHEN_EMPTY.set(false);
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withSuppressedOutput(), "raureif season set summer 3");
            long year = (climate.season(level).year() - 1) * 48;
            long day = (year + 12 + 2) * 24_000;
            helper.assertValueEqual(climate.calendarTime(level), day, "start of summer day 3");
            tick(server, 100);
            helper.assertValueEqual(climate.calendarTime(level), day + 100, "after 100 ticks");
            helper.assertValueEqual(
                    climate.calendarTime(server.getLevel(Level.NETHER)), day + 100, "in the Nether");

            level.setDayTime(level.getDayTime() + 10_000);
            helper.assertValueEqual(climate.calendarTime(level), day + 100, "after sleeping");

            server.tickRateManager().setFrozen(true);
            server.tickRateManager().tick(); // applies it
            tick(server, 5);
            helper.assertValueEqual(climate.calendarTime(level), day + 100, "while frozen");
            server.tickRateManager().setFrozen(false);
            server.tickRateManager().tick();

            KernConfig.PAUSE_WHEN_EMPTY.set(true);
            tick(server, 5);
            helper.assertValueEqual(climate.calendarTime(level), day + 100, "without players");

            KernConfig.SEASON_LENGTH.set(7);
            SeasonInfo date = climate.season(level);
            helper.assertValueEqual(climate.calendarTime(level), day + 100, "with a new season length");
            long seasons = (date.year() - 1) * 4 + List.of(Season.values()).indexOf(date.season());
            helper.assertValueEqual(
                    (seasons * 7 + date.dayOfSeason() - 1) * 24_000, day, "the date is made from the time");

            OtherSeasonMods.setInstalled(List.of("sereneseasons"));
            helper.assertValueEqual(climate.calendarTime(level), 0L, "while switched off");
        } finally {
            OtherSeasonMods.setInstalled(List.of());
            server.tickRateManager().setFrozen(previouslyFrozen);
            server.tickRateManager().tick();
            KernConfig.SEASON_LENGTH.set(previousLength);
            KernConfig.PAUSE_WHEN_EMPTY.set(previousPause);
            level.setDayTime(previousDayTime);
            calendar.moveTo(new WorldCalendar(previousTicks).date(previousLength));
            while (calendar.elapsedTicks() < previousTicks) {
                calendar.advance();
            }
        }
        helper.succeed();
    }

    private static void tick(MinecraftServer server, int count) {
        for (int i = 0; i < count; i++) {
            EventHooks.fireServerTickPost(() -> true, server);
        }
    }
}
