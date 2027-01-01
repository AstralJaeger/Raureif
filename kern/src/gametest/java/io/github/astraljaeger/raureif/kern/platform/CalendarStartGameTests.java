package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.Season;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.IOUtilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The day on which a new world starts. Uses a folder of its own as the world. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class CalendarStartGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "calendar_start";
    private static final long DAY = 24_000;

    private CalendarStartGameTests() {}

    /** With the default, everything is as before there was a setting. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void newWorldStartsOnTheDayOfTheSetting(GameTestHelper helper) {
        helper.assertValueEqual(KernConfig.START_DAY.getDefault(), 1, "default");
        try (World world = new World(helper)) {
            assertStart(helper, world, 1, Season.SPRING, 1);
            assertStart(helper, world, 19, Season.SPRING, 19);
            assertStart(helper, world, 40, Season.SUMMER, 4);
            assertStart(helper, world, 145 + 18, Season.SPRING, 19);
        }
        helper.succeed();
    }

    private static void assertStart(GameTestHelper helper, World world, int startDay, Season season, int day) {
        KernConfig.START_DAY.set(startDay);
        CalendarData data = world.load();
        helper.assertValueEqual(
                data.calendar().date(36), new CalendarDate(1, season, day, 36), "date with startDay " + startDay);
        helper.assertValueEqual(data.startTicks(), data.calendar().elapsedTicks(), "start with startDay " + startDay);
        helper.assertFalse(data.isDirty(), "before anyone has joined, the setting can still be changed");
    }

    /** Neither a new value nor a new season length moves a world that has a calendar, or its start. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void existingWorldKeepsItsDate(GameTestHelper helper) throws IOException {
        try (World world = new World(helper)) {
            // As saved by a version without the setting
            CompoundTag old = new CompoundTag();
            old.putInt("format", 1);
            old.putLong("elapsed_ticks", 5 * DAY + 7);
            for (CompoundTag saved : List.of(old, world.save(world.load(), 5 * DAY + 7))) {
                world.write(saved);
                KernConfig.START_DAY.set(19);
                CalendarData data = world.load();
                helper.assertValueEqual(data.calendar().elapsedTicks(), 5 * DAY + 7, "time of an old world");
                helper.assertValueEqual(data.startTicks(), 0L, "start of an old world");
            }
            Files.delete(world.file);

            CalendarData fresh = world.load();
            world.write(world.save(fresh, 30));
            KernConfig.START_DAY.set(100);
            KernConfig.SEASON_LENGTH.set(12);
            CalendarData data = world.load();
            helper.assertValueEqual(data.calendar().elapsedTicks(), 18 * DAY + 30, "time after a restart");
            helper.assertValueEqual(data.startTicks(), 18 * DAY, "start after a restart");
        }
        helper.succeed();
    }

    /** A time near the largest number would stop the server in every tick, and a missing one would silently become day 1. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aDamagedCalendarStartsAgain(GameTestHelper helper) throws IOException {
        try (World world = new World(helper)) {
            KernConfig.START_DAY.set(19);
            CompoundTag good = world.save(world.load(), 7);
            helper.assertValueEqual(good.getLong("elapsed_ticks"), 18 * DAY + 7, "the test needs a good one");
            List<Consumer<CompoundTag>> damages = List.of(
                    tag -> tag.putInt("format", 2),
                    tag -> tag.remove("format"),
                    tag -> tag.remove("elapsed_ticks"),
                    tag -> tag.putString("elapsed_ticks", "5"),
                    tag -> tag.putLong("elapsed_ticks", -5),
                    tag -> tag.putLong("elapsed_ticks", Long.MAX_VALUE),
                    tag -> tag.putLong("start_ticks", Long.MAX_VALUE));
            for (Consumer<CompoundTag> damage : damages) {
                CompoundTag tag = good.copy();
                damage.accept(tag);
                world.write(tag);
                helper.assertValueEqual(world.load().calendar().elapsedTicks(), 18 * DAY, "time after " + tag);
            }
            good.putLong("elapsed_ticks", WorldCalendar.LATEST);
            world.write(good);
            WorldCalendar latest = world.load().calendar();
            latest.advance();
            helper.assertTrue(latest.date(1_000).year() > 1_000_000, "the latest time: " + latest.date(1_000));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void otherModsSeeTheStart(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        DimensionDataStorage storage = level.getServer().overworld().getDataStorage();
        CalendarData running = CalendarData.of(storage);
        try (World world = new World(helper)) {
            KernConfig.START_DAY.set(19);
            storage.set("raureif_kern_calendar", world.load());
            helper.assertValueEqual(ClimateApi.get().calendarStart(level), 18 * DAY, "start");
            CalendarData.of(storage).calendar().advance();
            helper.assertValueEqual(ClimateApi.get().calendarStart(level), 18 * DAY, "start, a tick later");
            helper.assertValueEqual(ClimateApi.get().calendarTime(level), 18 * DAY + 1, "time, a tick later");
            OtherSeasonMods.setInstalled(List.of("sereneseasons"));
            helper.assertValueEqual(ClimateApi.get().calendarStart(level), 0L, "while switched off");
        } finally {
            OtherSeasonMods.setInstalled(List.of());
            storage.set("raureif_kern_calendar", running);
        }
        helper.succeed();
    }

    /** With 36 days per season. On close, also after a failure, its folder and the changed settings are gone. */
    private static final class World implements AutoCloseable {
        private final ServerLevel level;
        private final Path folder;
        private final Path file;
        private final int startDay = KernConfig.START_DAY.getAsInt();
        private final int seasonLength = KernConfig.SEASON_LENGTH.getAsInt();

        World(GameTestHelper helper) {
            level = helper.getLevel();
            folder = level.getServer().getWorldPath(LevelResource.ROOT).resolve("raureif_kern_gametest_start");
            file = folder.resolve("raureif_kern_calendar.dat");
            KernConfig.START_DAY.set(1); // in memory only
            KernConfig.SEASON_LENGTH.set(36);
        }

        /** As when the server starts. */
        CalendarData load() {
            CalendarData data = CalendarData.of(
                    new DimensionDataStorage(folder.toFile(), level.getServer().getFixerUpper(), level.registryAccess()));
            IOUtilities.waitUntilIOWorkerComplete(); // another thread looks into the folder, which must not vanish meanwhile
            return data;
        }

        CompoundTag save(CalendarData data, long ticks) {
            for (long i = 0; i < ticks; i++) {
                data.calendar().advance();
            }
            return data.save(new CompoundTag(), level.registryAccess());
        }

        void write(CompoundTag data) throws IOException {
            CompoundTag root = new CompoundTag();
            root.put("data", data);
            Files.createDirectories(folder);
            NbtIo.writeCompressed(root, file);
        }

        @Override
        public void close() {
            KernConfig.START_DAY.set(startDay);
            KernConfig.SEASON_LENGTH.set(seasonLength);
            try {
                Files.deleteIfExists(file);
                Files.deleteIfExists(folder);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
