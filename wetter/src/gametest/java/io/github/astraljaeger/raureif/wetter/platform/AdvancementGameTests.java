package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.api.WeatherStartedEvent;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Advancements for weather events and for a greenhouse. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class AdvancementGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "advancements";

    private AdvancementGameTests() {}

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void allAreInTheTab(GameTestHelper helper) {
        TestAdvancements.assertShown(
                helper,
                WetterMod.ID,
                Set.of(
                        "wetter hail", "wetter late_frost", "wetter early_frost", "wetter heatwave", "wetter blizzard",
                        "wetter thunderstorm", "wetter greenhouse"),
                Set.of("wetter greenhouse"));
        helper.succeed();
    }

    private static void assertDone(EventSession session, ServerPlayer player, String when, String... names) {
        Set<String> expected = new TreeSet<>();
        for (String name : names) {
            expected.add("wetter " + name);
        }
        Set<String> done = TestAdvancements.done(player);
        done.removeIf(name -> !name.startsWith("wetter "));
        session.helper.assertValueEqual(done, expected, "advancements " + when);
    }

    /** The event is running, and it is as cold as it has to be. */
    private static EventSession during(GameTestHelper helper, WeatherEvent type) {
        EventSession session = new EventSession(helper);
        session.setBiome(Biomes.PLAINS);
        session.begin(type, 2_400);
        TestClimate.fix(type == WeatherEvent.BLIZZARD ? -5f : 15f);
        return session;
    }

    /** Only while it is running, and only outdoors. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eventsCountOutdoors(GameTestHelper helper) {
        for (WeatherEvent type : WeatherEvent.values()) {
            try (EventSession session = new EventSession(helper)) {
                session.setBiome(Biomes.PLAINS);
                TestClimate.fix(type == WeatherEvent.BLIZZARD ? -5f : 15f);
                ServerPlayer player = session.join(session.at(8, 0, 8));
                session.install(session.event(type, 1, 2_400));
                session.step(EventSession.WARNING);
                assertDone(session, player, "during the warning of " + type.id());
                BlockPos roof = session.at(8, 5, 8);
                session.set(roof, Blocks.GLASS.defaultBlockState());
                session.step(500);
                assertDone(session, player, "below a roof in " + type.id());
                session.set(roof, Blocks.AIR.defaultBlockState());
                session.step(WeatherEventTrigger.INTERVAL);
                assertDone(session, player, "outdoors in " + type.id(), type.id());
            }
        }
        helper.succeed();
    }

    /** Nobody has to be there from the start. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whoCounts(GameTestHelper helper) {
        try (EventSession session = during(helper, WeatherEvent.HEATWAVE)) {
            BlockPos pos = session.at(8, 0, 8);
            ServerPlayer player = session.join(pos);
            player.startSleeping(pos);
            session.step(300);
            assertDone(session, player, "while asleep");
            player.clearSleepingPos();
            player.setGameMode(GameType.SPECTATOR);
            session.step(300);
            assertDone(session, player, "as a spectator");
            player.setGameMode(GameType.SURVIVAL);
            player.setHealth(0);
            session.step(300);
            assertDone(session, player, "when dead");
            player.setHealth(20);
            ServerLevel nether = session.server.getLevel(Level.NETHER);
            player.teleportTo(nether, 0, 100, 0, 0, 0);
            session.step(300);
            assertDone(session, player, "in the Nether");
            player.teleportTo(session.level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
            session.step(WeatherEventTrigger.INTERVAL);
            assertDone(session, player, "in the middle of it", "heatwave");
        }
        helper.succeed();
    }

    /** Where nothing falls, there is nothing to see of hail, a blizzard or a thunderstorm. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void rainHasToReachThePlace(GameTestHelper helper) {
        for (WeatherEvent type : WeatherEvent.values()) {
            boolean dry = type.isFrost() || type == WeatherEvent.HEATWAVE;
            try (EventSession session = during(helper, type)) {
                session.setBiome(Biomes.DESERT);
                ServerPlayer player = session.join(session.at(8, 0, 8));
                session.step(300);
                assertDone(session, player, "in a desert, " + type.id(), dry ? new String[] {type.id()} : new String[0]);
            }
        }
        try (EventSession session = during(helper, WeatherEvent.BLIZZARD)) {
            TestClimate.fix(5f);
            ServerPlayer player = session.join(session.at(8, 0, 8));
            session.step(300);
            assertDone(session, player, "in the cold rain of a blizzard");
        }
        try (EventSession session = during(helper, WeatherEvent.HAIL)) {
            TestClimate.fix(-5f);
            ServerPlayer player = session.join(session.at(8, 0, 8));
            session.step(300);
            assertDone(session, player, "where hail falls as snow");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void commandsDoNotCount(GameTestHelper helper) {
        for (WeatherEvent type : WeatherEvent.values()) {
            try (EventSession session = new EventSession(helper)) {
                session.setBiome(Biomes.PLAINS);
                TestClimate.fix(type == WeatherEvent.BLIZZARD ? -5f : 15f);
                ServerPlayer player = session.join(session.at(8, 0, 8));
                EventSync.INSTANCE.preview(player, type);
                session.step(EventSync.PREVIEW_TICKS + 200);
                assertDone(session, player, "in a preview of " + type.id());
                session.run("raureif event start " + type.id());
                session.step(500);
                helper.assertTrue(
                        WeatherSchedules.INSTANCE.isRunning(session.level, type), "the test needs " + type.id());
                assertDone(session, player, "after a command for " + type.id());
            }
        }
        helper.succeed();
    }

    /** What is left out does not matter. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void conditionsOfEvents(GameTestHelper helper) {
        for (boolean roof : new boolean[] {false, true}) {
            Map<String, Boolean> cases = new LinkedHashMap<>();
            cases.put("{}", true);
            cases.put("{\"event\": \"hail\"}", true);
            cases.put("{\"event\": \"heatwave\"}", false);
            cases.put("{\"sheltered\": true}", roof);
            cases.put("{\"sheltered\": false}", !roof);
            cases.put("{\"player\": {\"location\": {\"dimension\": \"minecraft:the_nether\"}}}", false);
            try (EventSession session = during(helper, WeatherEvent.HAIL)) {
                ServerPlayer player = session.join(session.at(8, 0, 8));
                if (roof) {
                    session.set(session.at(8, 5, 8), Blocks.GLASS.defaultBlockState());
                }
                Map<String, AdvancementHolder> advancements = new LinkedHashMap<>();
                cases.keySet().forEach(conditions -> advancements.put(
                        conditions, TestAdvancements.listen(player, "raureif_wetter:weather_event", conditions)));
                session.step(WeatherEventTrigger.INTERVAL);
                cases.forEach((conditions, expected) -> helper.assertValueEqual(
                        TestAdvancements.isDone(player, advancements.get(conditions)),
                        expected,
                        conditions + (roof ? " below a roof" : " outdoors")));
                helper.assertValueEqual(isExampleDone(player, "watching_hail"), roof, "example of the README");
            }
        }
        helper.succeed();
    }

    private static boolean isExampleDone(ServerPlayer player, String name) {
        return TestAdvancements.isDone(
                player,
                player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("yourpack", name)));
    }

    /** As with a right click. */
    private static void plant(EventSession session, ServerPlayer player) {
        BlockPos soil = session.at(8, 0, 8);
        session.set(soil.above(), Blocks.AIR.defaultBlockState());
        session.set(soil, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE));
        ItemStack seeds = new ItemStack(Items.WHEAT_SEEDS);
        seeds.useOn(new UseOnContext(
                session.level,
                player,
                InteractionHand.MAIN_HAND,
                seeds,
                new BlockHitResult(Vec3.atCenterOf(soil), Direction.UP, soil, false)));
        session.assertBlock(soil.above(), Blocks.WHEAT, "planted crop");
    }

    /** Each condition on its own, in every kind of place. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void greenhouse(GameTestHelper helper) {
        for (int i = 0; i < 16; i++) {
            boolean roof = (i & 1) != 0;
            boolean fire = (i & 2) != 0;
            boolean cold = (i & 4) != 0;
            boolean growth = (i & 8) == 0;
            String name = (roof ? "roof " : "") + (fire ? "fire " : "") + (cold ? "cold " : "") + growth;
            try (EventSession session = new EventSession(helper)) {
                session.override(WetterConfig.GROWTH, growth);
                TestClimate.fix(cold ? 0f : 15f);
                if (roof) {
                    session.set(session.at(8, 6, 8), Blocks.GLASS.defaultBlockState());
                }
                if (fire) {
                    session.set(session.at(4, 1, 8), Blocks.CAMPFIRE.defaultBlockState());
                }
                ServerPlayer player = session.join(session.at(10, 1, 8));
                Map<String, Boolean> cases = new LinkedHashMap<>();
                cases.put("{}", true);
                cases.put("{\"sheltered\": true}", roof);
                cases.put("{\"sheltered\": false}", !roof);
                cases.put("{\"near_heat_source\": true}", fire);
                cases.put("{\"near_heat_source\": false}", !fire);
                cases.put("{\"too_cold_outdoors\": true}", cold && growth);
                cases.put("{\"too_cold_outdoors\": false}", !(cold && growth));
                Map<String, AdvancementHolder> advancements = new LinkedHashMap<>();
                cases.keySet().forEach(conditions -> advancements.put(
                        conditions, TestAdvancements.listen(player, "raureif_wetter:crop_planted", conditions)));
                plant(session, player);
                cases.forEach((conditions, expected) -> helper.assertValueEqual(
                        TestAdvancements.isDone(player, advancements.get(conditions)),
                        expected,
                        conditions + " with " + name));
                boolean all = roof && fire && cold && growth;
                assertDone(session, player, "with " + name, all ? new String[] {"greenhouse"} : new String[0]);
                helper.assertValueEqual(
                        isExampleDone(player, "too_early"), !roof && cold && growth, "example of the README, " + name);
            }
        }
        helper.succeed();
    }

    /** Machines often act in the name of their owner. Villagers and dispensers only set the block. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyPlayersPlant(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            TestClimate.fix(0f);
            session.set(session.at(8, 6, 8), Blocks.GLASS.defaultBlockState());
            session.set(session.at(4, 1, 8), Blocks.CAMPFIRE.defaultBlockState());
            ServerPlayer owner = session.join(session.at(10, 1, 8));
            AdvancementHolder any = TestAdvancements.listen(owner, "raureif_wetter:crop_planted", "{}");
            plant(session, new FakePlayer(session.level, owner.getGameProfile()));
            session.level.setBlockAndUpdate(session.at(8, 1, 8), Blocks.CARROTS.defaultBlockState());
            helper.assertFalse(TestAdvancements.isDone(owner, any), "planted by a machine or a villager");
            // A block that is no crop
            ItemStack stone = new ItemStack(Items.STONE);
            BlockPos below = session.at(12, 0, 8);
            session.set(below, Blocks.STONE.defaultBlockState());
            session.set(below.above(), Blocks.AIR.defaultBlockState());
            stone.useOn(new UseOnContext(
                    session.level,
                    owner,
                    InteractionHand.MAIN_HAND,
                    stone,
                    new BlockHitResult(Vec3.atCenterOf(below), Direction.UP, below, false)));
            session.assertBlock(below.above(), Blocks.STONE, "placed block");
            helper.assertFalse(TestAdvancements.isDone(owner, any), "a stone");
            // For the game, bone meal places the grown crop.
            BlockPos crop = session.at(8, 1, 8);
            session.set(crop, Blocks.WHEAT.defaultBlockState());
            ItemStack boneMeal = new ItemStack(Items.BONE_MEAL);
            boneMeal.useOn(new UseOnContext(
                    session.level,
                    owner,
                    InteractionHand.MAIN_HAND,
                    boneMeal,
                    new BlockHitResult(Vec3.atCenterOf(crop), Direction.UP, crop, false)));
            helper.assertTrue(
                    session.level.getBlockState(crop).getValue(CropBlock.AGE) > 0, "the test needs bone meal that works");
            helper.assertFalse(TestAdvancements.isDone(owner, any), "bone meal on a crop of somebody else");
            plant(session, owner);
            helper.assertTrue(TestAdvancements.isDone(owner, any), "planted by the owner");
            assertDone(session, owner, "of the owner", "greenhouse");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingCountsWhileSwitchedOff(GameTestHelper helper) {
        try (EventSession session = during(helper, WeatherEvent.HAIL)) {
            ServerPlayer player = session.join(session.at(8, 1, 8));
            AdvancementHolder planted = TestAdvancements.listen(player, "raureif_wetter:crop_planted", "{}");
            AdvancementHolder event = TestAdvancements.listen(player, "raureif_wetter:weather_event", "{}");
            session.later(() -> setOtherSeasonMods(List.of()));
            setOtherSeasonMods(List.of("sereneseasons"));
            helper.assertFalse(ClimateApi.get().isActive(), "Raureif must be off");
            session.step(300);
            plant(session, player);
            helper.assertFalse(TestAdvancements.isDone(player, planted), "planted while off");
            helper.assertFalse(TestAdvancements.isDone(player, event), "hail while off");
            setOtherSeasonMods(List.of());
            session.step(300);
            plant(session, player);
            helper.assertTrue(TestAdvancements.isDone(player, planted), "planted while on");
            helper.assertTrue(TestAdvancements.isDone(player, event), "hail while on");
        }
        helper.succeed();
    }

    /** As if another season mod were installed. This is not part of Kern's API, so it finds it by name. */
    private static void setOtherSeasonMods(List<String> ids) {
        try {
            Method method = Class.forName("io.github.astraljaeger.raureif.kern.platform.OtherSeasonMods")
                    .getDeclaredMethod("setInstalled", List.class);
            method.setAccessible(true);
            method.invoke(null, ids);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The events themselves do not depend on what a pack does with the advancements. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void removedAdvancementsChangeNothing(GameTestHelper helper) {
        try (EventSession session = new EventSession(helper)) {
            List<String> started = new ArrayList<>();
            session.listen(WeatherStartedEvent.class, event -> started.add(event.getEvent().type().name()));
            session.setBiome(Biomes.PLAINS);
            ServerPlayer player = session.join(session.at(8, 0, 8));
            // As after /reload without any advancement.
            player.getAdvancements().reload(new ServerAdvancementManager(session.level.registryAccess()));
            session.begin(WeatherEvent.HAIL, 2_400);
            session.step(300);
            plant(session, player);
            helper.assertValueEqual(started, List.of("HAIL"), "events");
            assertDone(session, player, "without advancements");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void wrongConditionsAreRejected(GameTestHelper helper) {
        Map<String, String> events = new LinkedHashMap<>();
        events.put("{\"event\": \"snow\"}", "Unknown name \"snow\", only [late_frost, early_frost, heatwave, blizzard,");
        events.put("{\"sheltered\": \"yes\"}", "Not a boolean");
        events.put("{\"type\": \"hail\"}", "Unknown fields [type], only [player, event, sheltered] exist");
        TestAdvancements.assertRejected(helper, "raureif_wetter:weather_event", events);
        Map<String, String> crops = new LinkedHashMap<>();
        crops.put("{\"near_heat_source\": 1}", "Not a boolean");
        crops.put(
                "{\"heated\": true}",
                "Unknown fields [heated], only [player, sheltered, near_heat_source, too_cold_outdoors] exist");
        TestAdvancements.assertRejected(helper, "raureif_wetter:crop_planted", crops);
        helper.succeed();
    }
}
