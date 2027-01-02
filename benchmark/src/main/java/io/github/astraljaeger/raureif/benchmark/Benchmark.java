package io.github.astraljaeger.raureif.benchmark;

import io.github.astraljaeger.raureif.benchmark.Scenario.Extra;
import io.github.astraljaeger.raureif.benchmark.agent.Probe;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** Goes through all scenarios and measures each tick. The report is a page of Markdown. */
final class Benchmark {
    private static final int MINUTE = 1_200;

    /** Minutes for each scenario. Chunks that are too far away for random ticks are looked at every five minutes. */
    private static final int MINUTES = Integer.parseInt(setting("minutes", "5"));

    /** Ticks until all chunks are there, and until the water in them has stopped running. */
    private static final int LOAD = 3_000;

    /** The first of them last as long as on a real server, because other threads load the chunks. */
    private static final int LOAD_SLOWLY = 400;

    /** Ticks in which the game compiles its code and it turns out which methods the game calls. For each scenario. */
    private static final int WARM_UP = 200;

    /** Ticks of the later flight that players get on at once when they make the land for it, so that much is made together. */
    private static final int JUMP = 100;

    /** Ticks that they stay, so that Raureif brings all the land up to date in the other season, however long it takes. */
    private static final int STAY = 150;

    /** Ticks after a change of the season, in which all chunks are brought up to date at once. */
    private static final int SETTLE = Integer.parseInt(setting("settle", "2000"));

    private static final int REPEAT = Integer.parseInt(setting("repeat", "1"));

    private static final long TICK = 50_000_000;

    /** Milliseconds from which on the report says what a tick was busy with. */
    private static final double SLOW = 5;

    private enum Phase {
        LOADING,
        WARMING_UP,
        FLYING_AHEAD,
        SETTLING,
        MEASURING
    }

    private final boolean hasRaureif = ModList.get().isLoaded("raureif_kern");
    private final Scene scene;
    private final List<Scenario> scenarios = Scenario.named(setting("scenarios", ""));
    private final StringBuilder report = new StringBuilder();
    private final StringBuilder details = new StringBuilder();

    /** Only with Raureif, and only while they are there. */
    @Nullable
    private Devices devices;

    private Phase phase;
    private int round;
    private int index;
    private int tick;

    /** Ticks since the start, only for the messages. */
    private int all;
    private int stay;
    private long started;
    private long garbage;

    private Ticks server;
    private Ticks raureif;
    private Ticks settling;
    private Map<String, Ticks> mods;
    private List<Ticks> minutes;
    private List<String> slow;
    private int skipped;
    private double longestSkipped;
    private double oursInLongestSkipped;

    /** At the end of the last tick, because the server also loads chunks between two ticks. */
    private final long[] nanosBefore = new long[Probe.NANOS.length];

    private final long[] callsBefore = new long[Probe.NANOS.length];

    /** In all ticks that count. */
    private final long[] nanos = new long[Probe.NANOS.length];

    private final long[] calls = new long[Probe.NANOS.length];

    Benchmark(ServerLevel level) {
        scene = new Scene(level);
    }

    private static String setting(String name, String usual) {
        String value = System.getProperty("benchmark." + name, "");
        return value.isEmpty() ? usual : value;
    }

    private static void say(String text) {
        System.out.println("BENCHMARK " + text);
    }

    boolean isDone() {
        return round == REPEAT;
    }

    private Scenario scenario() {
        return scenarios.get(index);
    }

    private boolean is(Extra extra) {
        return scenario().extra() == extra;
    }

    // Each tick

    void beginTick() {
        if (isDone()) {
            return;
        }
        if (phase == null) {
            scene.build();
            phase = Phase.LOADING;
        }
        Probe.server = Thread.currentThread();
        if (Probe.nextTick() && phase == Phase.MEASURING) {
            details.append("- An error has ended a method of Raureif in tick ").append(tick).append(".\n");
        }
        started = System.nanoTime();
        if (phase == Phase.FLYING_AHEAD || phase == Phase.MEASURING && is(Extra.TRAVEL)) {
            scene.travel(tick);
        }
        scene.tickPlayers();
        if (phase != Phase.LOADING && is(Extra.PONDS)) {
            scene.useLargePonds(tick);
        }
        if (phase == Phase.MEASURING && hasHuts()) {
            scene.changeHuts(tick);
        }
        if (phase == Phase.MEASURING && is(Extra.RAINWATER)) {
            scene.changePipes(tick);
        }
    }

