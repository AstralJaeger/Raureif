package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.datamaps.DataMapFile;
import org.slf4j.Logger;

/**
 * Each test runs within one tick and undoes its changes through {@link Session}. The random numbers of the level start
 * from a fixed seed, so a test gives the same result every time.
 */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class CropGrowthGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String TEMPLATE = "empty";
    private static final long SEED = 20261227L;

    private static final BlockState WHEAT = Blocks.WHEAT.defaultBlockState();

    private CropGrowthGameTests() {}

    /** The date only adds its small factor. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void temperatureDecidesOutdoors(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            float[][] speeds = {
                {-100, 0}, {-13, 0}, {6, 0}, {8, 0.75f}, {10, 1.5f}, {14, 1.5f}, {24, 1}, {34, 0.5f}, {44, 0}, {100, 0}
            };
            for (float[] speed : speeds) {
                session.setClimate("summer", speed[0]);
                session.assertShare(WHEAT, speed[1] / 3, speed[0] + " degrees");
            }
            session.setClimate("spring", 24);
            session.assertShare(WHEAT, 1.2 / 3, "spring");
            session.setClimate("fall", 24);
            session.assertShare(WHEAT, 0.8 / 3, "fall");
            session.setClimate("winter", 24);
            session.assertShare(WHEAT, 1.0 / 3, "a warm place in winter");
        }
        helper.succeed();
    }

    /** With the real temperatures, in the middle of each season. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void biomesDifferInTheSameSeason(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            TestClimate.fix(null);
            session.override(KernCalendar.setting("climate.altitudeCooling"), false);
            // Speeds in the middle of spring, summer, fall and winter.
            Map<ResourceKey<Biome>, double[]> biomes = Map.of(
                    Biomes.PLAINS, new double[] {1.8, 1, 1.2, 0},
                    Biomes.TAIGA, new double[] {0, 1.5, 0, 0},
                    Biomes.SNOWY_PLAINS, new double[] {0, 0.75, 0, 0},
                    Biomes.JUNGLE, new double[] {1.8, 0.85, 1.2, 0},
                    Biomes.SAVANNA, new double[] {0.54, 0, 0.36, 1.1},
                    Biomes.DESERT, new double[] {0.54, 0, 0.36, 1.1});
            biomes.forEach((biome, speeds) -> {
                session.setBiome(biome);
                List<String> seasons = List.of("spring", "summer", "fall", "winter");
                for (int i = 0; i < 4; i++) {
                    session.setDate(seasons.get(i), 19);
                    session.assertShare(WHEAT, speeds[i] / 3, biome.location().getPath() + " in " + seasons.get(i));
                }
            });
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void mountainsAreColder(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            TestClimate.fix(null);
            session.setBiome(Biomes.PLAINS);
            helper.assertValueEqual(session.pos.getY(), 150, "height, which makes it 4.375 degrees colder");
            session.setDate("spring", 19);
            session.assertShare(WHEAT, 1.5 * (11 - 4.375 - 6) / 4 * 1.2 / 3, "6.6 degrees high up");
            session.override(KernCalendar.setting("climate.altitudeCooling"), false);
            session.assertShare(WHEAT, 1.8 / 3, "11 degrees below");
        }
        helper.succeed();
    }

    /** Otherwise crops would stop and go twice a day. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void nightMakesNoDifference(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            TestClimate.fix(null);
            session.setBiome(Biomes.PLAINS);
            session.override(KernCalendar.setting("climate.altitudeCooling"), false);
            session.setDate("spring", 19);
            for (int time : new int[] {6_000, 18_000}) {
                session.setDayTime(time);
                float now = ClimateApi.get().temperature(session.level, session.pos);
                helper.assertTrue(Math.abs(now - (time == 6_000 ? 11 : 5)) < 0.01, "temperature now: " + now);
                session.assertShare(WHEAT, 1.8 / 3, "time of day " + time);
            }
        }
        helper.succeed();
    }

    /** Also of conditions of other mods. Only a heatwave of Wetter is good for wet farmland. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void temperatureOfAnEventCounts(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            TestClimate.fix(null);
            session.setBiome(Biomes.PLAINS);
            session.override(KernCalendar.setting("climate.altitudeCooling"), false);
            session.setDate("spring", 19);
            session.setEvent(-8f);
            session.assertShare(WHEAT, 0, "frost in the middle of spring");
            session.setDate("summer", 19);
            session.setEvent(12f);
            session.assertShare(WHEAT, 0.4 / 3, "heatwave in the middle of summer");
            session.setEvent(null);
            session.assertShare(WHEAT, 1.0 / 3, "afterwards");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void glassAndHeatHelpInTheCold(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockState campfire = Blocks.CAMPFIRE.defaultBlockState();
            // Below glass, 0 degrees feel like 7.5, and -13 like 1.
            for (float temperature : new float[] {0, -13, -60}) {
                double glass = temperature == 0 ? 0.5625 / 3 : 0;
                String at = " at " + temperature;
                session.setClimate("winter", temperature);
                session.set(session.pos.east(9), Blocks.AIR.defaultBlockState());
                session.set(session.pos.above(5), Blocks.AIR.defaultBlockState());
                session.set(session.pos.east(8), campfire);
                session.assertShare(WHEAT, 0, "campfire without a roof" + at);
                session.set(session.pos.above(5), Blocks.GLASS.defaultBlockState());
                session.assertShare(WHEAT, 1.0 / 3, "glass and campfire 8 blocks away" + at);
                session.set(session.pos.east(8), campfire.setValue(BlockStateProperties.LIT, false));
                session.assertShare(WHEAT, glass, "glass and unlit campfire" + at);
                session.set(session.pos.east(8), Blocks.AIR.defaultBlockState());
                session.set(session.pos.east(9), campfire);
                session.assertShare(WHEAT, glass, "glass and campfire 9 blocks away" + at);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void shadeHelpsInTheHeat(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setClimate("summer", 48);
            session.assertShare(WHEAT, 0, "open sky");
            session.set(session.pos.above(5), Blocks.GLASS.defaultBlockState());
            session.assertShare(WHEAT, 0.625 / 3, "glass");
            session.set(session.pos.east(2), Blocks.CAMPFIRE.defaultBlockState());
            session.assertShare(WHEAT, 0.625 / 3, "glass and campfire");
        }
        helper.succeed();
    }

    /** Each device with its own range. What is warm does nothing against the heat, and the other way round. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void devicesHelpBelowARoof(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos device = session.pos.east(12);
            Map<String, ClimateSource> sources = new LinkedHashMap<>();
            sources.put("warm, 12 blocks", ClimateSource.warm(12));
            sources.put("warm, too short", ClimateSource.warm(11));
            sources.put("warm, to the other side", ClimateSource.warm(12).toward(Direction.EAST));
            sources.put("cold, 12 blocks", ClimateSource.cold(12));
            sources.put("cold, too short", ClimateSource.cold(11));
            sources.forEach((name, source) -> {
                session.device(device, source);
                boolean warm = name.equals("warm, 12 blocks");
                boolean cold = name.equals("cold, 12 blocks");
                session.set(session.pos.above(5), Blocks.AIR.defaultBlockState());
                session.setClimate("winter", -13);
                session.assertShare(WHEAT, 0, name + ", at -13 without a roof");
                session.set(session.pos.above(5), Blocks.GLASS.defaultBlockState());
                session.assertShare(WHEAT, warm ? 1.0 / 3 : 0, name + ", at -13");
                session.setClimate("summer", 48);
                session.assertShare(WHEAT, cold ? 1.0 / 3 : 0.625 / 3, name + ", at 48");
                session.setClimate("summer", 24);
                session.assertShare(WHEAT, 1.0 / 3, name + ", at 24");
            });
        }
        helper.succeed();
    }

    /** In the tests, yellow glass is greenhouse glass. With a campfire too, because it is as warm as any heater. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void greenhouseGlassEndsTheSeasons(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.set(session.pos.above(5), Blocks.YELLOW_STAINED_GLASS.defaultBlockState());
            session.setClimate("fall", 0);
            session.assertShare(WHEAT, 0.5625 / 3, "nothing warm at 0");
            session.set(session.pos.east(3), Blocks.CAMPFIRE.defaultBlockState());
            for (float temperature : new float[] {-60, 0, 12, 24, 33}) {
                session.setClimate("fall", temperature);
                session.assertShare(WHEAT, 1.5 / 3, "campfire at " + temperature);
            }
            session.setClimate("summer", 48);
            session.assertShare(WHEAT, 0.625 / 3, "campfire in the desert");
            session.device(session.pos.west(3), ClimateSource.cold(4));
            session.assertShare(WHEAT, 1.5 / 3, "campfire and something cold in the desert");
            session.setClimate("winter", -13);
            session.assertShare(WHEAT, 1.5 / 3, "both in the winter");
            session.set(session.pos.above(8), Blocks.OAK_LEAVES.defaultBlockState());
            session.assertShare(WHEAT, 1.0 / 3, "below a tree");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void glassAndHeatNeverSlowDown(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.set(session.pos.above(5), Blocks.GLASS.defaultBlockState());
            session.set(session.pos.east(2), Blocks.CAMPFIRE.defaultBlockState());
            session.setClimate("spring", 12);
            session.assertShare(WHEAT, 1.8 / 3, "spring, faster than a greenhouse");
            session.setClimate("summer", 24);
            session.assertShare(WHEAT, 1.0 / 3, "summer");
            session.setClimate("fall", 24);
            session.assertShare(WHEAT, 1.0 / 3, "fall, where a roof makes up for the season");
        }
        helper.succeed();
    }

    /** Neither the date nor the temperature count, or the Nether would be a bad place and chorus would stop. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void dimensionWithoutSeasonsHasOneSpeed(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            for (ResourceKey<Level> dimension : List.of(Level.NETHER, Level.END)) {
                ServerLevel level = session.level.getServer().getLevel(dimension);
                helper.assertFalse(ClimateApi.get().hasSeasons(level), dimension + " must have no seasons");
                for (Float temperature : new Float[] {null, -50f, 70f}) {
                    session.setClimate("winter", -30);
                    TestClimate.fix(temperature);
                    String where = " in " + dimension.location() + " at " + temperature;
                    session.assertShare(
                            level, session.pos, Blocks.NETHER_WART.defaultBlockState(), 1.0 / 3, "nether wart" + where);
                    // These have entries in the data map of this source set.
                    session.assertShare(level, session.pos, Blocks.FERN.defaultBlockState(), 1.0 / 3, "fern" + where);
                    session.assertShare(level, session.pos, Blocks.DEAD_BUSH.defaultBlockState(), 1, "exempt" + where);
                }
            }
        }
        helper.succeed();
    }

    /** As in vanilla's height map for rain. A plant with only its own block of water above it is still outdoors. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void waterCountsAsRoof(GameTestHelper helper) {
        BlockState kelp = Blocks.KELP.defaultBlockState();
        try (Session session = new Session(helper)) {
            session.setClimate("winter", 1);
            session.set(session.pos, Blocks.WATER.defaultBlockState());
            session.assertShare(kelp, 0, "kelp that grows into the top block of water");
            session.set(session.pos.above(), Blocks.WATER.defaultBlockState());
            session.assertShare(kelp, 0.75 / 3, "kelp in deeper water");
        }
        helper.succeed();
    }

    /**
     * The entries are in this source set, in {@code data_maps/block/crop_growth.json}. Fern and dead bush are no crops,
     * but the event accepts any block, and so no real crop is changed in a development world.
     */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void dataMapSetsTemperatures(GameTestHelper helper) {
        BlockState fern = Blocks.FERN.defaultBlockState();
        BlockState deadBush = Blocks.DEAD_BUSH.defaultBlockState();
        try (Session session = new Session(helper)) {
            session.setClimate("winter", -10);
            session.assertShare(WHEAT, 0, "wheat");
            session.assertShare(fern, 0.75 / 3, "loves the cold");
            session.assertShare(deadBush, 1, "exempt in the cold");
            session.set(session.pos.above(2), Blocks.GLASS.defaultBlockState());
            session.assertShare(fern, 1.0 / 3, "below glass");
            session.set(session.pos.above(2), Blocks.AIR.defaultBlockState());
            session.setClimate("summer", 25);
            session.assertShare(fern, 0.375 / 3, "too warm for it");
            session.setClimate("summer", 60);
            session.assertShare(fern, 0, "too hot for it");
            session.assertShare(deadBush, 1, "exempt in the heat");
        }
        helper.succeed();
    }

    /** Whatever is left out keeps its usual value, or moves as little as possible. */
    @GameTest(template = TEMPLATE)
    public static void dataMapFillsInMissingParts(GameTestHelper helper) {
        Map<String, PlantEntry> entries = new HashMap<>();
        entries.put("{}", new PlantEntry(PlantClimate.USUAL, false));
        entries.put("{\"speed\": 0}", new PlantEntry(new PlantClimate(6, 10, 14, 44, 0), false));
        entries.put("{\"grows\": [0, 50]}", new PlantEntry(new PlantClimate(0, 10, 14, 50, 1), false));
        entries.put("{\"best\": [24, 34], \"speed\": 2}", new PlantEntry(new PlantClimate(6, 24, 34, 44, 2), false));
        entries.put("{\"best\": [-10, -5]}", new PlantEntry(new PlantClimate(-10, -10, -5, 44, 1), false));
        entries.put("{\"grows\": [5, 5]}", new PlantEntry(new PlantClimate(5, 5, 5, 5, 1), false));
        // The examples in the wiki.
        entries.put(
                "{\"grows\": [-5, 35], \"best\": [4, 12]}", new PlantEntry(new PlantClimate(-5, 4, 12, 35, 1), false));
        entries.put(
                "{\"grows\": [12, 55], \"best\": [24, 34]}", new PlantEntry(new PlantClimate(12, 24, 34, 55, 1), false));
        entries.put("{\"exempt\": true}", new PlantEntry(PlantClimate.USUAL, true));
        entries.forEach((json, expected) -> {
            for (String form : List.of(json, "{\"value\": " + json + ", \"replace\": true}")) {
                var file = parseFile(helper, form).getOrThrow();
                var inFile = file.values().values().iterator().next().orElseThrow().carrier();
                helper.assertValueEqual(inFile.value(), expected, "in a file, " + form);
            }
            PlantEntry entry = parse(json).getOrThrow();
            helper.assertValueEqual(entry, expected, json);
            // Other mods can write data maps with code.
            helper.assertValueEqual(
                    PlantEntry.CODEC
                            .encodeStart(JsonOps.INSTANCE, entry)
                            .flatMap(written -> PlantEntry.CODEC.parse(JsonOps.INSTANCE, written))
                            .getOrThrow(),
                    expected,
                    json + ", written and read again");
        });
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void dataMapRejectsInvalidValues(GameTestHelper helper) {
        Map<String, String> invalid = new LinkedHashMap<>();
        invalid.put("1", "Not a JSON object");
        invalid.put("{\"grows\": 5}", "Not a json array: 5");
        invalid.put("{\"grows\": [5]}", "Two temperatures are needed: [5.0]");
        invalid.put("{\"grows\": [5, 6, 7]}", "Two temperatures are needed: [5.0, 6.0, 7.0]");
        invalid.put("{\"grows\": [40, 5]}", "The lower temperature must come first: [40.0, 5.0]");
        invalid.put("{\"grows\": [5, \"warm\"]}", "Not a number: \"warm\"");
        invalid.put("{\"best\": [\"warm\", 14]}", "Not a number: \"warm\"");
        invalid.put("{\"grows\": [-1001, 5]}", "outside of range");
        invalid.put("{\"best\": [14, 10]}", "The lower temperature must come first: [14.0, 10.0]");
        invalid.put("{\"grows\": [5, 30], \"best\": [4, 20]}", "\"best\" [4.0, 20.0] must lie within \"grows\"");
        invalid.put("{\"grows\": [5, 30], \"best\": [10, 31]}", "\"best\" [10.0, 31.0] must lie within \"grows\"");
        invalid.put("{\"speed\": -0.1}", "outside of range");
        invalid.put("{\"speed\": 100.1}", "outside of range");
        invalid.put("{\"speed\": \"slow\"}", "Not a number: \"slow\"");
        invalid.put("{\"exempt\": \"yes\"}", "Not a boolean: \"yes\"");
        invalid.put("{\"growz\": [5, 40]}", "Unknown fields [growz], only [grows, best, speed, exempt] exist");
        invalid.forEach((json, message) -> {
            assertRejected(helper, parse(json), message, json);
            String error = parse(json).error().orElseThrow().message();
            helper.assertTrue(
                    !message.startsWith("Not a number") || error.equals(message), json + " has one message: " + error);
            // The same in a file, in both forms that NeoForge knows.
            for (String entry : List.of(json, "{\"value\": " + json + ", \"replace\": true}")) {
                assertRejected(helper, parseFile(helper, entry), message, "in a file, " + entry);
            }
        });
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void settingsChangeTheSpeed(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            helper.assertTrue(WetterConfig.GROWTH.getDefault(), "growth must be on by default");
            helper.assertValueEqual(WetterConfig.SLOWDOWN.getDefault(), 3.0, "default slowdown");
            session.setClimate("summer", 24);
            WetterConfig.SLOWDOWN.set(6.0);
            session.assertShare(WHEAT, 1.0 / 6, "slowdown 6");
            WetterConfig.SLOWDOWN.set(1.0);
            session.assertShare(WHEAT, 1, "slowdown 1 at 24 degrees");
            session.setClimate("spring", 12);
            session.assertShare(WHEAT, 1, "slowdown 1 in spring, limited to vanilla speed");
            session.setClimate("fall", 24);
            session.assertShare(WHEAT, 0.8, "slowdown 1 in fall");
            WetterConfig.GROWTH.set(false);
            for (float temperature : new float[] {-30, 60}) {
                session.setClimate("winter", temperature);
                session.assertShare(WHEAT, 1, "switched off at " + temperature);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void decisionsOfOtherModsStay(GameTestHelper helper) {
        for (CropGrowEvent.Pre.Result decision :
                List.of(CropGrowEvent.Pre.Result.GROW, CropGrowEvent.Pre.Result.DO_NOT_GROW)) {
            Consumer<CropGrowEvent.Pre> otherMod = event -> event.setResult(decision);
            NeoForge.EVENT_BUS.addListener(CropGrowEvent.Pre.class, otherMod);
            try (Session session = new Session(helper)) {
                boolean grows = decision == CropGrowEvent.Pre.Result.GROW;
                session.setClimate("summer", grows ? -30 : 24);
                session.assertShare(WHEAT, grows ? 1 : 0, "another mod says " + decision);
            } finally {
                NeoForge.EVENT_BUS.unregister(otherMod);
            }
        }
        // An accepted attempt must leave the decision to the game, and not force the crop to grow.
        try (Session session = new Session(helper)) {
            session.setClimate("summer", 24);
            for (int i = 0; i < 1000; i++) {
                helper.assertFalse(
                        CommonHooks.canCropGrow(session.level, session.pos, WHEAT, false), "must not force growth");
            }
        }
        helper.succeed();
    }

    /** Calls the real random tick of each plant. In the cold none may change, and at 24 degrees all must grow. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void allKindsOfPlantsFollowTheTemperature(GameTestHelper helper) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState water = Blocks.WATER.defaultBlockState();
        // Each plant with the block below it. Vines that hang down have air below.
        Map<Block, BlockState> plants = new HashMap<>();
        for (Block crop : List.of(
                Blocks.WHEAT,
                Blocks.CARROTS,
                Blocks.POTATOES,
                Blocks.BEETROOTS,
                Blocks.TORCHFLOWER_CROP,
                Blocks.MELON_STEM,
                Blocks.PUMPKIN_STEM)) {
            plants.put(crop, Blocks.FARMLAND.defaultBlockState());
        }
        plants.put(Blocks.SUGAR_CANE, Blocks.SAND.defaultBlockState());
        plants.put(Blocks.CACTUS, Blocks.SAND.defaultBlockState());
        plants.put(Blocks.BAMBOO, Blocks.DIRT.defaultBlockState());
        plants.put(Blocks.COCOA, air);
        plants.put(Blocks.SWEET_BERRY_BUSH, Blocks.DIRT.defaultBlockState());
        plants.put(Blocks.NETHER_WART, Blocks.SOUL_SAND.defaultBlockState());
        plants.put(Blocks.KELP, Blocks.STONE.defaultBlockState());
        plants.put(Blocks.TWISTING_VINES, Blocks.STONE.defaultBlockState());
        plants.put(Blocks.WEEPING_VINES, air);
        plants.put(Blocks.CAVE_VINES, air);
        plants.put(Blocks.CHORUS_FLOWER, Blocks.END_STONE.defaultBlockState());
        plants.forEach((plant, below) -> {
            for (boolean cold : new boolean[] {true, false}) {
                int[] grown = {0};
                Consumer<CropGrowEvent.Post> counter = event -> grown[0]++;
                NeoForge.EVENT_BUS.addListener(CropGrowEvent.Post.class, counter);
                try (Session session = new Session(helper)) {
                    BlockPos pos = session.pos;
                    session.setClimate("summer", cold ? -30 : 24);
                    // Remembers the places the plant can grow into, so that they are cleared afterwards.
                    session.set(pos.above(), plant == Blocks.KELP ? water : air);
                    session.set(pos.below(), below);
                    session.set(pos, plant.defaultBlockState());
                    for (int i = 0; i < 500 && grown[0] == 0; i++) {
                        session.level.getBlockState(pos).randomTick(session.level, pos, session.level.random);
                    }
                    if (cold) {
                        helper.assertValueEqual(grown[0], 0, "growth in the cold of " + plant);
                        helper.assertTrue(
                                session.level.getBlockState(pos) == plant.defaultBlockState(),
                                "changed in the cold: " + plant);
                    } else {
                        helper.assertTrue(grown[0] > 0, "must grow at 24 degrees: " + plant);
                    }
                } finally {
                    NeoForge.EVENT_BUS.unregister(counter);
                }
            }
        });
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void nothingHappensWhileRaureifIsOff(GameTestHelper helper) {
        ClimateApi switchedOff = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("isActive")) {
                        return false;
                    }
                    throw new AssertionError("must not be called while Raureif is off: " + method);
                });
        CropGrowthListener listener = new CropGrowthListener(switchedOff);
        try (Session session = new Session(helper)) {
            session.setClimate("winter", -30);
            CropGrowEvent.Pre event = new CropGrowEvent.Pre(session.level, session.pos, WHEAT);
            listener.onCropGrow(event);
            helper.assertValueEqual(event.getResult(), CropGrowEvent.Pre.Result.DEFAULT, "result while off");
            // The same event with the real climate, to prove that the check above can fail.
            new CropGrowthListener(ClimateApi.get()).onCropGrow(event);
            helper.assertValueEqual(event.getResult(), CropGrowEvent.Pre.Result.DO_NOT_GROW, "result while on");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void growthNeverLoadsChunks(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            ServerLevel level = session.level;
            session.setClimate("winter", 0);
            ChunkPos unloaded = new ChunkPos(session.pos.offset(30_000, 0, 0));
            assertLoaded(helper, unloaded, false);
            session.assertShare(level, unloaded.getBlockAt(8, 150, 8), WHEAT, 0, "crop in an unloaded chunk");
            assertLoaded(helper, unloaded, false);

            // A crop in the corner of the only loaded chunk. The search for heat reaches into three others.
            ChunkPos loaded = new ChunkPos(session.pos.offset(60_000, 0, 0));
            level.getChunk(loaded.x, loaded.z);
            BlockPos corner = loaded.getBlockAt(0, 150, 0);
            session.set(corner.above(), Blocks.GLASS.defaultBlockState());
            session.assertShare(level, corner, WHEAT, 0.5625 / 3, "crop next to unloaded chunks");
            session.set(corner.east(), Blocks.CAMPFIRE.defaultBlockState());
            session.assertShare(level, corner, WHEAT, 1.0 / 3, "heat next to unloaded chunks");
            assertLoaded(helper, loaded, true);
            assertLoaded(helper, new ChunkPos(loaded.x - 1, loaded.z), false);
            assertLoaded(helper, new ChunkPos(loaded.x, loaded.z - 1), false);
            assertLoaded(helper, new ChunkPos(loaded.x - 1, loaded.z - 1), false);
        }
        helper.succeed();
    }

    /**
     * Lets the game run the random ticks of one chunk for more than a thousand harvests, without waiting in between.
     * The standard error of each average is about 1%, so a correct speed is more than four of them away from the limit
     * of 5%. The fixed seed makes the result the same every time.
     */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void hydratedWheatTakes72MinutesAt24Degrees(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setClimate("summer", 24);
            WetterConfig.GROWTH.set(false);
            assertMinutes(helper, new WheatField(session, 2).averageMinutes(11), 24, "vanilla, rows");
            WetterConfig.GROWTH.set(true);
            assertMinutes(helper, new WheatField(session, 2).averageMinutes(11), 72, "24 degrees, rows");
            // Vanilla halves the speed if the same crop grows on all sides. The wiki promises twice the time.
            assertMinutes(helper, new WheatField(session, 1).averageMinutes(6), 144, "24 degrees, solid field");
        }
        helper.succeed();
    }

    /**
     * Sleeping skips the night, but not the calendar. So a farm gets as many harvests out of ten days of the season, whether
     * somebody sleeps in each night or never. In dry weather: a rain that sleeping ends takes its bonus with it.
     */
    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 2_000)
    public static void sleepingCostsNoHarvest(GameTestHelper helper) {
        int[] harvests = new int[2];
        long[] calendar = new long[2];
        long[] mornings = new long[2];
        for (int sleeps = 0; sleeps < 2; sleeps++) {
            try (Session session = new Session(helper)) {
                session.override(KernCalendar.setting("calendar.pauseWhenEmpty"), false);
                session.override(WetterConfig.RAIN, false);
                WetterConfig.MAXIMUM.values().forEach(setting -> session.override(setting, 0));
                session.setDate("summer", 10);
                TestClimate.fix(24f);
                session.setDayTime(0);
                WheatField field = new WheatField(session, 2);
                long start = ClimateApi.get().calendarTime(session.level);
                harvests[sleeps] = field.harvests(240_000, sleeps == 1);
                calendar[sleeps] = ClimateApi.get().calendarTime(session.level) - start;
                mornings[sleeps] = session.level.getDayTime() / 24_000;
            }
        }
        helper.assertValueEqual(calendar[0], 240_000L, "ticks of the calendar without sleep");
        helper.assertValueEqual(calendar[1], 240_000L, "ticks of the calendar with sleep");
        helper.assertTrue(mornings[0] == 10 && mornings[1] >= 18, "mornings: " + mornings[0] + ", " + mornings[1]);
        helper.assertTrue(harvests[0] > 200, "harvests: " + harvests[0]);
        helper.assertTrue(
                Math.abs(harvests[1] - harvests[0]) < 0.1 * harvests[0],
                "harvests without and with sleep: " + harvests[0] + ", " + harvests[1]);
        helper.succeed();
    }

    /** The rain bonus is a quarter more speed. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void hydratedWheatIsFasterInConstantRain(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setClimate("summer", 24);
            session.setRain(true);
            assertMinutes(helper, new WheatField(session, 2).averageMinutes(11), 72 / 1.25, "24 degrees, rows, rain");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void rainOnTheCropHelps(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setRain(true);
            session.setClimate("spring", 12);
            session.assertShare(WHEAT, 1.25 * 1.8 / 3, "spring, as fast as it gets");
            WetterConfig.SLOWDOWN.set(1.0);
            session.assertShare(WHEAT, 1, "slowdown 1 in spring, limited to vanilla speed");
            WetterConfig.SLOWDOWN.set(3.0);
            session.setClimate("winter", -10);
            session.assertShare(WHEAT, 0, "too cold");
            // Loves the cold, in the data map of this source set. Snow gives no bonus.
            session.assertShare(Blocks.FERN.defaultBlockState(), 0.75 / 3, "own temperatures, snow");
            session.setClimate("winter", 8);
            session.assertShare(Blocks.FERN.defaultBlockState(), 1.25 * 1.5 / 3, "own temperatures, rain");
            session.setClimate("fall", 24);
            session.assertShare(WHEAT, 1.25 * 0.8 / 3, "fall");
            session.setClimate("summer", 24);
            session.assertShare(WHEAT, 1.25 / 3, "summer");
            // Bamboo blocks rain, so it does not rain at its own position.
            session.set(session.pos, Blocks.BAMBOO.defaultBlockState());
            helper.assertFalse(session.level.isRainingAt(session.pos), "this test needs a plant that blocks rain");
            session.assertShare(Blocks.BAMBOO.defaultBlockState(), 1.25 / 3, "bamboo");

            for (int height : new int[] {1, 20}) {
                session.set(session.pos.above(height), Blocks.GLASS.defaultBlockState());
                session.assertShare(WHEAT, 1.0 / 3, "glass " + height + " above");
                session.set(session.pos.above(height), Blocks.AIR.defaultBlockState());
            }
            session.setRain(false);
            session.assertShare(WHEAT, 1.0 / 3, "after the rain");
        }
        helper.succeed();
    }

    /** As the sprinkler of Glut, of which Wetter only knows the name. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void otherWaterFromAboveHelpsAsMuch(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.restore.push(() -> TestClimate.sprinkled = null);
            session.setClimate("summer", 24);
            TestClimate.sprinkled = session.pos;
            session.assertShare(WHEAT, 1.0 / 3, "a condition that nobody has chosen");
            session.override(WetterConfig.LIKE_RAIN, List.of("raureif_wetter:gametest_sprinkled", "other:missing"));
            session.assertShare(WHEAT, 1.25 / 3, "a sprinkler");
            session.setRain(true);
            session.assertShare(WHEAT, 1.25 / 3, "a sprinkler in the rain");
            session.setRain(false);
            session.set(session.pos.above(5), Blocks.GLASS.defaultBlockState());
            session.assertShare(WHEAT, 1.0 / 3, "a sprinkler below a roof");
        }
        helper.succeed();
    }

    /** It rains in the dimension, but not here. Whether it snows depends on the temperature, not on the biome. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void desertAndSnowHaveNoRainBonus(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setRain(true);
            session.setClimate("summer", 24);
            session.setBiome(Biomes.DESERT);
            session.assertShare(WHEAT, 1.0 / 3, "desert");
            BlockState fern = Blocks.FERN.defaultBlockState(); // grows at -10, in the data map of this source set
            for (ResourceKey<Biome> biome : List.of(Biomes.SNOWY_PLAINS, Biomes.PLAINS)) {
                session.setBiome(biome);
                session.setClimate("winter", -10);
                session.assertShare(fern, 0.75 / 3, "snow in " + biome.location().getPath());
                session.setClimate("summer", 24);
                session.assertShare(WHEAT, 1.25 / 3, "rain in " + biome.location().getPath());
            }
            session.setBiome(Biomes.SAVANNA);
            session.assertShare(WHEAT, 1.0 / 3, "savanna, which is dry too");
            session.setBiome(Biomes.JUNGLE);
            session.assertShare(WHEAT, 1.25 / 3, "jungle");
        }
        helper.succeed();
    }

    private static void assertMinutes(GameTestHelper helper, double actual, double expected, String name) {
        helper.assertTrue(
                Math.abs(actual - expected) <= 0.05 * expected,
                name + ": expected " + expected + " minutes, was " + actual);
    }

    private static void assertLoaded(GameTestHelper helper, ChunkPos chunk, boolean expected) {
        helper.assertValueEqual(helper.getLevel().hasChunk(chunk.x, chunk.z), expected, "loaded: " + chunk);
    }

    private static void assertRejected(GameTestHelper helper, DataResult<?> result, String message, String name) {
        String error = result.error().map(DataResult.Error::message).orElse("accepted");
        helper.assertTrue(error.contains(message), name + ": " + error);
    }

    private static DataResult<PlantEntry> parse(String json) {
        return PlantEntry.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    /** As the game reads it. */
    private static DataResult<DataMapFile<PlantEntry, Block>> parseFile(GameTestHelper helper, String entry) {
        return DataMapFile.codec(Registries.BLOCK, PlantEntry.DATA_MAP)
                .parse(
                        new ConditionalOps<>(
                                helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE),
                                ICondition.IContext.EMPTY),
                        JsonParser.parseString("{\"values\": {\"minecraft:wheat\": " + entry + "}}"));
    }

    /** Wheat on hydrated farmland that fills a chunk high above the ground. */
    private static final class WheatField {
        private static final int RANDOM_TICK_SPEED = 3;
        private static final int TICKS_PER_MINUTE = 20 * 60;

        private final ServerLevel level;
        private final LevelChunk chunk;
        // For each plant: number of harvests, and the tick it was last planted.
        private final Map<BlockPos, long[]> plants = new HashMap<>();

        /** @param rowDistance 1 for a solid field, 2 to leave every other row empty */
        WheatField(Session session, int rowDistance) {
            level = session.level;
            ChunkPos center = new ChunkPos(session.pos.offset(90_000, 0, 0));
            // The farmland looks for water up to 4 blocks away, so the chunks around must be there too.
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    level.getChunk(center.x + x, center.z + z);
                }
            }
            chunk = level.getChunk(center.x, center.z);
            BlockState farmland = Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE);
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    BlockPos pos = center.getBlockAt(x, 193, z);
                    session.set(pos.below(), farmland);
                    boolean water = (x == 4 || x == 12) && (z == 4 || z == 12);
                    // Away from the edge, so that all plants have farmland on all sides.
                    boolean wheat = x >= 1 && x <= 14 && z >= 1 && z <= 14 && (z - 1) % rowDistance == 0;
                    if (water) {
                        session.set(pos, Blocks.WATER.defaultBlockState());
                    } else {
                        session.set(pos, wheat ? WHEAT : Blocks.AIR.defaultBlockState());
                        if (wheat) {
                            plants.put(pos, new long[2]);
                        }
                    }
                }
            }
            session.seedRandom();
        }

        /** What the server does with the field, the time and the calendar. Whoever sleeps does so as soon as the game allows it. */
        int harvests(int ticks, boolean sleeps) {
            int[] harvests = {0};
            Consumer<CropGrowEvent.Post> onGrow = event -> {
                if (plants.containsKey(event.getPos()) && event.getState().getValue(CropBlock.AGE) == CropBlock.MAX_AGE) {
                    harvests[0]++;
                    level.setBlock(event.getPos(), WHEAT, Block.UPDATE_CLIENTS);
                }
            };
            NeoForge.EVENT_BUS.addListener(CropGrowEvent.Post.class, onGrow);
            try {
                for (int i = 0; i < ticks; i++) {
                    level.tickChunk(chunk, RANDOM_TICK_SPEED);
                    long now = level.getDayTime();
                    boolean isBedtime = now % 24_000 == 12_542;
                    level.setDayTime(
                            sleeps && isBedtime
                                    ? EventHooks.onSleepFinished(level, (now / 24_000 + 1) * 24_000, now)
                                    : now + 1);
                    EventHooks.fireServerTickPost(() -> true, level.getServer());
                }
            } finally {
                NeoForge.EVENT_BUS.unregister(onGrow);
            }
            return harvests[0];
        }

        /** Harvests every plant the same number of times, so that slow ones are not left out of the average. */
        double averageMinutes(int harvestsPerPlant) {
            long started = System.nanoTime();
            long[] tick = {0};
            int[] unfinished = {plants.size()};
            // Sum of all growing times, and of their squares.
            double[] sums = new double[2];
            Consumer<CropGrowEvent.Post> onGrow = event -> {
                long[] plant = plants.get(event.getPos());
                if (plant == null || event.getState().getValue(CropBlock.AGE) < CropBlock.MAX_AGE) {
                    return;
                }
                if (plant[0] < harvestsPerPlant) {
                    double minutes = (tick[0] - plant[1]) / (double) TICKS_PER_MINUTE;
                    sums[0] += minutes;
                    sums[1] += minutes * minutes;
                    if (++plant[0] == harvestsPerPlant) {
                        unfinished[0]--;
                    }
                }
                // Also after its last harvest, because the plants next to it react to an empty place.
                plant[1] = tick[0];
                level.setBlock(event.getPos(), WHEAT, Block.UPDATE_CLIENTS);
            };
            NeoForge.EVENT_BUS.addListener(CropGrowEvent.Post.class, onGrow);
            try {
                while (unfinished[0] > 0) {
                    tick[0]++;
                    level.tickChunk(chunk, RANDOM_TICK_SPEED);
                    if (tick[0] > 20_000_000) {
                        throw new IllegalStateException("The wheat does not grow");
                    }
                }
            } finally {
                NeoForge.EVENT_BUS.unregister(onGrow);
            }
            int harvests = plants.size() * harvestsPerPlant;
            double average = sums[0] / harvests;
            double error = Math.sqrt((sums[1] / harvests - average * average) / harvests);
            LOGGER.info(String.format(
                    Locale.ROOT,
                    "Wheat took %.2f minutes on average, standard error %.2f, %d harvests, %d game ticks in %d ms",
                    average,
                    error,
                    harvests,
                    tick[0],
                    (System.nanoTime() - started) / 1_000_000));
            return average;
        }
    }

    /**
     * A place under the open sky, with the default settings whatever the config file says. On close, also after a
     * failure, all changes are undone.
     */
    private static final class Session implements AutoCloseable {
        /** Nothing around it is updated, so nothing flows, falls or breaks. */
        private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        private static final int ATTEMPTS = 10_000;

        private final GameTestHelper helper;
        private final ServerLevel level;
        private final BlockPos pos;
        private final Deque<Runnable> restore = new ArrayDeque<>();

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            pos = helper.absolutePos(BlockPos.ZERO).atY(150);
            TestChunks.settle(helper, pos.offset(-8, 0, -8), pos.offset(8, 0, 8));
            boolean growth = WetterConfig.GROWTH.getAsBoolean();
            double slowdown = WetterConfig.SLOWDOWN.getAsDouble();
            restore.push(KernCalendar.rememberDay(level));
            restore.push(() -> {
                TestClimate.fix(null);
                WetterConfig.GROWTH.set(growth);
                WetterConfig.SLOWDOWN.set(slowdown);
                level.random.setSeed(RandomSource.create().nextLong());
            });
            override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
            override(KernCalendar.setting("climate.altitudeCooling"), true);
            WetterConfig.GROWTH.set(WetterConfig.GROWTH.getDefault());
            WetterConfig.SLOWDOWN.set(WetterConfig.SLOWDOWN.getDefault());
            setRain(false);
            seedRandom();
        }

        /** Fixes the chance of growth as well as the places the game picks for random ticks. */
        void seedRandom() {
            level.random.setSeed(SEED);
            ObfuscationReflectionHelper.setPrivateValue(Level.class, level, (int) SEED, "randValue");
        }

        /**
         * The middle of a season, and an exact temperature by day everywhere. In the middle of summer and winter, the
         * date changes nothing else. In spring it adds a fifth, and in fall it takes a fifth away.
         */
        void setClimate(String season, float celsius) {
            setDate(season, 19);
            TestClimate.fix(celsius);
        }

        void setDate(String season, int day) {
            level.getServer()
                    .getCommands()
                    .performPrefixedCommand(
                            level.getServer().createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set " + season + " " + day);
            SeasonInfo date = ClimateApi.get().season(level);
            helper.assertValueEqual(
                    date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason(), season + " " + day, "date");
        }

        <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        void setDayTime(int time) {
            long previous = level.getDayTime();
            restore.push(() -> KernCalendar.setDayTime(level, previous));
            KernCalendar.setDayTime(level, time);
        }

        void device(BlockPos at, ClimateSource... sources) {
            restore.push(() -> ClimateApi.get().setSources(level, at));
            ClimateApi.get().setSources(level, at, sources);
        }

        /** Kern notices an event at the end of a tick. */
        void setEvent(Float celsius) {
            restore.push(() -> {
                TestClimate.startEvent(null);
                EventHooks.fireServerTickPost(() -> true, level.getServer());
            });
            TestClimate.startEvent(celsius);
            EventHooks.fireServerTickPost(() -> true, level.getServer());
        }

        void setRain(boolean rain) {
            float before = level.getRainLevel(1f);
            restore.push(() -> level.setRainLevel(before));
            level.setRainLevel(rain ? 1f : 0f);
        }

        /** Around the crop. The world of the tests has a single biome. */
        void setBiome(ResourceKey<Biome> biome) {
            ResourceKey<Biome> before = level.getBiome(pos).unwrapKey().orElseThrow();
            restore.push(() -> fillBiome(before));
            fillBiome(biome);
            helper.assertTrue(level.getBiome(pos.above()).is(biome), "biome must be " + biome.location());
        }

        private void fillBiome(ResourceKey<Biome> biome) {
            FillBiomeCommand.fill(
                            level,
                            pos.offset(-8, -8, -8),
                            pos.offset(8, 8, 8),
                            level.registryAccess()
                                    .registryOrThrow(Registries.BIOME)
                                    .getHolderOrThrow(biome))
                    .orThrow();
        }

        void set(BlockPos target, BlockState state) {
            BlockState previous = level.getBlockState(target);
            restore.push(() -> level.setBlock(target, previous, FLAGS));
            level.setBlock(target, state, FLAGS);
        }

        void assertShare(BlockState crop, double expected, String name) {
            assertShare(level, pos, crop, expected, name);
        }

        /**
         * Checks which share of growth attempts is let through. The limit is four standard errors, and the closest two
         * speeds in these tests are more than twice as far apart.
         */
        void assertShare(ServerLevel where, BlockPos target, BlockState crop, double expected, String name) {
            where.random.setSeed(SEED);
            int accepted = 0;
            for (int i = 0; i < ATTEMPTS; i++) {
                if (CommonHooks.canCropGrow(where, target, crop, true)) {
                    accepted++;
                }
            }
            double actual = accepted / (double) ATTEMPTS;
            double limit = 4 * Math.sqrt(expected * (1 - expected) / ATTEMPTS);
            helper.assertTrue(
                    Math.abs(actual - expected) <= limit, name + ": expected a share of " + expected + ", was " + actual);
        }

        @Override
        public void close() {
            TestChunks.removeLamps(helper, pos.offset(-8, -8, -8), pos.offset(8, 8, 8));
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
