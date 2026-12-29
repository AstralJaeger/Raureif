package io.github.astraljaeger.raureif.together;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestBatch;
import net.minecraft.gametest.framework.GameTestBatchFactory;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.GlobalTestReporter;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.ModFileScanData;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Type;
import org.slf4j.Logger;

/**
 * Keeps the tests of all mods apart, although they share one world. Before each test, every {@link ModState} is as in a new
 * world. After it, the test fails if something is different, and that is put back for the next one.
 *
 * <p>With a seed ({@code -PtestSeed}), the tests also run in a random order, and each begins at a random date and time.
 */
@Mod(TogetherMod.ID)
public final class TestWorld {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int TICKS_PER_DAY = 24_000;

    /** Four years with seasons of usual length. */
    private static final int DAYS = 576;

    /** More would only hide the first ones. */
    private static final int MOST_SHOWN = 5;

    /** Null if tests are neither in a random order nor at random dates. */
    @Nullable
    private static Long seed;

    private static int day;
    private static List<ModState> states = List.of();

    /** The mods with a test of this name. */
    private static final Map<String, Set<String>> OWNERS = new HashMap<>();

    @Nullable
    private static Look before;

    public TestWorld() {
        NeoForge.EVENT_BUS.addListener(TestWorld::onServerStarting);
    }

    /** The day since the first spring on which the current test begins, from 0. */
    public static int day() {
        return day;
    }

    /** All chunks of a dimension that are loaded now. */
    public static List<LevelChunk> loadedChunks(ServerLevel level) {
        return WorldSnapshot.loadedChunks(level);
    }

    /** From all loaded chunks of a dimension, also in their files. */
    public static void removeData(ServerLevel level, AttachmentType<?> type) {
        for (LevelChunk chunk : loadedChunks(level)) {
            if (chunk.hasData(type)) {
                chunk.removeData(type);
                chunk.setUnsaved(true);
            }
        }
    }

    static List<ModState> states() {
        return states;
    }

    /** The batches are ready now, and none has started. */
    private static void onServerStarting(ServerStartingEvent event) {
        if (!(event.getServer() instanceof GameTestServer server)) {
            return;
        }
        states = findStates();
        findOwners();
        List<TestFunction> tests = new ArrayList<>(Objects.requireNonNull(
                ObfuscationReflectionHelper.<List<TestFunction>, GameTestServer>getPrivateValue(
                        GameTestServer.class, server, "testFunctions")));
        String wanted = System.getProperty("raureif.testSeed");
        Random random = null;
        if (wanted != null) {
            seed = wanted.equals("random") ? new Random().nextInt(1_000_000) : Long.parseLong(wanted);
            random = new Random(seed);
            LOGGER.info("Random order and dates. The same again: -PtestSeed={}", seed);
            // First in an order that is always the same.
            tests.sort(Comparator.comparing(TestFunction::structureName).thenComparing(TestFunction::testName));
            Collections.shuffle(tests, random);
        }
        Map<String, Long> sizes =
                tests.stream().collect(Collectors.groupingBy(TestFunction::batchName, Collectors.counting()));
        tests.replaceAll(test -> watched(test, sizes.get(test.batchName()) == 1));
        List<GameTestBatch> batches =
                new ArrayList<>(GameTestBatchFactory.fromTestFunction(tests, server.overworld()));
        if (random != null) {
            Collections.shuffle(batches, random);
        }
        // Before the listeners of the framework, which start the next batch.
        batches.forEach(batch -> batch.gameTestInfos().forEach(test -> test.addListener(new AfterTest())));
        ObfuscationReflectionHelper.setPrivateValue(GameTestServer.class, server, batches, "testBatches");
    }

    private static List<ModState> findStates() {
        Type wanted = Type.getType(ModState.class);
        return ModList.get().getAllScanData().stream()
                .map(ModFileScanData::getClasses)
                .flatMap(Collection::stream)
                .filter(type -> type.interfaces().contains(wanted))
                .map(type -> create(type.clazz().getClassName()))
                .sorted(Comparator.comparing(ModState::mod))
                .toList();
    }

    private static void findOwners() {
        Type annotation = Type.getType(GameTest.class);
        for (IModFileInfo file : ModList.get().getModFiles()) {
            for (ModFileScanData.AnnotationData found : file.getFile().getScanResult().getAnnotations()) {
                if (found.annotationType().equals(annotation)) {
                    String method = found.memberName();
                    OWNERS.computeIfAbsent(
                                    method.substring(0, method.indexOf('(')).toLowerCase(Locale.ROOT),
                                    name -> new TreeSet<>())
                            .add(file.getMods().get(0).getModId());
                }
            }
        }
    }

    /** Tests with several mods have the ID of this one, but are beside the tests of the mod that they belong to. */
    private static Set<String> owners(TestFunction test) {
        String mod = test.structureName().substring(0, test.structureName().indexOf(':'));
        return mod.equals(TogetherMod.ID) ? OWNERS.getOrDefault(test.testName(), Set.of()) : Set.of(mod);
    }