    void endTick() {
        if (isDone() || phase == null) {
            return;
        }
        double time = (System.nanoTime() - started) / 1e6;
        boolean hadGarbage = garbageTime() != garbage;
        if (++all % MINUTE == 0) {
            say(phase + ", " + scenario().name() + ", tick " + tick + (scene.seesEverything() ? "" : ", land is missing"));
        }
        scene.afterTick();
        tick++;
        switch (phase) {
            case LOADING -> {
                if (tick < LOAD_SLOWLY) {
                    waitForNextTick();
                }
                if (tick >= LOAD && isLandThere()) {
                    if (hasRaureif) {
                        say(String.format(Locale.ROOT, "the clock takes %.1f ns", Probe.calibrate()));
                    }
                    prepare(Phase.WARMING_UP);
                }
            }
            case WARMING_UP -> {
                if (tick == WARM_UP) {
                    clean();
                    index++;
                    if (index < scenarios.size()) {
                        prepare(Phase.WARMING_UP);
                    } else {
                        index = 0;
                        if (hasRaureif) {
                            Probe.narrow.accept(true);
                            if (Probe.failures > 0) {
                                throw new IllegalStateException("Raureif cannot be measured, see above");
                            }
                        }
                        begin();
                    }
                }
            }
            case FLYING_AHEAD -> {
                tick--;
                if (!isLandThere()) {
                    stay = 0;
                } else if (++stay == STAY) {
                    tick += JUMP;
                    stay = 0;
                }
                if (tick > MINUTE + JUMP) {
                    scene.goHome();
                    prepare(Phase.SETTLING);
                }
            }
            case SETTLING -> {
                settling.add(raureif(null));
                remember();
                if (tick >= SETTLE && isLandThere()) {
                    phase = Phase.MEASURING;
                    startMeasuring();
                }
            }
            case MEASURING -> {
                measure(time, hadGarbage);
                if (tick == length()) {
                    write();
                    clean();
                    next();
                } else {
                    waitForNextTick();
                }
            }
        }
    }

    private int length() {
        return is(Extra.TRAVEL) ? MINUTE : MINUTES * MINUTE;
    }

    /** From here on, everything belongs to the next tick. */
    private void remember() {
        System.arraycopy(Probe.NANOS, 0, nanosBefore, 0, Probe.count());
        System.arraycopy(Probe.CALLS, 0, callsBefore, 0, Probe.count());
        garbage = garbageTime();
    }

    /** As on a server that is not too slow. */
    private void waitForNextTick() {
        remember();
        waitUntil(started + TICK);
    }

    /** If not, there is time for it now. */
    private boolean isLandThere() {
        if (scene.seesEverything()) {
            return true;
        }
        waitUntil(System.nanoTime() + TICK);
        return false;
    }

    /**
     * Takes in chunks meanwhile, as a real server does. A server for tests has no time for that as soon as it falls behind, and
     * then loads hardly anything.
     */
    private void waitUntil(long end) {
        while (System.nanoTime() < end) {
            if (!scene.level.getChunkSource().pollTask()) {
                LockSupport.parkNanos(100_000);
            }
        }
    }

