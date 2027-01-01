package io.github.astraljaeger.raureif.dunst.platform;


import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import io.github.astraljaeger.raureif.dunst.api.AirApi;
import io.github.astraljaeger.raureif.dunst.domain.HazeView;
import io.github.astraljaeger.raureif.dunst.domain.Stages;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforgespi.language.IModInfo;

/**
 * Dunst next to the other feature mods, and its presets. These tests only run in the project {@code together}. They reach
 * other mods by commands, settings and names only, because Dunst must not depend on another feature mod.
 */
@GameTestHolder("raureif_together")
@PrefixGameTestTemplate(false)
public final class TogetherGameTests {
    private static final String TEMPLATE = "empty";
    private static final ResourceLocation LATE_FROST =
            ResourceLocation.fromNamespaceAndPath("raureif_wetter", "late_frost");
    private static final BlockState WHEAT = Blocks.WHEAT.defaultBlockState();

    private TogetherGameTests() {}

    /** Wetter makes a new plan afterwards, the same as before. */
    private static AirSession session(GameTestHelper helper) {
        AirSession session = new AirSession(helper);
        session.later(() -> {
            session.command("raureif event stop");
            session.command("raureif season set winter 1");
            session.step(1);
        });
        DunstConfig.FROSTS.set(DunstConfig.FROSTS.getDefault());
        return session;
    }

    /** The share of attempts to grow that all mods together let through. */
    private static double growth(AirSession session, BlockPos pos) {
        int grown = 0;
        for (int i = 0; i < 6_000; i++) {
            grown += CommonHooks.canCropGrow(session.level, pos, WHEAT, true) ? 1 : 0;
        }
        return grown / 6_000.0;
    }

