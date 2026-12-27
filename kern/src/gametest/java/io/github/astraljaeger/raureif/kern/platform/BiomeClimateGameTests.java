package io.github.astraljaeger.raureif.kern.platform;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.Season;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The entries are in this source set, in {@code data_maps/worldgen/biome/climate.json}. All tests run at noon in
 * spring, when nothing but the biome and the altitude affects the temperature, and so can expect exact values.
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
                assertTemperature(helper, pos, 20f * biomeTemperature - 2f, "no entry, " + biome);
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
            assertTemperature(helper, pos, -24f, "entry for the biome at night");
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
            world.setBiome(pos, Biomes.THE_VOID);
            assertTemperature(helper, pos, 30f, "own entry, then tag");
        }
        try (SpringNoon world = new SpringNoon(helper.getLevel())) {
            world.setBiome(pos, Biomes.END_HIGHLANDS);
            assertTemperature(helper, pos, -20f, "tag, then own entry");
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

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void altitudeCoolingCanBeTurnedOff(GameTestHelper helper) {
        BlockPos low = helper.absolutePos(BlockPos.ZERO).atY(80);
        BlockPos high = low.atY(240);
        float plains = 20f * 0.8f - 2f;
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

    /** A fixed height, because in a development world the test itself may stand higher up. */
    private static BlockPos belowAltitudeCooling(GameTestHelper helper) {
        return helper.absolutePos(BlockPos.ZERO).atY(64);
    }

    /** Compares exactly, without a tolerance. */
    private static void assertTemperature(GameTestHelper helper, BlockPos pos, float expected, String name) {
        helper.assertValueEqual(ClimateApi.get().temperature(helper.getLevel(), pos), expected, name);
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
     * Sets the time to noon on a spring day. Undoes this and all other changes on close, also after a failure. The
     * calendar goes back to the start of the day it was on, and the changed area gets back the biome of its centre.
     */
    private static final class SpringNoon implements AutoCloseable {
        /** The game mixes biomes at their borders, so the position needs the same biome around it. */
        private static final int BIOME_MARGIN = 4;

        private final ServerLevel level;
        private final Deque<Runnable> restore = new ArrayDeque<>();

        SpringNoon(ServerLevel level) {
            this.level = level;
            WorldCalendar calendar = CalendarData.of(level.getServer()).calendar();
            CalendarDate date = calendar.date(KernConfig.SEASON_LENGTH.getAsInt());
            long dayTime = level.getDayTime();
            restore.push(() -> {
                calendar.moveTo(date);
                level.setDayTime(dayTime);
            });
            // Day 3 is the first one after the temperature of the previous season has faded.
            calendar.moveTo(new CalendarDate(date.year(), Season.SPRING, 3, date.seasonLength()));
            level.setDayTime(6_000);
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
