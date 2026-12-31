package io.github.astraljaeger.raureif.kern.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.Season;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The entries are in the datapack of {@link TestBiomes}, except for those that Kern itself has. All tests start at noon in the
 * middle of spring, when every biome is at its yearly average. Only the test of the command also looks at other days.
 *
 * <p>Lives in this package to reach the settings and the data map type, which are not public.
 */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class BiomeClimateGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "biome_climate";

    private BiomeClimateGameTests() {}

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void biomeWithoutEntryUsesVanillaFormula(GameTestHelper helper) {
        BlockPos pos = belowAltitudeCooling(helper);
        Map<ResourceKey<Biome>, Float> vanilla =
                Map.of(Biomes.PLAINS, 0.8f, Biomes.TAIGA, 0.25f, Biomes.DESERT, 2f, Biomes.FROZEN_PEAKS, -0.7f);
        vanilla.forEach((biome, biomeTemperature) -> {
            try (SpringNoon world = new SpringNoon(helper.getLevel())) {
                world.setBiome(pos, biome);
                Holder<Biome> holder = helper.getLevel().getBiome(pos);
                helper.assertTrue(holder.getData(BiomeClimate.DATA_MAP) == null, biome + " must not have an entry");
                // Written out on purpose, so that it does not depend on the code it checks.
                assertTemperature(helper, pos, 20f * biomeTemperature - 5f, "no entry, " + biome);
            }
        });
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void entryReplacesVanillaTemperature(GameTestHelper helper) {
        BlockPos pos = belowAltitudeCooling(helper);
        try (SpringNoon world = new SpringNoon(helper.getLevel())) {
            world.setBiome(pos, Biomes.END_BARRENS);
            assertTemperature(helper, pos, -20f, "entry for the biome");
            helper.getLevel().setDayTime(18_000);
            assertTemperature(helper, pos, -26f, "entry for the biome at night");
        }
        try (SpringNoon world = new SpringNoon(helper.getLevel())) {
            world.setBiome(pos, Biomes.SMALL_END_ISLANDS);
            assertTemperature(helper, pos, 30f, "entry for a tag");
        }
        helper.succeed();
    }

    /** Both biomes have an entry of their own and one for a tag that contains them, but in opposite order. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void lastMatchingEntryWins(GameTestHelper helper) {
        BlockPos pos = belowAltitudeCooling(helper);
        try (SpringNoon world = new SpringNoon(helper.getLevel())) {
            world.setBiome(pos, Biomes.END_MIDLANDS);
            assertTemperature(helper, pos, 30f, "own entry, then tag");
        }
        try (SpringNoon world = new SpringNoon(helper.getLevel())) {
            world.setBiome(pos, Biomes.END_HIGHLANDS);
            assertTemperature(helper, pos, -20f, "tag, then own entry");
        }
        helper.succeed();
    }

    /** Skyblock worlds often consist of it. In vanilla it would be 6 degrees colder than plains. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void voidIsAsWarmAsPlains(GameTestHelper helper) {
        BlockPos pos = belowAltitudeCooling(helper);
        for (ResourceKey<Biome> biome : List.of(Biomes.PLAINS, Biomes.THE_VOID)) {
            try (SpringNoon world = new SpringNoon(helper.getLevel())) {
                world.setBiome(pos, biome);
                assertTemperature(helper, pos, 11f, biome.location().getPath());
            }
        }
        helper.succeed();
    }

    /**
     * Biomes whose vanilla temperature does not fit to their name and look. Those of Terralith are stand-ins with the numbers of
     * version 2.5.8, see {@link TestTerralith}. Kern must also start without them, as in the tests of the other mods.
     */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void oddBiomesAreCorrected(GameTestHelper helper) {
        assertTemperatures(helper, Map.of(
                "minecraft:mangrove_swamp", 20f,
                "minecraft:warm_ocean", 20f,
                "minecraft:lukewarm_ocean", 12f,
                "minecraft:deep_lukewarm_ocean", 12f,
                "minecraft:deep_frozen_ocean", -5f,
                // As in the game without the mod Terralith, whose other savannas are not as hot.
                "minecraft:windswept_savanna", 35f,
                "minecraft:savanna_plateau", 35f));
        assertTemperatures(helper, TERRALITH);
        helper.succeed();
    }

    static final Map<String, Float> TERRALITH = Map.ofEntries(
            Map.entry("terralith:deep_warm_ocean", 20f),
            Map.entry("terralith:warm_river", 20f),
            Map.entry("terralith:basalt_cliffs", 20f),
            Map.entry("terralith:hot_shrubland", 20f),
            Map.entry("terralith:ashen_savanna", 19f),
            Map.entry("terralith:fractured_savanna", 19f),
            Map.entry("terralith:savanna_badlands", 19f),
            Map.entry("terralith:savanna_slopes", 19f),
            Map.entry("terralith:skylands_autumn", 19f),
            Map.entry("terralith:skylands_spring", 19f),
            Map.entry("terralith:skylands_summer", 26f));

    /** At noon in spring. */
    static void assertTemperatures(GameTestHelper helper, Map<String, Float> expected) {
        BlockPos pos = belowAltitudeCooling(helper);
        expected.forEach((name, temperature) -> {
            try (SpringNoon world = new SpringNoon(helper.getLevel())) {
                ResourceKey<Biome> biome = ResourceKey.create(Registries.BIOME, ResourceLocation.parse(name));
                world.setBiome(pos, biome);
                assertTemperature(helper, pos, temperature, name);
                if (!helper.getLevel().getBiome(pos).value().hasPrecipitation()) {
                    // Nothing white would warn a player there.
                    world.setMiddleOf(Season.WINTER);
                    helper.getLevel().setDayTime(18_000);
                    float coldest = ClimateApi.get().temperature(helper.getLevel(), pos);
                    helper.assertTrue(coldest > -1e-4f, name + " has frost without snow: " + coldest);
                }
            }
        });
    }

    /** They only count next to the mod Terralith, which is not here. So this only shows that they are right for that case. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void savannasOfTheGameAreMilderWithTerralith(GameTestHelper helper) throws IOException {
        JsonObject values;
        try (InputStreamReader file = new InputStreamReader(
                KernMod.class.getResourceAsStream("/data/raureif_kern/data_maps/worldgen/biome/climate.json"),
                StandardCharsets.UTF_8)) {
            values = JsonParser.parseReader(file).getAsJsonObject().getAsJsonObject("values");
        }
        for (String biome : List.of("minecraft:savanna_plateau", "minecraft:windswept_savanna")) {
            JsonObject entry = values.getAsJsonObject(biome);
            helper.assertValueEqual(
                    entry.getAsJsonArray("neoforge:conditions").toString(),
                    "[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"terralith\"}]",
                    "condition for " + biome);
            helper.assertValueEqual(
                    BiomeClimate.CODEC.parse(JsonOps.INSTANCE, entry).getOrThrow(), new BiomeClimate(19), biome);
        }
        helper.succeed();
    }

    /** Kern names this biome in a tag, and the pack by itself. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void packsWinAgainstKern(GameTestHelper helper) {
        BlockPos pos = belowAltitudeCooling(helper);
        try (SpringNoon world = new SpringNoon(helper.getLevel())) {
            world.setBiome(
                    pos, ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("terralith", "granite_cliffs")));
            helper.assertTrue(
                    helper.getLevel()
                            .getBiome(pos)
                            .is(TagKey.create(
                                    Registries.BIOME, ResourceLocation.fromNamespaceAndPath(KernMod.ID, "climate/warm"))),
                    "Kern has no entry for it, so this proves nothing");
            assertTemperature(helper, pos, 7f, "entry of the pack");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void invalidEntriesAreRejected(GameTestHelper helper) {
        for (String valid : List.of(
                "{\"temperature\": -100}",
                "{\"temperature\": 100}",
                "{\"temperature\": 12.5, \"field_from_a_later_version\": true}")) {
            helper.assertTrue(isValid(valid), "must be accepted: " + valid);
        }
        for (String invalid : List.of(
                "{\"temperature\": -100.1}",
                "{\"temperature\": 100.1}",
                "{\"temperature\": \"warm\"}",
                "{}",
                "14")) {
            helper.assertFalse(isValid(invalid), "must be rejected: " + invalid);
        }
        helper.succeed();
    }

    /** The same as the temperature, except for the night. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dayTemperatureLeavesOutTheNight(GameTestHelper helper) {
        BlockPos low = belowAltitudeCooling(helper);
        BlockPos high = low.atY(160);
        ServerLevel level = helper.getLevel();
        ClimateApi climate = ClimateApi.get();
        try (SpringNoon world = new SpringNoon(level)) {
            world.setBiome(low, Biomes.TAIGA);
            world.setBiome(high, Biomes.TAIGA);
            world.setAltitudeCooling(true);
            for (int time : new int[] {0, 6_000, 12_999, 13_000, 18_000, 22_999, 23_000, 24_000 + 18_000}) {
                level.setDayTime(time);
                boolean night = time % 24_000 >= 13_000 && time % 24_000 < 23_000;
                for (BlockPos pos : List.of(low, high)) {
                    float day = pos == low ? 0f : -5f;
                    assertClose(helper, climate.dayTemperature(level, pos), day, "by day, time " + time);
                    assertClose(helper, climate.temperature(level, pos), night ? day - 6f : day, "now, time " + time);
                }
            }
            world.setMiddleOf(Season.WINTER);
            assertClose(helper, climate.dayTemperature(level, low), -13f, "middle of winter");

            // There are no colder nights in dimensions without seasons.
            ServerLevel nether = level.getServer().getLevel(Level.NETHER);
            nether.getChunkAt(low);
            nether.setDayTime(18_000);
            helper.assertValueEqual(climate.dayTemperature(nether, low), 35f, "Nether");
            helper.assertValueEqual(climate.temperature(nether, low), 35f, "Nether, now");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void altitudeCoolingCanBeTurnedOff(GameTestHelper helper) {
        BlockPos low = helper.absolutePos(BlockPos.ZERO).atY(80);
        BlockPos high = low.atY(240);
        float plains = 20f * 0.8f - 5f;
        String fileBefore = readConfigFile();
        try (SpringNoon world = new SpringNoon(helper.getLevel())) {
            helper.assertTrue(KernConfig.ALTITUDE_COOLING.getDefault(), "altitude cooling must be on by default");
            world.setBiome(low, Biomes.PLAINS);
            world.setBiome(high, Biomes.PLAINS);
            world.setAltitudeCooling(true);
            assertTemperature(helper, low, plains, "low, cooling on");
            assertTemperature(helper, high, plains - 10f, "high, cooling on");
            world.setAltitudeCooling(false);
            assertTemperature(helper, low, plains, "low, cooling off");
            assertTemperature(helper, high, plains, "high, cooling off");
            helper.assertValueEqual(readConfigFile(), fileBefore, "config file while the setting is changed");
        }
        helper.assertValueEqual(readConfigFile(), fileBefore, "config file after the test");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void commandShowsYearlyAverage(GameTestHelper helper) {
        BlockPos pos = belowAltitudeCooling(helper);
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        try (SpringNoon world = new SpringNoon(level)) {
            world.setBiome(pos, Biomes.TAIGA);
            assertClimateCommand(helper, level, pos, "show", "0.0", "0.0");
            // Just below zero, which must not be shown as "-0.0".
            world.setMiddleOf(Season.FALL);
            CalendarData.of(level.getServer()).calendar().advance();
            helper.assertTrue(ClimateApi.get().temperature(level, pos) < 0f, "the test needs a value below zero");
            assertClimateCommand(helper, level, pos, "show", "0.0", "0.0");
            world.setBiome(pos, Biomes.END_BARRENS);
            world.setMiddleOf(Season.WINTER);
            assertClimateCommand(helper, level, pos, "show", "-33.0", "-20.0");
            level.setDayTime(18_000);
            assertClimateCommand(helper, level, pos, "show", "-39.0", "-20.0");

            // Neither winter nor night count here.
            nether.getChunkAt(pos);
            helper.assertTrue(nether.getBiome(pos).value().getBaseTemperature() == 2f, "the test needs a hot biome");
            assertClimateCommand(helper, nether, pos, "show_without_seasons", "35.0", "35.0");
            assertClimateCommand(helper, nether, pos.atY(96), "show_without_seasons", "34.0", "35.0");
        }
        helper.succeed();
    }

    private static void assertClimateCommand(
            GameTestHelper helper, ServerLevel level, BlockPos pos, String key, String temperature, String average) {
        List<Component> answers = new ArrayList<>();
        CommandSource listener = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                answers.add(message);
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
        };
        CommandSourceStack source = level.getServer()
                .createCommandSourceStack()
                .withSource(listener)
                .withLevel(level);
        level.getServer()
                .getCommands()
                .performPrefixedCommand(
                        source, "raureif climate " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
        Component expected = Component.translatable(
                "commands.raureif_kern.climate." + key,
                pos.getX(),
                pos.getY(),
                pos.getZ(),
                LocalNumbers.exactly(Double.parseDouble(temperature), 1),
                LocalNumbers.exactly(Double.parseDouble(average), 1));
        helper.assertValueEqual(answers, List.of(expected), "answer");
        helper.assertTrue(answers.get(0).getString().contains(": " + temperature + " °C"), "English: " + answers);
    }

    /** A fixed height, because in a development world the test itself may stand higher up. */
    private static BlockPos belowAltitudeCooling(GameTestHelper helper) {
        return helper.absolutePos(BlockPos.ZERO).atY(64);
    }

    private static void assertTemperature(GameTestHelper helper, BlockPos pos, float expected, String name) {
        assertClose(helper, ClimateApi.get().temperature(helper.getLevel(), pos), expected, name);
    }

    private static void assertClose(GameTestHelper helper, float actual, float expected, String name) {
        helper.assertTrue(Math.abs(actual - expected) < 1e-4f, name + ": expected " + expected + ", was " + actual);
    }

    private static boolean isValid(String json) {
        return BiomeClimate.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(json))
                .isSuccess();
    }

    private static String readConfigFile() {
        Path path = ModConfigs.getConfigSet(ModConfig.Type.SERVER).stream()
                .filter(config -> config.getModId().equals(KernMod.ID))
                .findFirst()
                .orElseThrow()
                .getFullPath();
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Sets the time to noon in the middle of spring, with 12 days per season whatever the config file says. Undoes this
     * and all other changes on close, also after a failure. The calendar goes back to the start of the day it was on,
     * and the changed area gets back the biome of its centre.
     */
    private static final class SpringNoon implements AutoCloseable {
        /** The game mixes biomes at their borders, so the position needs the same biome around it. */
        private static final int BIOME_MARGIN = 4;

        private static final int LENGTH = 12;

        private final ServerLevel level;
        private final Deque<Runnable> restore = new ArrayDeque<>();

        SpringNoon(ServerLevel level) {
            this.level = level;
            WorldCalendar calendar = CalendarData.of(level.getServer()).calendar();
            int seasonLength = KernConfig.SEASON_LENGTH.getAsInt();
            CalendarDate date = calendar.date(seasonLength);
            long dayTime = level.getDayTime();
            restore.push(() -> {
                KernConfig.SEASON_LENGTH.set(seasonLength);
                calendar.moveTo(date);
                level.setDayTime(dayTime);
            });
            KernConfig.SEASON_LENGTH.set(LENGTH);
            setMiddleOf(Season.SPRING);
            level.setDayTime(6_000);
        }

        /** The seventh of 12 days starts exactly in the middle. */
        void setMiddleOf(Season season) {
            WorldCalendar calendar = CalendarData.of(level.getServer()).calendar();
            calendar.moveTo(new CalendarDate(calendar.date(LENGTH).year(), season, LENGTH / 2 + 1, LENGTH));
        }

        void setBiome(BlockPos pos, ResourceKey<Biome> biome) {
            Holder<Biome> previous = level.getBiome(pos);
            Holder<Biome> next = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(biome);
            restore.push(() -> fillBiome(pos, previous));
            fillBiome(pos, next);
            if (!level.getBiome(pos).is(biome)) {
                throw new IllegalStateException("Could not set the biome to " + biome);
            }
        }

        void setAltitudeCooling(boolean value) {
            boolean previous = KernConfig.ALTITUDE_COOLING.getAsBoolean();
            restore.push(() -> KernConfig.ALTITUDE_COOLING.set(previous));
            // Changes the value in memory only. Saving it would write the file.
            KernConfig.ALTITUDE_COOLING.set(value);
        }

        private void fillBiome(BlockPos pos, Holder<Biome> biome) {
            BlockPos from = pos.offset(-BIOME_MARGIN, -BIOME_MARGIN, -BIOME_MARGIN);
            BlockPos to = pos.offset(BIOME_MARGIN, BIOME_MARGIN, BIOME_MARGIN);
            // The command refuses to work on chunks that are not loaded.
            for (BlockPos corner : List.of(from, from.east(2 * BIOME_MARGIN), to, to.west(2 * BIOME_MARGIN))) {
                level.getChunkAt(corner);
            }
            FillBiomeCommand.fill(level, from, to, biome).ifRight(error -> {
                throw new IllegalStateException(error);
            });
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
