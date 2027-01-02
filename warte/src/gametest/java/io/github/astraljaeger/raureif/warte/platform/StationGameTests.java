package io.github.astraljaeger.raureif.warte.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Forecast;
import io.github.astraljaeger.raureif.warte.domain.Reach;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** A station under the open sky, with weather that the test decides. */
@GameTestHolder(WarteMod.ID)
@PrefixGameTestTemplate(false)
public final class StationGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "warte_station";

    private StationGameTests() {}

    private record Site(GameTestHelper helper, ServerLevel level, BlockPos pos) implements AutoCloseable {
        static Site build(GameTestHelper helper) {
            BlockPos origin = helper.absolutePos(BlockPos.ZERO);
            Site site = new Site(helper, helper.getLevel(), new ChunkPos(origin).getMiddleBlockPosition(origin.getY() + 20));
            TestWeather.fix(List.of());
            site.level.setBlockAndUpdate(site.pos, WarteMod.STATION.get().defaultBlockState());
            return site;
        }

        StationBlockEntity station() {
            return (StationBlockEntity) level.getBlockEntity(pos);
        }

        BlockState state() {
            return level.getBlockState(pos);
        }

        StationReading look() {
            return station().look(level);
        }

        /** As if it had stood there for so long. */
        void watched(long ticks) {
            station().watchSince(level.getGameTime() - ticks);
        }

        int seasonLength() {
            return ClimateApi.get().season(level).seasonLength();
        }

        void expect(Sign sign, String when) {
            StationReading reading = look();
            helper.assertValueEqual(reading.sign(), sign, "what it knows " + when);
            helper.assertValueEqual(state().getValue(StationBlock.SIGN), sign, "what it shows " + when);
            boolean isDanger = sign == Sign.DANGER;
            helper.assertValueEqual(level.getSignal(pos, Direction.NORTH), isDanger ? 15 : 0, "redstone " + when);
            helper.assertValueEqual(reading.hasSignal(), isDanger, "signal on the page " + when);
        }

        @Override
        public void close() {
            TestWeather.reset();
            for (Direction side : Direction.values()) {
                level.setBlock(pos.relative(side), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void itShowsAndSignalsWhatComes(GameTestHelper helper) {
        try (Site site = Site.build(helper)) {
            ServerLevel level = site.level;
            site.watched(Reach.DAY);
            site.expect(Sign.CALM, "without weather");
            TestWeather.fix(List.of(TestWeather.storm(level, 6_001, true, true)));
            site.expect(Sign.COMING, "before the signal");
            TestWeather.fix(List.of(TestWeather.storm(level, 6_000, true, true)));
            site.expect(Sign.DANGER, "5 minutes before the warning");
            TestWeather.fix(List.of());
            site.expect(Sign.CALM, "when it is called off");
            TestWeather.fix(List.of(TestWeather.storm(level, -14_399, true, true)));
            site.expect(Sign.DANGER, "in its last tick");
            TestWeather.fix(List.of(TestWeather.storm(level, 0, true, false)));
            site.expect(Sign.COMING, "before a harmless storm");
            TestWeather.fix(List.of(TestWeather.storm(level, 0, false, true)));
            site.expect(Sign.CALM, "when it passes by");
            TestWeather.fix(List.of(TestWeather.storm(level, 0, false, true), TestWeather.storm(level, 100, true, true)));
            site.expect(Sign.DANGER, "when only the second one comes here");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void itSeesFartherTheLongerItWatches(GameTestHelper helper) {
        try (Site site = Site.build(helper)) {
            long now = ClimateApi.get().calendarTime(site.level);
            site.look();
            helper.assertValueEqual(TestWeather.asked, now, "a new one only knows what everybody knows");
            site.watched(5_000);
            helper.assertValueEqual(site.look().reach(), 5_000L, "reach after 5,000 ticks");
            helper.assertValueEqual(TestWeather.asked, now + 5_000, "asked after 5,000 ticks");
            long most = Reach.most(site.seasonLength(), false);
            site.watched(100 * Reach.DAY);
            helper.assertValueEqual(site.look().reach(), most, "reach without a barometer");
            helper.assertTrue(site.look().isFarthest(), "it cannot see farther");

            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack barometers = new ItemStack(WarteMod.BAROMETER.get(), 2);
            BlockHitResult hit = new BlockHitResult(site.pos.getCenter(), Direction.NORTH, site.pos, false);
            for (int i = 0; i < 2; i++) {
                site.state().useItemOn(barometers, site.level, player, InteractionHand.MAIN_HAND, hit);
                helper.assertValueEqual(barometers.getCount(), 1, "only one fits");
            }
            helper.assertValueEqual(site.look().reach(), Reach.most(site.seasonLength(), true), "reach with a barometer");

            site.watched(-1_000);
            helper.assertValueEqual(site.look().reach(), 0L, "in a world that was copied");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void aRoofBlindsIt(GameTestHelper helper) {
        try (Site site = Site.build(helper)) {
            TestWeather.fix(List.of(TestWeather.storm(site.level, 0, true, true)));
            site.watched(10_000);
            site.expect(Sign.DANGER, "under the open sky");
            site.level.setBlockAndUpdate(site.pos.above(), Blocks.GLASS.defaultBlockState());
            site.expect(Sign.BLIND, "under glass");
            helper.assertTrue(site.look().status() == StationReading.Status.ROOF, "it says why");
            site.level.setBlockAndUpdate(site.pos.above(), Blocks.AIR.defaultBlockState());
            helper.assertValueEqual(site.look().reach(), 0L, "it has to begin again");
        }
        helper.succeed();
    }

    /** That is not the fault of the player, so the station does not forget how long it has watched. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void withoutWeatherItIsBlind(GameTestHelper helper) {
        try (Site site = Site.build(helper)) {
            site.watched(10_000);
            TestWeather.fix(null);
            site.expect(Sign.BLIND, "in a dimension without weather");
            helper.assertTrue(site.look().status() == StationReading.Status.NO_WEATHER, "it says why");
            Weather.isKnown = () -> false;
            site.expect(Sign.BLIND, "without a mod that plans the weather");
            helper.assertTrue(site.look().status() == StationReading.Status.UNKNOWN, "it says why");
            TestWeather.fix(List.of());
            helper.assertValueEqual(site.look().reach(), 10_000L, "reach afterwards");
        }
        helper.succeed();
    }

    /** As with its chunk: only what is saved stays. */
    static void reload(ServerLevel level, BlockPos pos) {
        var saved = level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess());
        level.removeBlockEntity(pos);
        level.setBlockEntity(BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess()));
    }

    /** From the first tick on, by itself. A chunk that is loaded again must not ring again. */
    @GameTest(template = TEMPLATE, batch = "warte_bell", skyAccess = true, timeoutTicks = 3_000)
    public static void aBellRingsOnceForEachDanger(GameTestHelper helper) {
        Site site = Site.build(helper);
        ServerLevel level = site.level;
        BlockPos bell = site.pos.east();
        level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        BlockPos repeater = site.pos.west();
        BlockPos farBell = repeater.west();
        level.setBlockAndUpdate(repeater.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(repeater, Blocks.REPEATER.defaultBlockState().setValue(RepeaterBlock.FACING, Direction.EAST));
        level.setBlockAndUpdate(farBell, Blocks.BELL.defaultBlockState());
        int[] strokes = new int[1];
        int[] farStrokes = new int[1];
        Consumer<VanillaGameEvent> count = event -> {
            if (event.getVanillaEvent().value() == GameEvent.BLOCK_CHANGE.value()) {
                BlockPos rings = BlockPos.containing(event.getEventPosition());
                strokes[0] += rings.equals(bell) ? 1 : 0;
                farStrokes[0] += rings.equals(farBell) ? 1 : 0;
            }
        };
        NeoForge.EVENT_BUS.addListener(VanillaGameEvent.class, count);
        Runnable cleanUp = () -> {
            NeoForge.EVENT_BUS.unregister(count);
            for (BlockPos pos : List.of(farBell, repeater, repeater.below())) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            site.close();
        };
        AfterFailure.run(helper, cleanUp);
        List<Forecast> danger = List.of(TestWeather.storm(level, 0, true, true));
        List<Forecast> another = List.of(TestWeather.storm(level, 100, true, true));
        helper.startSequence()
                // In the next tick. But a test before may have had a station in the same place, and then it takes over its next look.
                .thenWaitUntil(() -> helper.assertValueEqual(
                        site.state().getValue(StationBlock.SIGN), Sign.CALM, "it has to look by itself"))
                .thenExecuteAfter(4, () -> TestWeather.fix(danger))
                .thenExecuteAfter(StationBlock.PAUSE, () -> helper.assertValueEqual(strokes[0], 1, "strokes at first"))
                .thenExecuteAfter(2 * StationBlock.PAUSE, () -> {
                    helper.assertValueEqual(strokes[0], 1, "strokes while the signal stays on");
                    reload(level, site.pos);
                })
                .thenExecuteAfter(StationBlock.PAUSE, () -> {
                    helper.assertValueEqual(strokes[0], 1, "strokes after loading");
                    helper.assertTrue(site.look().reach() > 3 * StationBlock.PAUSE, "it still knows since when it watches");
                    reload(level, site.pos);
                    TestWeather.fix(another);
                })
                .thenExecuteAfter(2 * StationBlock.PAUSE, () -> {
                    helper.assertValueEqual(strokes[0], 2, "strokes for a danger that came while it was not loaded");
                    helper.assertValueEqual(farStrokes[0], 2, "the same behind a repeater");
                    helper.assertValueEqual(site.state().getValue(StationBlock.SIGN), Sign.DANGER, "the signal is on again");
                })
                .thenExecuteAfter(2 * StationBlock.PAUSE, () -> {
                    helper.assertValueEqual(strokes[0], 2, "strokes while that one goes on");
                    TestWeather.fix(List.of());
                })
                .thenExecuteAfter(StationBlock.PAUSE, () -> {
                    helper.assertValueEqual(strokes[0], 2, "strokes when it is over");
                    TestWeather.fix(danger);
                })
                .thenExecuteAfter(StationBlock.PAUSE, () -> {
                    helper.assertValueEqual(strokes[0], 3, "strokes for the next danger");
                    helper.assertValueEqual(farStrokes[0], 3, "all strokes behind a repeater");
                    cleanUp.run();
                })
                .thenSucceed();
    }

    // The page

    private static List<String> keys(List<Component> lines) {
        return lines.stream()
                .map(line -> ((TranslatableContents) line.getContents()).getKey().replace("screen.raureif_warte.", ""))
                .toList();
    }

    /** Its picture, its marks and its lines. */
    private static String describe(StationPage.Day day) {
        return day.picture().getPath().replace("sky/", "")
                + (day.isHazy() ? " hazy" : "")
                + (day.passesBy() ? " passes" : "")
                + (day.hasMore() ? " more" : "")
                + " " + keys(day.lines());
    }

    private static void assertDays(GameTestHelper helper, StationPage page, String when, String... days) {
        helper.assertValueEqual(page.days().stream().map(StationGameTests::describe).toList(), List.of(days), "days, " + when);
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void thePageSaysNoMoreThanItShould(GameTestHelper helper) {
        try (Site site = Site.build(helper)) {
            ServerLevel level = site.level;
            long toMorning = Reach.DAY - Math.floorMod(level.getDayTime(), Reach.DAY);
            site.look();
            StationPage page = StationPage.of(site.look());
            assertDays(helper, page, "a new one", "fogged [fog, learning]", "fogged [fog, learning]", "fogged [fog, learning]");
            helper.assertValueEqual(keys(page.sight()), List.of("reach", "learning"), "sight of a new one");

            site.watched(100 * Reach.DAY);
            page = StationPage.of(site.look());
            helper.assertValueEqual(keys(page.sight()), List.of("reach", "barometer"), "sight without a barometer");
            helper.assertValueEqual(describe(page.days().get(0)), "calm [calm]", "today without a barometer");
            helper.assertValueEqual(describe(page.days().get(2)), "fogged [fog, barometer]", "the day after without a barometer");

            level.setBlockAndUpdate(site.pos, site.state().setValue(StationBlock.BAROMETER, true));
            page = StationPage.of(site.look());
            assertDays(helper, page, "nothing in sight", "calm [calm]", "calm [calm]", "calm [calm]");
            helper.assertValueEqual(keys(page.sight()), List.of("reach"), "with a barometer");
            helper.assertFalse(page.hasSignal(), "no signal");

            // It starts 2,400 ticks after the warning, and lasts half a day.
            TestWeather.fix(List.of(
                    TestWeather.storm(level, toMorning + Reach.DAY - 2_400, false, true),
                    TestWeather.storm(level, toMorning + Reach.DAY, true, true)));
            page = StationPage.of(site.look());
            assertDays(helper, page, "two in two days", "calm [calm]", "calm [calm]", "storm more [later.storm, later.storm, unsure]");
            helper.assertFalse(page.days().get(2).passesBy(), "the one that comes here is in the picture");
            helper.assertFalse(page.toString().contains(TestWeather.NAME), "no name from farther away");
            helper.assertFalse(page.toString().contains("raureif_warte:test"), "no ID from farther away");

            TestWeather.fix(List.of(
                    TestWeather.storm(level, toMorning + Reach.DAY, true, false), TestWeather.storm(level, toMorning + Reach.DAY + 1, true, false)));
            helper.assertValueEqual(
                    describe(StationPage.of(site.look()).days().get(2)), "storm more [later.storm, unsure]", "nothing is said twice");
            TestWeather.fix(List.of(TestWeather.storm(level, toMorning + 2 * Reach.DAY, true, true)));
            assertDays(helper, StationPage.of(site.look()), "in three days", "calm [calm]", "calm [calm]", "calm [calm]");
            helper.assertValueEqual(site.look().sign(), Sign.CALM, "the mast shows no more than the windows");

            TestWeather.fix(List.of(TestWeather.storm(level, 0, false, true)));
            helper.assertTrue(
                    describe(StationPage.of(site.look()).days().get(toMorning > 2_400 ? 0 : 1))
                            .equals("raureif_warte/test passes [outlook.elsewhere]"),
                    "in another biome");

            TestWeather.fix(List.of(TestWeather.storm(level, -2_400, true, true)));
            page = StationPage.of(site.look());
            helper.assertValueEqual(describe(page.days().getFirst()), "raureif_warte/test [outlook.now]", "while it runs");
            helper.assertTrue(page.days().getFirst().lines().getFirst().getString().contains(TestWeather.NAME), "a name within a day");
            helper.assertTrue(page.hasSignal(), "a signal");
            helper.assertValueEqual(
                    describe(page.days().get(1)),
                    toMorning < 12_000 ? "raureif_warte/test [outlook.goes_on]" : "calm [calm]",
                    "whether it lasts until tomorrow");

            TestWeather.fix(null);
            page = StationPage.of(site.look());
            assertDays(helper, page, "in the End", "no_weather [blind.no_weather]", "no_weather [blind.no_weather]", "no_weather [blind.no_weather]");

            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess(), ConnectionType.NEOFORGE);
            StationPage.STREAM_CODEC.encode(buffer, page);
            helper.assertValueEqual(StationPage.STREAM_CODEC.decode(buffer), page, "what a client gets");
        }
        helper.succeed();
    }

    /** The server saves a player on removal, so the files are deleted afterwards. */
    private static void remove(ServerPlayer player) throws IOException {
        MinecraftServer server = player.server;
        server.getPlayerList().remove(player);
        String id = player.getStringUUID();
        for (Path file : List.of(
                server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat"),
                server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat_old"),
                server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json"),
                server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(id + ".json"))) {
            Files.deleteIfExists(file);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyTheOpenSkyEarnsTheAdvancement(GameTestHelper helper) throws IOException {
        try (Site site = Site.build(helper)) {
            ServerPlayer player = helper.makeMockServerPlayerInLevel();
            var advancement = player.server.getAdvancements().get(ResourceLocation.parse("raureif_warte:raureif/weather_station"));
            site.level.setBlockAndUpdate(site.pos.above(), Blocks.GLASS.defaultBlockState());
            site.state().getBlock().setPlacedBy(site.level, site.pos, site.state(), player, ItemStack.EMPTY);
            boolean isDoneBelowGlass = player.getAdvancements().getOrStartProgress(advancement).isDone();
            site.level.setBlockAndUpdate(site.pos.above(), Blocks.AIR.defaultBlockState());
            site.state().getBlock().setPlacedBy(site.level, site.pos, site.state(), player, ItemStack.EMPTY);
            boolean isDoneOutside = player.getAdvancements().getOrStartProgress(advancement).isDone();
            remove(player);
            helper.assertFalse(isDoneBelowGlass, "below glass");
            helper.assertTrue(isDoneOutside, "under the open sky");
        }
        helper.succeed();
    }

    /** Machines of other mods click on everything, and their players have no client. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void aPlayerWithoutAClientCanClick(GameTestHelper helper) {
        try (Site site = Site.build(helper)) {
            BlockHitResult hit = new BlockHitResult(site.pos.getCenter(), Direction.NORTH, site.pos, false);
            helper.assertTrue(
                    site.state().useWithoutItem(site.level, FakePlayerFactory.getMinecraft(site.level), hit).consumesAction(), "click");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theBarometerComesBack(GameTestHelper helper) {
        BlockState state = WarteMod.STATION.get().defaultBlockState();
        for (boolean hasBarometer : new boolean[] {false, true}) {
            List<ItemStack> drops = Block.getDrops(
                    state.setValue(StationBlock.BAROMETER, hasBarometer), helper.getLevel(), helper.absolutePos(BlockPos.ZERO), null);
            helper.assertTrue(drops.getFirst().is(WarteMod.STATION_ITEM), "drops " + drops);
            helper.assertValueEqual(drops.size(), hasBarometer ? 2 : 1, "drops");
            helper.assertTrue(!hasBarometer || drops.get(1).is(WarteMod.BAROMETER), "drops " + drops);
        }
        helper.succeed();
    }
}
