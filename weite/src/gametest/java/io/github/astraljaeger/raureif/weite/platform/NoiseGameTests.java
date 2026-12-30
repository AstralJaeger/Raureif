package io.github.astraljaeger.raureif.weite.platform;

import io.github.astraljaeger.raureif.weite.domain.Factors;
import io.github.astraljaeger.raureif.weite.domain.Part;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Which noises of a dimension are stretched, and what happens if that is not possible. */
@GameTestHolder(WeiteMod.ID)
@PrefixGameTestTemplate(false)
public final class NoiseGameTests {
    private static final String TEMPLATE = "empty";
    private static final long SEED = 42;
    private static final Factors B = new Factors(3, 3, 1);

    private NoiseGameTests() {}

    private static NoiseGeneratorSettings settings(LevelStem stem) {
        return ((NoiseBasedChunkGenerator) stem.generator()).generatorSettings().value();
    }

    private static HolderGetter<NormalNoise.NoiseParameters> noises(TestLevels levels) {
        return levels.server.registryAccess().lookupOrThrow(Registries.NOISE);
    }

    static RandomState usual(TestLevels levels, LevelStem stem) {
        return RandomState.create(settings(stem), noises(levels), SEED);
    }

    /** As the game creates it for a dimension. */
    private static RandomState state(
            TestLevels levels, ResourceKey<Level> dimension, LevelStem stem, NoiseGeneratorSettings settings) {
        return Stretching.whileCreating(
                dimension, stem.generator(), () -> RandomState.create(settings, noises(levels), SEED));
    }

    /** The answers of a dimension at many places. */
    private static double[] climate(RandomState state) {
        Climate.Sampler sampler = state.sampler();
        double[] values = new double[600];
        for (int i = 0; i < 100; i++) {
            DensityFunction.FunctionContext place =
                    new DensityFunction.SinglePointContext(i * 977 - 40_000, 40, i * 1_409 - 60_000);
            values[i * 6] = sampler.temperature().compute(place);
            values[i * 6 + 1] = sampler.humidity().compute(place);
            values[i * 6 + 2] = sampler.continentalness().compute(place);
            values[i * 6 + 3] = sampler.erosion().compute(place);
            values[i * 6 + 4] = sampler.weirdness().compute(place);
            values[i * 6 + 5] = sampler.depth().compute(place);
        }
        return values;
    }

    private static boolean isSame(RandomState one, RandomState other) {
        return Arrays.equals(climate(one), climate(other));
    }

    /** Whether a noise is the same, only this many times as large. */
    private static void assertLarger(
            GameTestHelper helper, RandomState larger, RandomState usual, ResourceKey<NormalNoise.NoiseParameters> noise, double factor) {
        for (int i = 1; i < 50; i++) {
            double x = i * 37.3;
            double z = i * -91.7;
            helper.assertTrue(
                    Math.abs(larger.getOrCreateNoise(noise).getValue(x * factor, 0, z * factor)
                                    - usual.getOrCreateNoise(noise).getValue(x, 0, z))
                            < 1e-9,
                    noise.location() + " is not " + factor + " times as large");
        }
    }