    private static Method method(String className, String name, Class<?>... parameters) {
        try {
            Method method = Class.forName(className).getDeclaredMethod(name, parameters);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object call(Method method, Object target, Object... arguments) {
        try {
            return method.invoke(target, arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // Frost

    /** What everything feels at a place: crops, hives, players, animals, and water. */
    private static Map<String, String> feel(AirSession session, ServerPlayer player, BlockPos pos) {
        Map<String, String> all = new TreeMap<>();
        // It changes a little with every tick of the year.
        all.put("temperature", String.format(Locale.ROOT, "%.2f", ClimateApi.get().temperature(session.level, pos)));
        all.put("growth", growthReport(session, pos));
        all.put("player and animals", ask(session, player, "raureif warmth"));
        try {
            Class<?> hives = Class.forName("io.github.astraljaeger.raureif.wetter.platform.HiveRest");
            var instance = hives.getDeclaredField("INSTANCE");
            instance.setAccessible(true);
            all.put(
                    "hive rests",
                    "" + call(method(hives.getName(), "isTooCold", ServerLevel.class, BlockPos.class, boolean.class), instance.get(null), session.level, pos, true));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return all;
    }

    private static String growthReport(AirSession session, BlockPos pos) {
        return session.ask(pos, 0, "raureif growth").stream()
                .map(line -> AirSession.shorten(line, ""))
                .toList()
                .toString();
    }

    private static String ask(AirSession session, ServerPlayer player, String command) {
        List<String> answers = new ArrayList<>();
        var source = player.createCommandSourceStack().withSource(new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                answers.add(AirSession.shorten(message, ""));
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        });
        session.server.getCommands().performPrefixedCommand(source, command);
        return answers.toString();
    }

    /**
     * In smog, a frost of Wetter is as if it were not there, for everything that asks for the temperature. So it can never be
     * better than a day without one. In haze, it is something in between.
     */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void smogTakesAwayAFrostAndNotMore(GameTestHelper helper) {
        for (int day : new int[] {10, 14, 18}) {
            try (AirSession session = session(helper)) {
                BlockPos pos = session.at(8, 0, 8);
                session.command("raureif season set spring " + day);
                session.step(1);
                ServerPlayer player = session.join(pos);
                Map<String, String> usual = feel(session, player, pos);
                double usualGrowth = growth(session, pos);
                float usualDegrees = session.temperature(pos);

                session.command("raureif event start late_frost");
                session.step(2);
                helper.assertTrue(ClimateApi.get().conditions(session.level).contains(LATE_FROST), "the frost must be there");
                helper.assertTrue(session.temperature(pos) < usualDegrees - 7.9, "it is cold");
                double inFrost = growth(session, pos);
                helper.assertValueEqual(inFrost, 0.0, "growth in the frost, day " + day);
                session.setSmoke(60);
                SmokeGameTests.assertClose(helper, session.temperature(pos), usualDegrees - 4, 0.01, "haze, day " + day);
                double inHaze = growth(session, pos);
                helper.assertTrue(inHaze <= usualGrowth, "growth in haze: " + inHaze + ", usual " + usualGrowth);
                helper.assertValueEqual(inHaze > 0, day == 18, "it helps where the rest of the frost is not too cold");
                session.setSmoke(200);
                helper.assertValueEqual(feel(session, player, pos), usual, "in smog, day " + day);
                SmokeGameTests.assertClose(helper, growth(session, pos), usualGrowth, 0.04, "growth in smog, day " + day);

                // A greenhouse too. In haze, there is still a frost, against which a roof alone does not help.
                session.set(pos.above(3), Blocks.GLASS.defaultBlockState());
                double inGreenhouse = growth(session, pos);
                session.setSmoke(60);
                double inHazyGreenhouse = growth(session, pos);
                session.setSmoke(200);

                session.command("raureif event stop");
                session.step(2);
                SmokeGameTests.assertClose(helper, inGreenhouse, growth(session, pos), 0.04, "greenhouse in smog, day " + day);
                helper.assertTrue(inHazyGreenhouse < inGreenhouse - 0.05, "greenhouse in haze: " + inHazyGreenhouse);
                session.set(pos.above(3), Blocks.AIR.defaultBlockState());
                helper.assertValueEqual(feel(session, player, pos), usual, "after the frost, day " + day);
            }
        }
        helper.succeed();
    }

    /** Water below smog stays as it would be without the frost, right next to water that freezes. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH, skyAccess = true)
    public static void iceEndsAtTheSmog(GameTestHelper helper) {
        try (AirSession session = session(helper)) {
            ServerLevelData data = (ServerLevelData) session.level.getLevelData();
            long time = data.getGameTime();
            session.later(() -> data.setGameTime(time));
            session.override(DunstConfig.SPREAD, 0.0);
            // One pond in each of two chunks, away from each other.
            for (int x : new int[] {4, 20}) {
                session.fill(session.at(x, -2, 4), session.at(x + 7, -2, 11), Blocks.STONE.defaultBlockState());
                session.fill(session.at(x, -1, 4), session.at(x + 7, -1, 11), Blocks.WATER.defaultBlockState());
            }
            session.command("raureif season set spring 10");
            session.setSmoke(500);
            session.command("raureif event start late_frost");
            session.step(2);
            Method turn = method(
                    "io.github.astraljaeger.raureif.wetter.platform.GroundTurn", "onTurn", ServerLevel.class, BlockPos.class);
            for (int i = 0; i < 60; i++) {
                data.setGameTime(data.getGameTime() + 20); // Wetter changes only some blocks in each tick
                for (BlockPos pos : BlockPos.betweenClosed(session.at(4, -1, 4), session.at(27, -1, 11))) {
                    call(turn, null, session.level, pos.immutable());
                }
            }
            helper.assertValueEqual(ice(session, 4), 0, "ice below the smog");
            helper.assertTrue(ice(session, 20) > 20, "ice beside it: " + ice(session, 20));
        }
        helper.succeed();
    }

    private static int ice(AirSession session, int x) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(session.at(x, -1, 4), session.at(x + 7, -1, 11))) {
            count += session.level.getBlockState(pos).is(Blocks.ICE) ? 1 : 0;
        }
        return count;
    }

    // Rain

    /** Both mods only reject attempts, so the bonus of rain and the acid multiply. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void acidRainAndTheBonusForRain(GameTestHelper helper) {
        try (AirSession session = session(helper)) {
            BlockPos pos = session.at(8, 0, 8);
            double dry = growth(session, pos);
            session.acidRain();
            double rain = growth(session, pos);
            SmokeGameTests.assertClose(helper, rain / dry, 1.25, 0.12, "rain compared with dry weather");
            session.setSmoke(200);
            SmokeGameTests.assertClose(helper, growth(session, pos) / dry, 0.63, 0.08, "acid rain in smog");
            session.setSmoke(900);
            SmokeGameTests.assertClose(helper, growth(session, pos) / dry, 0.31, 0.06, "acid rain in heavy smog");
            // Below a roof, nothing of both.
            session.set(pos.above(3), Blocks.GLASS.defaultBlockState());
            double roof = growth(session, pos);
            session.setSmoke(0);
            SmokeGameTests.assertClose(helper, roof, growth(session, pos), 0.04, "below glass");
        }
        helper.succeed();
    }

    /** Hail comes with rain, and that becomes acid like any other. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void hailInSmog(GameTestHelper helper) {
        try (AirSession session = session(helper)) {
            session.command("raureif season set summer 10");
            startInTheSky(session, "hail");
            session.pass(AcidRain.WARNING);
            session.setSmoke(500);
            helper.assertTrue(AirApi.get().isInAcidRain(session.level, session.at(8, 1, 8)), "acid rain");
        }
        helper.succeed();
    }

    /** Starts an event of Wetter that brings rain, and waits until it falls. */
    private static void startInTheSky(AirSession session, String event) {
        session.rule(GameRules.RULE_WEATHER_CYCLE, true); // off in the test server
        session.level.setWeatherParameters(0, 0, false, false);
        session.step(1); // from here on, Wetter decides
        session.command("raureif event start " + event);
        ServerLevelData data = (ServerLevelData) session.level.getLevelData();
        long time = data.getGameTime();
        session.later(() -> data.setGameTime(time));
        Method weather = ObfuscationReflectionHelper.findMethod(ServerLevel.class, "advanceWeatherCycle");
        for (int i = 0; i < 200; i++) {
            call(weather, session.level);
            data.setGameTime(data.getGameTime() + 1);
            session.step(1);
        }
        session.helper.assertTrue(session.level.isRaining(), "the test needs the rain of " + event);
    }

    /** Smog goes away fast in Wetter's rain, slower in its snow, which also falls in plains, and slowest on cold dry days. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void weatherClearsTheAir(GameTestHelper helper) {
        try (AirSession session = session(helper)) {
            session.command("raureif season set summer 10");
            startInTheSky(session, "hail");
            SmokeGameTests.assertClearing(session, 0.01, 0.08, "in the rain of a hailstorm");
        }
        try (AirSession session = session(helper)) {
            session.command("raureif season set winter 19");
            SmokeGameTests.assertClearing(session, 0.005, 0.08, "on a calm day in winter");
            startInTheSky(session, "blizzard");
            SmokeGameTests.assertClearing(session, 0.005, 0.04, "in the snow of a blizzard");
        }
        try (AirSession session = session(helper)) {
            session.command("raureif season set spring 18");
            SmokeGameTests.assertClearing(session, 0.01, 0.08, "on a mild day in spring");
            session.command("raureif event start late_frost");
            session.step(2);
            SmokeGameTests.assertClearing(session, 0.005, 0.08, "in a late frost");
        }
        helper.succeed();
    }

    // All mods

    /** The haze of Dunst has to be there before the fog of a blizzard, so its listeners must come later than those of Wetter. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void isLoadedAfterWetter(GameTestHelper helper) {
        List<String> order = ModList.get().getMods().stream().map(IModInfo::getModId).toList();
        helper.assertTrue(order.indexOf(DunstMod.ID) > order.indexOf("raureif_wetter"), "order: " + order);
        helper.succeed();
    }

    /**
     * What a player sees when a blizzard comes over a factory and goes again: the view of Dunst first, and that of Wetter from
     * there. Only the numbers, because this server has no screen.
     */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void hazeAndBlizzardWithoutAJump(GameTestHelper helper) {
        String blizzard = "io.github.astraljaeger.raureif.wetter.domain.BlizzardView";
        Method end = method(blizzard, "end", float.class, float.class);
        Method start = method(blizzard, "start", float.class, float.class, float.class);
        for (float usualEnd : new float[] {21, 32, 128, 192, 512}) {
            float usualStart = usualEnd * 0.9f;
            for (float haze : new float[] {0, 0.1f, 0.25f, 0.6f, 1}) {
                float hazyEnd = HazeView.end(usualEnd, haze);
                float hazyStart = HazeView.start(usualStart, usualEnd, haze);
                float lastEnd = hazyEnd;
                float lastStart = hazyStart;
                for (int step = 0; step <= 100; step++) {
                    float snow = step / 100f;
                    float seenEnd = (float) call(end, null, hazyEnd, snow);
                    float seenStart = (float) call(start, null, hazyStart, hazyEnd, snow);
                    String when = "view " + usualEnd + ", haze " + haze + ", snow " + snow;
                    float alone = (float) call(end, null, usualEnd, snow);
                    helper.assertTrue(seenEnd <= hazyEnd + 0.01f && seenEnd <= alone + 0.01f, "further than one alone: " + when);
                    helper.assertTrue(seenStart < seenEnd, "start and end: " + when);
                    helper.assertTrue(
                            Math.abs(seenEnd - lastEnd) <= usualEnd * 0.04f && Math.abs(seenStart - lastStart) <= usualEnd * 0.04f,
                            "a jump: " + when);
                    lastEnd = seenEnd;
                    lastStart = seenStart;
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void commandsOfAllMods(GameTestHelper helper) {
        try (AirSession session = session(helper)) {
            for (String command : List.of("air", "water", "growth")) {
                List<String> mods = session.ask(session.at(8, 0, 8), 0, "raureif " + command).stream()
                        .map(line -> ((TranslatableContents) line.getContents()).getKey().split("\\.")[1])
                        .distinct()
                        .toList();
                helper.assertFalse(mods.isEmpty(), "no answer to " + command);
                helper.assertValueEqual(mods.contains(DunstMod.ID), command.equals("air"), "Dunst answers " + command);
            }
        }
        helper.succeed();
    }

    // Presets

    /** All settings of a preset, as the game would read them in a new world. */
    private static void usePreset(AirSession session, String name) {
        Path folder = Path.of(System.getProperty("raureif.repository"), "presets", name);
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(file -> file.toString().endsWith(".toml")).toList()) {
                apply(session, file.getFileName().toString(), "", new TomlParser().parse(Files.readString(file)));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void apply(AirSession session, String file, String prefix, UnmodifiableConfig config) {
        for (UnmodifiableConfig.Entry entry : config.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof UnmodifiableConfig section) {
                apply(session, file, prefix + entry.getKey() + ".", section);
            } else {
                ModConfig settings = ModConfigs.getFileMap().get(file);
                ModConfigSpec.ConfigValue<Object> setting = ((ModConfigSpec) settings.getSpec())
                        .getValues()
                        .get(List.of((prefix + entry.getKey()).split("\\.")));
                session.override(setting, value);
            }
        }
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void strictPreset(GameTestHelper helper) {
        try (AirSession session = session(helper)) {
            usePreset(session, "strict");
            session.furnaces(session.at(0, 0, 0), 10);
            session.minutes(120);
            helper.assertValueEqual(session.stage(), Stages.HAZE, "ten furnaces: " + session.smoke());
            session.acidRain();
            session.setSmoke(200);
            SmokeGameTests.assertClose(
                    helper, AcidRainGameTests.growth(session, session.at(8, 0, 8), WHEAT), 0.25, 0.04, "in smog");
            session.setSmoke(500);
            helper.assertValueEqual(
                    AcidRainGameTests.growth(session, session.at(8, 0, 8), WHEAT), 0.0, "in heavy smog");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void noSmokeUnderground(GameTestHelper helper) {
        try (AirSession session = session(helper)) {
            usePreset(session, "underground");
            session.furnaces(session.at(0, 0, 0), 60);
            session.step(2 * AirSession.MINUTE);
            helper.assertFalse(AirApi.get().isActive(), "smoke underground");
            helper.assertFalse(session.chunk().hasData(ChunkAir.TYPE), "nothing in the air");
        }
        helper.succeed();
    }

    /** In the void nothing ever falls, so the air clears by itself, and no rain is acid. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void skyblockPreset(GameTestHelper helper) {
        try (AirSession session = session(helper)) {
            usePreset(session, "skyblock");
            session.setBiome(Biomes.THE_VOID);
            session.setSmoke(900);
            session.acidRain();
            helper.assertFalse(AirApi.get().isInAcidRain(session.level, session.at(8, 1, 8)), "acid rain in the void");
            session.minutes(200); // the rain does not reach it, and does not keep it from clearing
            helper.assertValueEqual(session.stage(), Stages.CLEAR, "after 200 minutes: " + session.smoke());
        }
        helper.succeed();
    }
}
