package io.github.astraljaeger.raureif.wasser.platform;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Wasser next to the other feature mods, and its presets. These tests only run in the project {@code together}. They reach
 * other mods by commands, settings and names only, because Wasser must not depend on another feature mod.
 */
@GameTestHolder("raureif_together")
@PrefixGameTestTemplate(false)
public final class TogetherGameTests {
    private static final String TEMPLATE = "empty";
    private static final ResourceLocation HEATWAVE = ResourceLocation.fromNamespaceAndPath("raureif_wetter", "heatwave");

    private TogetherGameTests() {}

    /** Wetter makes a new plan afterwards, the same as before. Its weather is that of the plan. */
    private static WaterSession session(GameTestHelper helper) {
        WaterSession session = new WaterSession(helper);
        session.override(KernCalendar.setting("climate.altitudeCooling"), false);
        session.later(() -> {
            session.command("raureif event stop");
            session.command("raureif season set winter 1");
            session.step(1);
        });
        return session;
    }

    @SuppressWarnings("unchecked")
    private static <T> ModConfigSpec.ConfigValue<T> setting(String file, String path) {
        ModConfig config = ModConfigs.getFileMap().get(file);
        return (ModConfigSpec.ConfigValue<T>) ((ModConfigSpec) config.getSpec()).getValues().get(List.of(path.split("\\.")));
    }

    // Ice

