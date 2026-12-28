package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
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
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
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

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void seasonsSlowOutdoorCrops(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setSeason("spring");
            session.assertShare(WHEAT, 1.2 / 3, "spring");
            session.setSeason("summer");
            session.assertShare(WHEAT, 1.0 / 3, "summer");
            session.setSeason("fall");
            session.assertShare(WHEAT, 0.8 / 3, "fall");
            session.setSeason("winter");
            session.assertShare(WHEAT, 0, "winter");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void glassAndHeatHelpInWinter(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockState campfire = Blocks.CAMPFIRE.defaultBlockState();
            session.setSeason("winter");
            session.set(session.pos.east(8), campfire);
            session.assertShare(WHEAT, 0, "campfire without a roof");
            session.set(session.pos.above(5), Blocks.GLASS.defaultBlockState());
            session.assertShare(WHEAT, 1.0 / 3, "glass and campfire 8 blocks away");
            session.set(session.pos.east(8), campfire.setValue(BlockStateProperties.LIT, false));
            session.assertShare(WHEAT, 0.5 / 3, "glass and unlit campfire");
            session.set(session.pos.east(8), Blocks.AIR.defaultBlockState());
            session.set(session.pos.east(9), campfire);
            session.assertShare(WHEAT, 0.5 / 3, "glass and campfire 9 blocks away");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void glassAndHeatChangeNothingOutsideWinter(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.set(session.pos.above(5), Blocks.GLASS.defaultBlockState());
            session.set(session.pos.east(2), Blocks.CAMPFIRE.defaultBlockState());
            session.setSeason("spring");
            session.assertShare(WHEAT, 1.2 / 3, "spring");
            session.setSeason("fall");
            session.assertShare(WHEAT, 0.8 / 3, "fall");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void dimensionWithoutSeasonsHasNoWinter(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setSeason("winter");
            ServerLevel nether = session.level.getServer().getLevel(Level.NETHER);
            helper.assertFalse(ClimateApi.get().hasSeasons(nether), "the Nether must have no seasons");
            BlockState wart = Blocks.NETHER_WART.defaultBlockState();
            session.assertShare(nether, session.pos, wart, 1.0 / 3, "nether wart");
            // Has an entry with speed 100 in the data map of this source set.
            session.assertShare(nether, session.pos, Blocks.DEAD_BUSH.defaultBlockState(), 1, "speed 100");
        }
        helper.succeed();
    }

    /** As in vanilla's height map for rain. A plant with only its own block of water above it is still outdoors. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void waterCountsAsRoof(GameTestHelper helper) {
        BlockState kelp = Blocks.KELP.defaultBlockState();
        try (Session session = new Session(helper)) {
            session.setSeason("winter");
            session.set(session.pos, Blocks.WATER.defaultBlockState());
            session.assertShare(kelp, 0, "kelp that grows into the top block of water");
            session.set(session.pos.above(), Blocks.WATER.defaultBlockState());
            session.assertShare(kelp, 0.5 / 3, "kelp in deeper water");
        }
        helper.succeed();
    }

    /**
     * The entries are in this source set, in {@code data_maps/block/crop_growth.json}. Fern and dead bush are no crops,
     * but the event accepts any block, and so no real crop is changed in a development world.
     */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void dataMapReplacesSingleSeasons(GameTestHelper helper) {
        BlockState fern = Blocks.FERN.defaultBlockState();
        BlockState deadBush = Blocks.DEAD_BUSH.defaultBlockState();
        try (Session session = new Session(helper)) {
            session.setSeason("fall");
            session.assertShare(fern, 0.8 / 3, "season that is left out");
            session.setSeason("winter");
            session.assertShare(fern, 0.6 / 3, "own speed in winter");
            session.assertShare(deadBush, 1, "speed 100");
            session.set(session.pos.above(2), Blocks.GLASS.defaultBlockState());
            session.assertShare(fern, 0.6 / 3, "own speed is higher than below glass");
            session.set(session.pos.east(), Blocks.CAMPFIRE.defaultBlockState());
            session.assertShare(fern, 1.0 / 3, "own speed is lower than with heat");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void dataMapRejectsInvalidValues(GameTestHelper helper) {
        for (String valid : List.of("{}", "{\"winter\": 0}", "{\"spring\": 100}", "{\"field_from_a_later_version\": 1}")) {
            helper.assertTrue(isValid(valid), "must be accepted: " + valid);
        }
        for (String invalid : List.of("{\"winter\": -0.1}", "{\"spring\": 100.1}", "{\"fall\": \"slow\"}", "1")) {
            helper.assertFalse(isValid(invalid), "must be rejected: " + invalid);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void settingsChangeTheSpeed(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            helper.assertTrue(WetterConfig.GROWTH.getDefault(), "growth must be on by default");
            helper.assertValueEqual(WetterConfig.SLOWDOWN.getDefault(), 3.0, "default slowdown");
            session.setSeason("summer");
            WetterConfig.SLOWDOWN.set(6.0);
            session.assertShare(WHEAT, 1.0 / 6, "slowdown 6");
            WetterConfig.SLOWDOWN.set(1.0);
            session.assertShare(WHEAT, 1, "slowdown 1 in summer");
            session.setSeason("spring");
            session.assertShare(WHEAT, 1, "slowdown 1 in spring, limited to vanilla speed");
            session.setSeason("fall");
            session.assertShare(WHEAT, 0.8, "slowdown 1 in fall");
            session.setSeason("winter");
            WetterConfig.GROWTH.set(false);
            session.assertShare(WHEAT, 1, "switched off in winter");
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
                session.setSeason(grows ? "winter" : "summer");
                session.assertShare(WHEAT, grows ? 1 : 0, "another mod says " + decision);
            } finally {
                NeoForge.EVENT_BUS.unregister(otherMod);
            }
        }
        // An accepted attempt must leave the decision to the game, and not force the crop to grow.
        try (Session session = new Session(helper)) {
            session.setSeason("summer");
            for (int i = 0; i < 1000; i++) {
                helper.assertFalse(
                        CommonHooks.canCropGrow(session.level, session.pos, WHEAT, false), "must not force growth");
            }
        }
        helper.succeed();
    }

    /** Calls the real random tick of each plant. In winter none may change, and in summer all must grow. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void allKindsOfPlantsFollowTheSeasons(GameTestHelper helper) {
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
            for (boolean winter : new boolean[] {true, false}) {
                int[] grown = {0};
                Consumer<CropGrowEvent.Post> counter = event -> grown[0]++;
                NeoForge.EVENT_BUS.addListener(CropGrowEvent.Post.class, counter);
                try (Session session = new Session(helper)) {
                    BlockPos pos = session.pos;
                    session.setSeason(winter ? "winter" : "summer");
                    // Remembers the places the plant can grow into, so that they are cleared afterwards.
                    session.set(pos.above(), plant == Blocks.KELP ? water : air);
                    session.set(pos.below(), below);
                    session.set(pos, plant.defaultBlockState());
                    for (int i = 0; i < 500 && grown[0] == 0; i++) {
                        session.level.getBlockState(pos).randomTick(session.level, pos, session.level.random);
                    }
                    if (winter) {
                        helper.assertValueEqual(grown[0], 0, "growth in winter of " + plant);
                        helper.assertTrue(
                                session.level.getBlockState(pos) == plant.defaultBlockState(),
                                "changed in winter: " + plant);
                    } else {
                        helper.assertTrue(grown[0] > 0, "must grow in summer: " + plant);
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
            session.setSeason("winter");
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
            session.setSeason("winter");
            ChunkPos unloaded = new ChunkPos(session.pos.offset(30_000, 0, 0));
            assertLoaded(helper, unloaded, false);
            session.assertShare(level, unloaded.getBlockAt(8, 150, 8), WHEAT, 0, "crop in an unloaded chunk");
            assertLoaded(helper, unloaded, false);

            // A crop in the corner of the only loaded chunk. The search for heat reaches into three others.
            ChunkPos loaded = new ChunkPos(session.pos.offset(60_000, 0, 0));
            level.getChunk(loaded.x, loaded.z);
            BlockPos corner = loaded.getBlockAt(0, 150, 0);
            session.set(corner.above(), Blocks.GLASS.defaultBlockState());
            session.assertShare(level, corner, WHEAT, 0.5 / 3, "crop next to unloaded chunks");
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
    public static void hydratedWheatTakes72MinutesInSummer(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setSeason("summer");
            WetterConfig.GROWTH.set(false);
            assertMinutes(helper, new WheatField(session, 2).averageMinutes(11), 24, "vanilla, rows");
            WetterConfig.GROWTH.set(true);
            assertMinutes(helper, new WheatField(session, 2).averageMinutes(11), 72, "summer, rows");
            // Vanilla halves the speed if the same crop grows on all sides. The README promises twice the time.
            assertMinutes(helper, new WheatField(session, 1).averageMinutes(6), 144, "summer, solid field");
        }
        helper.succeed();
    }

    /** The rain bonus is a quarter more speed. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void hydratedWheatIsFasterInConstantRain(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setSeason("summer");
            session.setRain(true);
            assertMinutes(helper, new WheatField(session, 2).averageMinutes(11), 72 / 1.25, "summer, rows, rain");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void rainOnTheCropHelps(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setRain(true);
            session.setSeason("spring");
            session.assertShare(WHEAT, 1.25 * 1.2 / 3, "spring");
            WetterConfig.SLOWDOWN.set(1.0);
            session.assertShare(WHEAT, 1, "slowdown 1 in spring, limited to vanilla speed");
            WetterConfig.SLOWDOWN.set(3.0);
            session.setSeason("winter");
            session.assertShare(WHEAT, 0, "winter");
            // Has a speed of 0.6 in winter, in the data map of this source set.
            session.assertShare(Blocks.FERN.defaultBlockState(), 1.25 * 0.6 / 3, "own speed in winter");
            session.setSeason("fall");
            session.assertShare(WHEAT, 1.25 * 0.8 / 3, "fall");
            session.setSeason("summer");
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

    /** It rains in the dimension, but not here. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void desertAndSnowHaveNoRainBonus(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setRain(true);
            session.setSeason("summer");
            for (ResourceKey<Biome> biome : List.of(Biomes.DESERT, Biomes.SNOWY_PLAINS)) {
                session.setBiome(biome);
                session.assertShare(WHEAT, 1.0 / 3, biome.location().getPath());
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

    private static boolean isValid(String json) {
        return CropSpeeds.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json))
                .isSuccess();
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
            SeasonInfo date = ClimateApi.get().season(level);
            boolean growth = WetterConfig.GROWTH.getAsBoolean();
            double slowdown = WetterConfig.SLOWDOWN.getAsDouble();
            restore.push(() -> {
                runSeasonCommand(date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason());
                WetterConfig.GROWTH.set(growth);
                WetterConfig.SLOWDOWN.set(slowdown);
                level.random.setSeed(RandomSource.create().nextLong());
            });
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

        void setSeason(String season) {
            runSeasonCommand(season + " 1");
            helper.assertValueEqual(
                    ClimateApi.get().season(level).season().name().toLowerCase(Locale.ROOT), season, "season");
        }

        private void runSeasonCommand(String arguments) {
            level.getServer()
                    .getCommands()
                    .performPrefixedCommand(
                            level.getServer().createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set " + arguments);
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
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