    private static long garbageTime() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream()
                .mapToLong(GarbageCollectorMXBean::getCollectionCount)
                .sum();
    }

    // Scenarios

    private void begin() {
        settling = new Ticks();
        if (is(Extra.TRAVEL)) {
            // The land must be there already, and must have been seen in another season.
            setSeason(scenario().season().equals("winter") ? "summer" : "winter", 18);
            phase = Phase.FLYING_AHEAD;
            tick = 0;
        } else {
            prepare(Phase.SETTLING);
        }
    }

    private void next() {
        index++;
        if (index == scenarios.size()) {
            index = 0;
            round++;
        }
        if (isDone()) {
            save();
        } else {
            begin();
        }
    }

    private void setSeason(String season, int day) {
        if (hasRaureif) {
            scene.run("raureif event stop");
            scene.run("raureif season set " + season + " " + day);
        }
        // A morning, so that all scenarios are by day.
        scene.level.setDayTime(scene.level.getDayTime() / 24_000 * 24_000 + 1_000);
    }

    private void prepare(Phase next) {
        phase = next;
        tick = 0;
        remember();
        setSeason(scenario().season(), scenario().day());
        scene.run(scenario().rain() ? "weather rain 1000000t" : "weather clear 1000000t");
        if (!scenario().startsLate() || next == Phase.WARMING_UP) {
            startEvent();
        }
        scene.keepOnlyOurAnimals();
        scene.lightWorkshops();
        if (is(Extra.FACTORY)) {
            scene.lightFactory();
        }
        if (is(Extra.CAMPFIRES) || is(Extra.DEVICES)) {
            List<BlockPos> heaters =
                    scene.setGreenhouses(Blocks.GLASS, is(Extra.CAMPFIRES) ? Blocks.CAMPFIRE : Blocks.IRON_BLOCK);
            devices = hasRaureif && is(Extra.DEVICES) ? new Devices(scene.level, heaters, false) : null;
        }
        if (hasHuts()) {
            List<BlockPos> huts = scene.setHuts(true);
            devices = hasRaureif ? new Devices(scene.level, huts, is(Extra.ELECTRIC_HUTS)) : null;
        }
        if (is(Extra.STATIONS)) {
            scene.setStations(station());
        }
        if (is(Extra.RAINWATER)) {
            scene.setRainwater(true);
        }
    }

    /** Not there without Raureif, and then this is air. */
    private static Block station() {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse("raureif_warte:weather_station"));
    }

    private boolean hasHuts() {
        return is(Extra.HUTS) || is(Extra.ELECTRIC_HUTS);
    }

    private void startEvent() {
        if (hasRaureif && !scenario().event().isEmpty()) {
            scene.run("raureif event start " + scenario().event());
        }
    }

    private void clean() {
        if (is(Extra.FACTORY)) {
            scene.emptyFactory();
        }
        if (is(Extra.CAMPFIRES) || is(Extra.DEVICES)) {
            scene.setGreenhouses(Blocks.AIR, Blocks.AIR);
        }
        if (hasHuts()) {
            scene.setHuts(false);
        }
        if (is(Extra.STATIONS)) {
            scene.setStations(Blocks.AIR);
        }
        if (is(Extra.RAINWATER)) {
            scene.setRainwater(false);
        }
        if (devices != null) {
            devices.remove();
            devices = null;
        }
        if (is(Extra.TRAVEL)) {
            scene.goHome();
        }
        scene.level.setWeatherParameters(0, 0, false, false);
    }

    // Measuring

    private void startMeasuring() {
        tick = 0;
        startEventIfLate();
        scene.keepOnlyOurAnimals();
        System.gc();
        server = new Ticks();
        raureif = new Ticks();
        mods = new TreeMap<>();
        minutes = new ArrayList<>();
        slow = new ArrayList<>();
        skipped = 0;
        longestSkipped = 0;
        oursInLongestSkipped = 0;
        Arrays.fill(nanos, 0);
        Arrays.fill(calls, 0);
        remember();
    }

    private void startEventIfLate() {
        if (scenario().startsLate()) {
            startEvent();
        }
    }

    /** Milliseconds of Raureif in this tick, also added by mod if there is a map. */
    private double raureif(Map<String, Ticks> byMod) {
        Map<String, Double> sums = new TreeMap<>();
        double all = 0;
        for (int i = 0; i < Probe.count(); i++) {
            double time = (Probe.NANOS[i] - nanosBefore[i]) / 1e6;
            all += time;
            if (byMod != null) {
                sums.merge(mod(Probe.name(i)), time, Double::sum);
            }
        }
        if (byMod != null) {
            sums.forEach((mod, time) -> byMod.computeIfAbsent(mod, key -> new Ticks()).add(time));
        }
        return all;
    }

    private static String mod(String method) {
        return method.substring(0, method.indexOf('/'));
    }

    private void measure(double time, boolean hadGarbage) {
        // The time of a garbage collection belongs to nobody, and it hits whoever is at work.
        if (hadGarbage) {
            skipped++;
            if (time > longestSkipped) {
                longestSkipped = time;
                oursInLongestSkipped = raureif(null);
            }
            return;
        }
        server.add(time);
        double ours = raureif(mods);
        raureif.add(ours);
        for (int i = 0; i < Probe.count(); i++) {
            nanos[i] += Probe.NANOS[i] - nanosBefore[i];
            calls[i] += Probe.CALLS[i] - callsBefore[i];
        }
        int minute = (tick - 1) / MINUTE;
        while (minutes.size() <= minute) {
            minutes.add(new Ticks());
        }
        minutes.get(minute).add(ours);
        if (ours > SLOW && slow.size() < 10) {
            int most = IntStream.range(0, Probe.count())
                    .boxed()
                    .max(Comparator.comparingLong(i -> Probe.NANOS[i] - nanosBefore[i]))
                    .orElseThrow();
            slow.add(String.format(
                    Locale.ROOT, "tick %d: %.1f ms, most of it in %s", tick, ours, Probe.name(most)));
        }
    }

    private void write() {
        String name = scenario().name();
        String row = "| " + name + " | " + (hasRaureif ? raureif + " | " : "") + server + " |";
        say(row);
        report.append(row).append('\n');
        details.append("\n## ").append(name).append("\n\n").append(scene.describe()).append(".\n\n");
        if (hasRaureif) {
            describeRaureif();
        }
        details.append(String.format(
                Locale.ROOT,
                "- Ticks left out because of a garbage collection: %d, the longest with %.0f ms, of which %.0f ms in Raureif\n",
                skipped,
                longestSkipped,
                oursInLongestSkipped));
    }

    private void describeRaureif() {
        details.append("- By minute:");
        minutes.forEach(minute -> details.append(String.format(Locale.ROOT, " %.3f", minute.average())));
        details.append("\n- While chunks are brought up to date after the change of the season, before all this: ")
                .append(settling).append('\n');
        if (devices != null) {
            details.append(devices.describe());
        }
        slow.forEach(text -> details.append("- Slow ").append(text).append('\n'));
        details.append("\n| Mod | Average | Slowest 1% | Slowest |\n| --- | --- | --- | --- |\n");
        mods.forEach((mod, ticks) -> {
            if (!ticks.isEmpty()) {
                details.append("| ").append(mod).append(" | ").append(ticks).append(" |\n");
            }
        });
        details.append("\n| Method | ms per tick | Calls per tick |\n| --- | --- | --- |\n");
        IntStream.range(0, Probe.count())
                .boxed()
                .filter(i -> nanos[i] > 0)
                .sorted(Comparator.comparingLong(i -> -nanos[i]))
                .limit(15)
                .forEach(i -> details.append(String.format(
                        Locale.ROOT,
                        "| %s | %.4f | %.1f |\n",
                        Probe.name(i),
                        nanos[i] / 1e6 / raureif.count(),
                        calls[i] / (double) raureif.count())));
    }

    private void save() {
        String columns = hasRaureif
                ? "| Situation | Raureif, average | Slowest 1% | Slowest | Whole tick, average | Slowest 1% | Slowest |\n"
                        + "| --- | --- | --- | --- | --- | --- | --- |\n"
                : "| Situation | Whole tick, average | Slowest 1% | Slowest |\n| --- | --- | --- | --- |\n";
        Path file = Path.of(System.getProperty("benchmark.report"));
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, "# Milliseconds per tick\n\n" + columns + report + details);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        say("report: " + file);
    }
}