    private static ModState create(String name) {
        try {
            var constructor = Class.forName(name).getDeclaredConstructor();
            constructor.setAccessible(true);
            return (ModState) constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static TestFunction watched(TestFunction test, boolean isAlone) {
        return new TestFunction(
                test.batchName(),
                test.testName(),
                test.structureName(),
                test.rotation(),
                test.maxTicks(),
                test.setupTicks(),
                test.required(),
                test.manualOnly(),
                test.maxAttempts(),
                test.requiredSuccesses(),
                test.skyAccess(),
                helper -> {
                    begin(helper.getLevel().getServer(), test);
                    test.run(helper);
                    if (!isAlone && !helper.testInfo.isDone()) {
                        throw new GameTestAssertException(
                                "goes on for several ticks, so other tests get in between. It needs a batch of its own");
                    }
                });
    }

    private static void begin(MinecraftServer server, TestFunction test) {
        // By name, because the order within a batch also depends on how fast chunks are loaded.
        Random random = seed == null ? null : new Random(31 * seed + test.testName().hashCode());
        day = random == null ? 0 : random.nextInt(DAYS);
        WorldSnapshot.setDayTime(server.overworld(), random == null ? 0 : random.nextInt(TICKS_PER_DAY));
        reset(server);
        before = new Look(server);
    }

    static void reset(MinecraftServer server) {
        states.forEach(state -> state.reset(server));
    }

    /** The world at one moment. */
    static final class Look {
        private final MinecraftServer server;
        private final WorldSnapshot world;
        private final Map<String, Object> all = new LinkedHashMap<>();
        private final Map<String, Map<String, Object>> onlyOwn = new LinkedHashMap<>();

        Look(MinecraftServer server) {
            this.server = server;
            describe(all, onlyOwn);
            world = new WorldSnapshot(server);
        }

        private void describe(Map<String, Object> forAll, Map<String, Map<String, Object>> forOwn) {
            for (ModState state : states) {
                Map<String, Object> own = new LinkedHashMap<>();
                state.describe(server, new ModState.Report() {
                    @Override
                    public void add(String name, Object value) {
                        forAll.put(state.mod() + " " + name, value);
                    }

                    @Override
                    public void addForOwnTests(String name, Object value) {
                        own.put(state.mod() + " " + name, value);
                    }
                });
                forOwn.put(state.mod(), own);
            }
        }

        /**
         * What is different now.
         *
         * @param owners the mods whose test has run
         */
        List<WorldSnapshot.Leftover> leftovers(Set<String> owners) {
            Map<String, Object> allNow = new LinkedHashMap<>();
            Map<String, Map<String, Object>> ownNow = new LinkedHashMap<>();
            describe(allNow, ownNow);
            List<WorldSnapshot.Leftover> found = new ArrayList<>();
            compare(all, allNow, found);
            onlyOwn.forEach((mod, own) -> {
                if (owners.contains(mod)) {
                    compare(own, ownNow.get(mod), found);
                }
            });
            found.addAll(world.leftovers());
            return found;
        }

        /** The mods put this back before the next test. */
        private static void compare(
                Map<String, Object> before, Map<String, Object> now, List<WorldSnapshot.Leftover> found) {
            now.forEach((name, value) -> {
                if (!value.equals(before.get(name))) {
                    found.add(new WorldSnapshot.Leftover(
                            name + ": " + value + ", was " + before.get(name), () -> {}));
                }
            });
        }
    }

    static String describe(List<WorldSnapshot.Leftover> found) {
        String shown = found.stream()
                .limit(MOST_SHOWN)
                .map(WorldSnapshot.Leftover::text)
                .collect(Collectors.joining("; "));
        return "leaves something behind: " + shown
                + (found.size() > MOST_SHOWN ? "; and " + (found.size() - MOST_SHOWN) + " more" : "");
    }

    private static final class AfterTest implements GameTestListener {
        @Override
        public void testStructureLoaded(GameTestInfo test) {}

        @Override
        public void testPassed(GameTestInfo test, GameTestRunner runner) {
            String left = putBack(test);
            if (left != null) {
                test.fail(new GameTestAssertException(left));
                // The framework believes that it has passed, and only counts it as failed at the end.
                GlobalTestReporter.onTestFailed(test);
            }
        }

        @Override
        public void testFailed(GameTestInfo test, GameTestRunner runner) {
            String left = putBack(test);
            if (left != null) {
                LOGGER.error("{} has failed, and it {}", test.getTestName(), left);
            }
        }

        @Override
        public void testAddedForRerun(GameTestInfo old, GameTestInfo next, GameTestRunner runner) {
            next.addListener(this);
        }

        @Nullable
        private static String putBack(GameTestInfo test) {
            if (before == null) {
                return null;
            }
            List<WorldSnapshot.Leftover> found = before.leftovers(owners(test.getTestFunction()));
            before = null;
            found.forEach(leftover -> leftover.undo().run());
            return found.isEmpty() ? null : describe(found);
        }
    }
}