    @GameTest(template = TEMPLATE)
    public static void eachPartHasItsFactor(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper)) {
            LevelStem stem = levels.overworld();
            RandomState usual = RandomState.create(settings(stem), noises(levels), SEED);
            for (Factors factors : List.of(B, new Factors(3, 1, 1), new Factors(4, 2, 2), new Factors(1.5, 1, 4), new Factors(1, 4, 1))) {
                ResourceKey<Level> dimension = TestLevels.next();
                WorldFactors world = levels.world(factors, List.of(dimension));
                RandomState larger = state(levels, dimension, stem, settings(stem));
                assertLarger(helper, larger, usual, Noises.TEMPERATURE, factors.climate());
                assertLarger(helper, larger, usual, Noises.VEGETATION, factors.climate());
                assertLarger(helper, larger, usual, Noises.EROSION, factors.mountains());
                assertLarger(helper, larger, usual, Noises.CONTINENTALNESS, factors.continents());
                for (ResourceKey<NormalNoise.NoiseParameters> other :
                        List.of(Noises.RIDGE, Noises.SHIFT, Noises.CAVE_CHEESE, Noises.SURFACE, Noises.ORE_GAP, Noises.JAGGED)) {
                    assertLarger(helper, larger, usual, other, 1);
                }
                helper.assertValueEqual(
                        world.sizes().get(dimension),
                        new WorldFactors.Size(factors, factors, WorldFactors.Note.LARGER),
                        "what is written down");
                helper.assertFalse(world.hasProblem(), "a problem");
            }
        }
        helper.succeed();
    }

    /** So biomes still fit to the land, and all that changes is where they are. */
    @GameTest(template = TEMPLATE)
    public static void onlyWhatIsAskedForMovesTheLand(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper)) {
            LevelStem stem = levels.overworld();
            NoiseBasedChunkGenerator generator = (NoiseBasedChunkGenerator) stem.generator();
            Supplier<int[]> heights = () -> {
                RandomState state = state(levels, TestLevels.dimension("land"), stem, settings(stem));
                int[] all = new int[12];
                for (int i = 0; i < all.length; i++) {
                    all[i] = generator.getBaseHeight(
                            i * 731 - 4_000, i * -503 + 2_000, Heightmap.Types.OCEAN_FLOOR_WG, levels.server.overworld(), state);
                }
                return all;
            };
            List<ResourceKey<Level>> land = List.of(TestLevels.dimension("land"));
            levels.world(Factors.USUAL, land);
            int[] usual = heights.get();
            levels.world(new Factors(3, 1, 1), land);
            helper.assertTrue(Arrays.equals(heights.get(), usual), "larger climate zones must not move the land");
            levels.world(new Factors(1, 3, 1), land);
            helper.assertFalse(Arrays.equals(heights.get(), usual), "mountain areas are as before");
            levels.world(new Factors(1, 1, 3), land);
            helper.assertFalse(Arrays.equals(heights.get(), usual), "continents are as before");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void otherDimensionsStayAsTheyAre(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper)) {
            Map<ResourceKey<Level>, LevelStem> dimensions = Map.of(
                    Level.NETHER, levels.stem(WorldPresets.NORMAL, LevelStem.NETHER),
                    Level.END, levels.stem(WorldPresets.NORMAL, LevelStem.END),
                    TestLevels.dimension("of_another_mod"), levels.overworld());
            WorldFactors world = levels.world(B, List.of(Level.OVERWORLD));
            dimensions.forEach((dimension, stem) -> {
                RandomState usual = RandomState.create(settings(stem), noises(levels), SEED);
                helper.assertTrue(
                        isSame(state(levels, dimension, stem, settings(stem)), usual), "changed: " + dimension.location());
                world.loaded(dimension);
            });
            helper.assertValueEqual(world.sizes().keySet(), Set.of(Level.OVERWORLD), "dimensions in the file");
            // But a pack can name them. The noises of the Nether are made in another way.
            levels.world(new Factors(3, 1, 1), List.of(Level.NETHER));
            LevelStem nether = dimensions.get(Level.NETHER);
            RandomState usual = RandomState.create(settings(nether), noises(levels), SEED);
            RandomState larger = state(levels, Level.NETHER, nether, settings(nether));
            for (int i = 1; i < 50; i++) {
                double expected = usual.sampler().temperature().compute(new DensityFunction.SinglePointContext(i * 90, 0, i * -60));
                double found = larger.sampler().temperature().compute(new DensityFunction.SinglePointContext(i * 270, 0, i * -180));
                helper.assertTrue(Math.abs(expected - found) < 1e-9, "the Nether is not three times as large");
            }
            // It has no mountain areas, and the End has no climate at all. That is no problem that somebody could solve.
            WorldFactors both = levels.world(B, List.of(Level.NETHER, Level.END));
            for (ResourceKey<Level> dimension : List.of(Level.NETHER, Level.END)) {
                state(levels, dimension, dimensions.get(dimension), settings(dimensions.get(dimension)));
            }
            helper.assertValueEqual(
                    both.sizes(),
                    Map.of(
                            Level.NETHER, new WorldFactors.Size(new Factors(3, 1, 1), B, WorldFactors.Note.LARGER),
                            Level.END, new WorldFactors.Size(Factors.USUAL, B, WorldFactors.Note.NO_NOISES)),
                    "what the Nether and the End have");
            helper.assertFalse(both.hasProblem(), "that is no problem");
        }
        helper.succeed();
    }

    /** All the way through the game, so this fails if a mixin is not in place. */
    @GameTest(template = TEMPLATE)
    public static void theGameCreatesLargerDimensions(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(SEED)) {
            ResourceKey<Level> larger = TestLevels.next();
            ResourceKey<Level> usual = TestLevels.next();
            WorldFactors world = levels.world(B, List.of(larger));
            LevelStem stem = levels.overworld();
            ServerLevel level = levels.level(larger, stem);
            world.loaded(larger);
            helper.assertValueEqual(world.sizes().get(larger).note(), WorldFactors.Note.LARGER, "after creating the level");
            helper.assertTrue(
                    isSame(level.getChunkSource().randomState(), state(levels, larger, stem, settings(stem))), "noises of the level");
            helper.assertTrue(
                    isSame(
                            levels.level(usual, stem).getChunkSource().randomState(),
                            RandomState.create(settings(stem), noises(levels), SEED)),
                    "a level that nobody has named");
        }
        helper.succeed();
    }

    private static NoiseGeneratorSettings with(NoiseGeneratorSettings settings, NoiseRouter router) {
        return new NoiseGeneratorSettings(
                settings.noiseSettings(),
                settings.defaultBlock(),
                settings.defaultFluid(),
                router,
                settings.surfaceRule(),
                settings.spawnTarget(),
                settings.seaLevel(),
                settings.disableMobGeneration(),
                settings.aquifersEnabled(),
                settings.oreVeinsEnabled(),
                settings.useLegacyRandomSource());
    }

    private static NoiseRouter with(NoiseRouter router, DensityFunction temperature, DensityFunction erosion) {
        return new NoiseRouter(
                router.barrierNoise(),
                router.fluidLevelFloodednessNoise(),
                router.fluidLevelSpreadNoise(),
                router.lavaNoise(),
                temperature,
                router.vegetation(),
                router.continents(),
                erosion,
                router.depth(),
                router.ridges(),
                router.initialDensityWithoutJaggedness(),
                router.finalDensity(),
                router.veinToggle(),
                router.veinRidged(),
                router.veinGap());
    }

    /** A biome mod that brings its own noise for the temperature. Nobody has told Weite about it. */
    @GameTest(template = TEMPLATE)
    public static void noisesOfUnknownModsAreFound(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper)) {
            LevelStem stem = levels.overworld();
            NoiseRouter router = settings(stem).noiseRouter();
            DensityFunction own = DensityFunctions.add(
                    DensityFunctions.constant(0.1),
                    DensityFunctions.flatCache(DensityFunctions.noise(noises(levels).getOrThrow(Noises.ICEBERG_PILLAR), 0.1, 0)));
            NoiseGeneratorSettings settings = with(settings(stem), with(router, own, router.erosion()));
            helper.assertValueEqual(
                    Stretching.parts(settings.noiseRouter()),
                    Map.of(
                            Noises.ICEBERG_PILLAR, Part.CLIMATE,
                            Noises.VEGETATION, Part.CLIMATE,
                            Noises.EROSION, Part.MOUNTAINS,
                            Noises.CONTINENTALNESS, Part.CONTINENTS),
                    "what each noise is for");
            ResourceKey<Level> dimension = TestLevels.next();
            WorldFactors world = levels.world(B, List.of(dimension));
            RandomState larger = state(levels, dimension, stem, settings);
            assertLarger(helper, larger, RandomState.create(settings, noises(levels), SEED), Noises.ICEBERG_PILLAR, 3);
            assertLarger(helper, larger, RandomState.create(settings, noises(levels), SEED), Noises.TEMPERATURE, 1);
            helper.assertValueEqual(world.factors(dimension), B, "written down");
        }
        helper.succeed();
    }

    /** As in Tectonic: the ridges depend on the mountains, and only the noise that nothing else uses stays as it is. */
    @GameTest(template = TEMPLATE)
    public static void mountainsGrowAlthoughRidgesFollowThem(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper)) {
            LevelStem stem = levels.overworld();
            NoiseRouter router = settings(stem).noiseRouter();
            NoiseGeneratorSettings settings = with(
                    settings(stem),
                    new NoiseRouter(
                            router.barrierNoise(),
                            router.fluidLevelFloodednessNoise(),
                            router.fluidLevelSpreadNoise(),
                            router.lavaNoise(),
                            router.temperature(),
                            router.vegetation(),
                            router.continents(),
                            router.erosion(),
                            router.depth(),
                            DensityFunctions.add(router.ridges(), DensityFunctions.add(router.erosion(), router.temperature())),
                            router.initialDensityWithoutJaggedness(),
                            router.finalDensity(),
                            router.veinToggle(),
                            router.veinRidged(),
                            router.veinGap()));
            ResourceKey<Level> dimension = TestLevels.next();
            WorldFactors world = levels.world(B, List.of(dimension));
            RandomState larger = state(levels, dimension, stem, settings);
            RandomState usual = RandomState.create(settings, noises(levels), SEED);
            assertLarger(helper, larger, usual, Noises.EROSION, 3);
            assertLarger(helper, larger, usual, Noises.TEMPERATURE, 3);
            assertLarger(helper, larger, usual, Noises.RIDGE, 1);
            helper.assertValueEqual(world.factors(dimension), B, "written down");
        }
        helper.succeed();
    }

    /** What does not work is written down as usual, and everything that does work stays. */
    @GameTest(template = TEMPLATE)
    public static void partsWithoutEffectStayAsUsual(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper)) {
            LevelStem stem = levels.overworld();
            NoiseRouter router = settings(stem).noiseRouter();
            ResourceKey<Level> dimension = TestLevels.next();
            WorldFactors world = levels.world(B, List.of(dimension));
            NoiseGeneratorSettings flat =
                    with(settings(stem), with(router, router.temperature(), DensityFunctions.constant(0.5)));
            state(levels, dimension, stem, flat);
            helper.assertValueEqual(
                    world.sizes().get(dimension),
                    new WorldFactors.Size(new Factors(3, 1, 1), B, WorldFactors.Note.LARGER),
                    "a world without mountain areas");
            helper.assertFalse(world.hasProblem(), "nothing is wrong there");
            // Half of the climate would grow, and the other half does not come from noises.
            ResourceKey<Level> half = TestLevels.next();
            WorldFactors other = levels.world(B, List.of(half));
            NoiseGeneratorSettings strange =
                    with(settings(stem), with(router, DensityFunctions.endIslands(1), router.erosion()));
            RandomState state = state(levels, half, stem, strange);
            helper.assertValueEqual(
                    other.sizes().get(half),
                    new WorldFactors.Size(new Factors(1, 3, 1), B, WorldFactors.Note.FAILED),
                    "without a noise for the temperature");
            assertLarger(helper, state, RandomState.create(strange, noises(levels), SEED), Noises.VEGETATION, 1);
            helper.assertTrue(other.hasProblem(), "nobody is told");
            // If that happens to a world that had it, it keeps what it can.
            ResourceKey<Level> later = TestLevels.next();
            other = levels.world(B, List.of(later));
            state(levels, later, stem, settings(stem));
            state = state(levels, later, stem, strange);
            helper.assertValueEqual(other.broken(later), Set.of(Part.CLIMATE), "what no longer works");
            assertLarger(helper, state, RandomState.create(strange, noises(levels), SEED), Noises.VEGETATION, 3);
        }
        helper.succeed();
    }

    /** Another mod does not let the game create its noises, or keeps copies of them. */
    @GameTest(template = TEMPLATE)
    public static void aNewWorldThatCannotBeLargerIsUsualForGood(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper)) {
            LevelStem stem = levels.overworld();
            RandomState copy = RandomState.create(settings(stem), noises(levels), SEED);
            AtomicBoolean first = new AtomicBoolean(true);
            Deque<RandomState> copies = new ArrayDeque<>(List.of(usual(levels, stem), usual(levels, stem)));
            List<Supplier<RandomState>> others = List.of(
                    () -> copy, // the place of the second mixin is gone
                    () -> Stretching.create(settings(stem), () -> copy), // that of the third
                    () -> Stretching.create(settings(stem), () -> { // all are there, but the world does not listen
                        RandomState created = usual(levels, stem);
                        if (first.getAndSet(false)) {
                            helper.assertFalse(isSame(created, copy), "nothing was stretched, so this proves nothing");
                        }
                        return copy;
                    }),
                    () -> Stretching.create(settings(stem), () -> { // the world has copied the noises as they were
                        RandomState created = usual(levels, stem);
                        RandomState copied = copies.pop();
                        for (ResourceKey<NormalNoise.NoiseParameters> noise :
                                List.of(Noises.TEMPERATURE, Noises.VEGETATION, Noises.EROSION)) {
                            NormalNoise from = created.getOrCreateNoise(noise);
                            NormalNoise to = copied.getOrCreateNoise(noise);
                            to.first.lowestFreqInputFactor = from.first.lowestFreqInputFactor;
                            to.second.lowestFreqInputFactor = from.second.lowestFreqInputFactor;
                        }
                        return copied;
                    }));
            for (Supplier<RandomState> other : others) {
                ResourceKey<Level> dimension = TestLevels.next();
                WorldFactors world = levels.world(B, List.of(dimension));
                helper.assertTrue(
                        isSame(Stretching.whileCreating(dimension, stem.generator(), other), RandomState.create(settings(stem), noises(levels), SEED)),
                        "the world has other noises than what is written down");
                assertFailed(helper, world, dimension);
                // The next start, with everything in place again
                RandomState later = state(levels, dimension, stem, settings(stem));
                helper.assertTrue(isSame(later, copy), "the land has changed after an update");
                assertFailed(helper, world, dimension);
            }
            // Not even the first mixin is there, so nobody has said anything until the dimension is loaded.
            ResourceKey<Level> dimension = TestLevels.next();
            ServerLevel level = levels.level(dimension, stem);
            WorldFactors world = levels.world(B, List.of(dimension));
            levels.later(() -> NeoForge.EVENT_BUS.post(new LevelEvent.Unload(level)));
            NeoForge.EVENT_BUS.post(new LevelEvent.Load(level));
            assertFailed(helper, world, dimension);
        }
        helper.succeed();
    }

    private static void assertFailed(GameTestHelper helper, WorldFactors world, ResourceKey<Level> dimension) {
        helper.assertValueEqual(
                world.sizes().get(dimension),
                new WorldFactors.Size(Factors.USUAL, B, WorldFactors.Note.FAILED),
                "a new world that cannot be larger");
        helper.assertTrue(world.hasProblem(), "nobody is told");
    }

    @GameTest(template = TEMPLATE)
    public static void worldTypesWithoutClimateOrAlreadyLarger(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(SEED)) {
            ResourceKey<Level> flat = TestLevels.next();
            ResourceKey<Level> large = TestLevels.next();
            WorldFactors world = levels.world(B, List.of(flat, large));
            levels.level(flat, levels.stem(WorldPresets.FLAT, LevelStem.OVERWORLD));
            LevelStem stem = levels.stem(WorldPresets.LARGE_BIOMES, LevelStem.OVERWORLD);
            RandomState state = levels.level(large, stem).getChunkSource().randomState();
            helper.assertValueEqual(
                    world.sizes(),
                    Map.of(
                            flat, new WorldFactors.Size(Factors.USUAL, B, WorldFactors.Note.NO_NOISES),
                            large, new WorldFactors.Size(Factors.USUAL, B, WorldFactors.Note.LARGE_BIOMES)),
                    "worlds that stay as they are");
            helper.assertTrue(isSame(state, RandomState.create(settings(stem), noises(levels), SEED)), "large biomes twice");
            helper.assertFalse(world.hasProblem(), "that is no problem");
        }
        helper.succeed();
    }
}