    /** What the game does to random columns. It is not a part of Wetter's API, so this finds it by name. */
    private static void turns(WaterSession session, BlockPos from, BlockPos to, int count) {
        ServerLevelData data = (ServerLevelData) session.level.getLevelData();
        try {
            Method turn = Class.forName("io.github.astraljaeger.raureif.wetter.platform.GroundTurn")
                    .getMethod("onTurn", ServerLevel.class, BlockPos.class);
            for (int i = 0; i < count; i++) {
                data.setGameTime(data.getGameTime() + 20); // Wetter changes only some blocks in each tick
                for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                    turn.invoke(null, session.level, pos.immutable());
                }
                session.flow(2);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        session.flow();
    }

    /** Freezes in winter and thaws in summer, and all sources are where they were. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void lakesKeepTheirSourcesOverTheWinter(GameTestHelper helper) {
        for (String when : List.of("full", "holes", "holes in a drought", "strict drought", "holes that fill in winter")) {
            try (WaterSession session = session(helper)) {
                ServerLevelData data = (ServerLevelData) session.level.getLevelData();
                long time = data.getGameTime();
                session.later(() -> data.setGameTime(time));
                BlockPos from = session.at(4, -1, 4);
                BlockPos to = session.at(10, -1, 10);
                session.pool(from, to);
                session.override(WasserConfig.REFILL, 0.0);
                session.override(WasserConfig.RAIN_REFILL, 0.0);
                if (!when.equals("full")) {
                    session.use(200);
                    session.take(from.offset(3, 0, 3));
                    session.take(from.offset(1, 0, 4));
                    session.take(from);
                    session.flow();
                }
                session.override(WasserConfig.DROUGHT_STOPS_SOURCES, when.equals("strict drought"));
                double used = session.used();
                Set<BlockPos> before = sources(session, from, to);
                helper.assertValueEqual(before.size(), when.equals("full") ? 49 : 46, "sources, " + when);

                session.command("raureif season set winter 19");
                TestConditions.hot = when.contains("drought");
                session.step(60);
                helper.assertValueEqual(session.isDrought(), when.contains("drought"), "drought, " + when);
                turns(session, from, to, 60);
                if (when.equals("holes that fill in winter")) {
                    session.override(WasserConfig.REFILL, 1.0);
                    session.pass(60 * WaterSession.MINUTE, false);
                }
                int ice = 0;
                for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                    ice += session.level.getBlockState(pos).is(Blocks.ICE) ? 1 : 0;
                }
                helper.assertTrue(ice > 20, "the lake must freeze, " + when + ": " + ice);

                session.command("raureif season set summer 19");
                session.step(60);
                turns(session, from, to, 60);
                if (when.equals("holes that fill in winter")) {
                    helper.assertValueEqual(sources(session, from, to).size(), 49, "all sources, " + when);
                    continue;
                }
                helper.assertValueEqual(sources(session, from, to), before, "sources after the winter, " + when);
                helper.assertValueEqual(session.used(), used, "it costs nothing, " + when);
                if (when.equals("holes")) {
                    // The holes still wait, and fill as soon as there is water.
                    session.override(WasserConfig.REFILL, 60.0);
                    session.step(200);
                    session.flow();
                    helper.assertValueEqual(sources(session, from, to).size(), 49, "all sources");
                }
            }
        }
        helper.succeed();
    }

    private static Set<BlockPos> sources(WaterSession session, BlockPos from, BlockPos to) {
        Set<BlockPos> sources = new TreeSet<>();
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (session.isSource(pos)) {
                sources.add(pos.immutable());
            }
        }
        return sources;
    }

    // Weather

    /** The heatwave of Wetter starts a drought by the default settings, and the next rain ends it. */
    @GameTest(template = TEMPLATE)
    public static void heatwavesStartDroughts(GameTestHelper helper) {
        for (boolean rainOfWetter : new boolean[] {true, false}) {
            try (WaterSession session = session(helper)) {
                session.override(setting("raureif_wetter-server.toml", "rain.enabled"), rainOfWetter);
                WasserConfig.HEAT.set(WasserConfig.HEAT.getDefault());
                session.command("raureif season set summer 10");
                session.step(60);
                helper.assertFalse(session.isDrought(), "before");
                session.command("raureif event start heatwave");
                session.step(60);
                Set<ResourceLocation> conditions = ClimateApi.get().conditions(session.level);
                helper.assertTrue(conditions.contains(HEATWAVE), "the heatwave must be there");
                helper.assertTrue(session.isDrought(), "in the heatwave");
                session.command("raureif event stop");
                session.step(60);
                helper.assertTrue(session.isDrought(), "after it, until it rains");
                session.level.setRainLevel(1);
                session.step(40);
                helper.assertFalse(session.isDrought(), "in the rain");
            }
        }
        helper.succeed();
    }

    /** With the setting for it, the heatwave of Wetter also keeps small water from renewing. */
    @GameTest(template = TEMPLATE)
    public static void heatwavesCanStopNewSources(GameTestHelper helper) {
        for (boolean stops : new boolean[] {true, false}) {
            try (WaterSession session = session(helper)) {
                session.override(WasserConfig.DROUGHT_STOPS_SOURCES, stops);
                WasserConfig.HEAT.set(WasserConfig.HEAT.getDefault());
                BlockPos corner = session.at(6, -1, 6);
                session.pool(corner, corner.offset(1, 0, 1));
                session.command("raureif season set summer 10");
                session.step(60);
                session.command("raureif event start heatwave");
                session.step(60);
                session.take(corner);
                session.flow();
                helper.assertValueEqual(session.isSource(corner), !stops, "renews, with stopsNewSources " + stops);
                session.command("raureif event stop");
                session.level.setRainLevel(1);
                session.step(60);
                session.flow();
                helper.assertTrue(session.isSource(corner), "in the rain, with stopsNewSources " + stops);
            }
        }
        helper.succeed();
    }

    /** Both mods answer the same command, Wasser first. */
    @GameTest(template = TEMPLATE)
    public static void bothModsAnswerTheCommand(GameTestHelper helper) {
        try (WaterSession session = session(helper)) {
            List<String> mods = session.ask(session.at(8, 0, 8), "raureif water").stream()
                    .map(line -> ((TranslatableContents) line.getContents()).getKey().split("\\.")[1])
                    .distinct()
                    .toList();
            helper.assertValueEqual(mods, List.of("raureif_wasser", "raureif_wetter"), "mods that answer");
        }
        helper.succeed();
    }

    // Presets

    /** All settings of a preset, as the game would read them in a new world. */
    private static void usePreset(WaterSession session, String name) {
        Path folder = Path.of(System.getProperty("raureif.repository"), "presets", name);
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(file -> file.toString().endsWith(".toml")).toList()) {
                apply(session, file.getFileName().toString(), "", new TomlParser().parse(Files.readString(file)));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void apply(WaterSession session, String file, String prefix, UnmodifiableConfig config) {
        for (UnmodifiableConfig.Entry entry : config.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof UnmodifiableConfig section) {
                apply(session, file, prefix + entry.getKey() + ".", section);
            } else {
                session.override(setting(file, prefix + entry.getKey()), value);
            }
        }
    }

    /** A new player with nothing but this pool can do with it what they want, in every season and in a heatwave. */
    @GameTest(template = TEMPLATE)
    public static void nobodyGetsStuckInSkyblock(GameTestHelper helper) {
        for (String season : List.of("spring", "summer", "fall", "winter")) {
            try (WaterSession session = session(helper)) {
                usePreset(session, "skyblock");
                WasserConfig.HEAT.set(WasserConfig.HEAT.getDefault());
                session.setBiome(Biomes.THE_VOID);
                session.command("raureif season set " + season + " 19");
                session.command("raureif event start heatwave");
                session.step(60);
                helper.assertFalse(session.isDrought(), "a drought in " + season);
                BlockPos corner = session.at(6, -1, 6);
                session.pool(corner, corner.offset(1, 0, 1));
                Random random = new Random(season.hashCode());
                for (int i = 0; i < 400; i++) {
                    BlockPos pos = corner.offset(random.nextInt(2), 0, random.nextInt(2));
                    session.take(pos);
                    session.flow();
                    helper.assertTrue(session.isSource(pos), "bucket " + i + " in " + season);
                }
                helper.assertTrue(session.left() < 1, "the usual water is used up long ago: " + session.left());
                // Two buckets at once, and back again
                for (BlockPos second : List.of(corner.east(), corner.offset(1, 0, 1))) {
                    session.take(corner);
                    session.take(second);
                    session.flow();
                    session.build(corner, WaterSession.WATER);
                    session.build(second, WaterSession.WATER);
                    session.flow();
                    helper.assertValueEqual(
                            sources(session, corner, corner.offset(1, 0, 1)).size(), 4, "after two buckets in " + season);
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void noDroughtUnderground(GameTestHelper helper) {
        try (WaterSession session = session(helper)) {
            usePreset(session, "underground");
            session.command("raureif season set summer 1");
            TestConditions.hot = true;
            session.step((int) (5 * WaterSession.DAY));
            helper.assertFalse(session.isDrought(), "a drought");
            session.use(200);
            session.step((int) (3 * WaterSession.MINUTE));
            helper.assertTrue(session.left() > 2.9, "water comes back: " + session.left());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void strictPreset(GameTestHelper helper) {
        try (WaterSession session = session(helper)) {
            usePreset(session, "strict");
            BlockPos corner = session.at(6, -1, 6);
            session.pool(corner, corner.offset(1, 0, 1));
            List<Integer> renewed = new ArrayList<>();
            for (int i = 0; i < 65; i++) {
                session.take(corner);
                session.flow();
                if (session.isSource(corner)) {
                    renewed.add(i);
                } else {
                    break;
                }
            }
            helper.assertValueEqual(renewed.size(), 64, "sources of a chunk");
            session.pass(10 * WaterSession.MINUTE, false);
            helper.assertTrue(Math.abs(session.left() - 1.5) < 0.01, "after 10 minutes: " + session.left());
            TestConditions.hot = true;
            session.step(60);
            session.take(corner);
            session.flow();
            helper.assertFalse(session.isSource(corner), "nothing renews in a drought");
        }
        helper.succeed();
    }
}
