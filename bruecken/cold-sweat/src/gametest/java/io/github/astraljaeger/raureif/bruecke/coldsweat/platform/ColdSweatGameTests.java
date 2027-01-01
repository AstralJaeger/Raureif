package io.github.astraljaeger.raureif.bruecke.coldsweat.platform;

import com.momosoftworks.coldsweat.api.event.common.temperautre.TempModifierEvent;
import com.momosoftworks.coldsweat.api.temperature.modifier.ArmorInsulationTempModifier;
import com.momosoftworks.coldsweat.api.temperature.modifier.BiomeTempModifier;
import com.momosoftworks.coldsweat.api.temperature.modifier.compat.SereneSeasonsTempModifier;
import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.api.util.placement.Placement;
import com.momosoftworks.coldsweat.config.ConfigSettings;
import com.momosoftworks.coldsweat.config.spec.WorldSettingsConfig;
import com.momosoftworks.coldsweat.data.codec.configuration.BiomeTempData;
import com.momosoftworks.coldsweat.data.codec.configuration.DimensionTempData;
import com.momosoftworks.coldsweat.data.codec.impl.ConfigData;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import io.github.astraljaeger.raureif.kern.api.Guard;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Kern and the real Cold Sweat. In {@code packtest}, they run next to all other Raureif mods too. */
@GameTestHolder(BrueckeColdSweatMod.ID)
@PrefixGameTestTemplate(false)
public final class ColdSweatGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "bruecke_cold_sweat";

    /** Degrees by which Cold Sweat cools somebody who stands on the ground, because the feet are above it. */
    private static final double GROUND = 0.15;

    private ColdSweatGameTests() {}

    /** Or the log would call it newer, or stay silent about a version that nobody has tested. */
    @GameTest(template = TEMPLATE)
    public static void testedVersionIsTheOneHere(GameTestHelper helper) {
        var mods = ModList.get();
        helper.assertValueEqual(
                BrueckeColdSweatMod.testedVersion(
                        mods.getModContainerById(BrueckeColdSweatMod.ID).orElseThrow()),
                mods.getModContainerById("cold_sweat").orElseThrow().getModInfo().getVersion().toString(),
                "version");
        helper.succeed();
    }

    /** Every season by day and at night: exactly Kern's degrees on open ground, and Cold Sweat's own if it is switched off. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void degreesOfKernByDayAndAtNight(GameTestHelper helper) {
        try (Site site = new Site(helper)) {
            for (String season : List.of("spring", "summer", "fall", "winter")) {
                site.run("raureif season set " + season + " 18");
                for (long time : new long[] {Site.NOON, Site.MIDNIGHT}) {
                    site.level.setDayTime(time);
                    String when = season + " at " + time;
                    double kern = site.kern(site.ground);
                    site.assertNear(site.coldSweat(site.ground), kern, GROUND, when);
                    BrueckeColdSweatConfig.TEMPERATURE.set(false);
                    // Of plains, in its own settings.
                    site.assertNear(site.coldSweat(site.ground), time == Site.NOON ? 28.9 : 11.1, 1, "switched off, " + when);
                    BrueckeColdSweatConfig.TEMPERATURE.set(true);
                }
            }
        }
        helper.succeed();
    }

    /** What is not the biome stays with Cold Sweat, and counts on top of Kern. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void otherPartsStay(GameTestHelper helper) {
        try (Site site = new Site(helper)) {
            TestClimate.fixed = -12f;
            site.assertNear(site.coldSweat(site.ground), -12, GROUND, "on the ground");
            double tower = site.coldSweat(site.ground.above(150));
            helper.assertTrue(tower < -14 && tower > -60, "150 blocks above the ground: " + tower);
            // Below a layer of stone, everything is a cave.
            site.ceiling(150);
            for (float outside : new float[] {-12, 60}) {
                TestClimate.fixed = outside;
                // From 60 °F to 90 °F at the bottom of the world.
                double cellar = site.coldSweat(site.ground.above(125));
                double deep = site.coldSweat(site.ground);
                helper.assertTrue(cellar > 14 && cellar < 24, "25 blocks below the surface at " + outside + ": " + cellar);
                site.assertNear(deep, 32.2, 1, "above bedrock at " + outside);
            }
        }
        try (Site site = new Site(helper)) {
            TestClimate.fixed = -12f;
            ServerPlayer player = site.join(site.ground);
            site.set(site.ground.east(2), Blocks.CAMPFIRE.defaultBlockState());
            Site.tick(player, 200);
            double warm = Site.celsius(Temperature.get(player, Temperature.Trait.WORLD));
            helper.assertTrue(warm > -8 && warm < 0, "beside a campfire: " + warm);
        }
        helper.succeed();
    }

    /** Kern has no seasons there, so nothing changes. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void dimensionsWithoutSeasonsStay(GameTestHelper helper) {
        try (Site site = new Site(helper)) {
            for (var dimension : List.of(Level.NETHER, Level.END)) {
                ServerLevel level = site.server.getLevel(dimension);
                BlockPos pos = new BlockPos(8, 70, 8);
                double with = Site.coldSweat(level, pos);
                BrueckeColdSweatConfig.TEMPERATURE.set(false);
                site.assertNear(with, Site.coldSweat(level, pos), 0.001, dimension.location().toString());
                BrueckeColdSweatConfig.TEMPERATURE.set(true);
            }
        }
        helper.succeed();
    }

    /** From the table of wiki/packs/danger-times.md, on open ground without wind and weather. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void timesUntilFullyCold(GameTestHelper helper) {
        for (double[] row : new double[][] {{36, 0, -1}, {5, 0, 175}, {5, 4, 225}, {-12, 0, 40}, {-12, 4, 50}, {-12, 40, 400}}) {
            // Somebody new each time, because Cold Sweat lets players get used to a place.
            try (Site site = new Site(helper)) {
                ServerPlayer player = site.join(site.ground);
                TestClimate.fixed = (float) row[0];
                Temperature.removeModifiers(player, Temperature.Trait.RATE, ArmorInsulationTempModifier.class);
                Temperature.addModifier(player, new ArmorInsulationTempModifier(row[1], 0), Temperature.Trait.RATE, Placement.LAST);
                Site.tick(player, 60); // until it has noticed the change
                String when = row[0] + " °C with " + row[1] + " points of insulation";
                site.assertNear(Site.celsius(Temperature.get(player, Temperature.Trait.WORLD)), row[0], GROUND, "of the player at " + when);
                site.assertNear(Site.secondsToFull(player), row[2], Math.max(1, row[2] * 0.04), "seconds at " + when);
            }
        }
        helper.succeed();
    }

    // Settings of a pack

    /** What a pack has set wins, in each way that Cold Sweat offers, and what it adds is added to Kern. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void settingsOfThePackWin(GameTestHelper helper) {
        try (Site site = new Site(helper)) {
            TestClimate.fixed = -12f;
            RegistryAccess registries = site.level.registryAccess();
            Runnable reload = () -> {
                ConfigSettings.BIOME_TEMPS.load(registries, true);
                ConfigSettings.BIOME_OFFSETS.load(registries, true);
                ConfigSettings.DIMENSION_TEMPS.load(registries, true);
                ConfigSettings.DIMENSION_OFFSETS.load(registries, true);
            };
            List<? extends List<?>> before = WorldSettingsConfig.BIOME_TEMPERATURES.get();
            site.later(() -> {
                WorldSettingsConfig.BIOME_TEMPERATURES.set(before);
                WorldSettingsConfig.BIOME_TEMP_OFFSETS.set(List.of());
                reload.run();
            });
            reload.run();
            site.assertNear(site.coldSweat(site.ground), -12, GROUND, "with the settings of Cold Sweat itself");
            String biome = site.level.getBiome(site.ground).unwrapKey().orElseThrow().location().toString();
            List<List<?>> rows = new ArrayList<>(before);
            rows.removeIf(row -> row.getFirst().equals(biome));
            helper.assertValueEqual(rows.size(), before.size() - 1, "the test needs the row of " + biome);

            WorldSettingsConfig.BIOME_TEMPERATURES.set(List.copyOf(rows));
            reload.run();
            site.assertNear(site.coldSweat(site.ground), -12, GROUND, "without a row for the biome");
            List<List<?>> desert = new ArrayList<>(before);
            desert.add(List.of("minecraft:desert", 1, 2, "C"));
            WorldSettingsConfig.BIOME_TEMPERATURES.set(desert);
            reload.run();
            site.assertNear(site.coldSweat(site.ground), -12, GROUND, "with a row for another biome");
            rows.add(List.of(biome, 21, 23, "C"));
            WorldSettingsConfig.BIOME_TEMPERATURES.set(List.copyOf(rows));
            reload.run();
            site.assertNear(site.coldSweat(site.ground), 23, 1, "with a row of the pack");
            WorldSettingsConfig.BIOME_TEMPERATURES.set(before);
            reload.run();

            // Cold Sweat reads files first and then its settings, where its own default row replaces the file.
            for (boolean hasRow : new boolean[] {true, false}) {
                WorldSettingsConfig.BIOME_TEMPERATURES.set(
                        hasRow ? before : before.stream().filter(row -> !row.getFirst().equals(biome)).toList());
                BiomeTempData file = BiomeTempData.fromToml(List.of(biome, 26, 26, "C"), false, registries);
                file.setConfigType(ConfigData.Type.JSON);
                ConfigSettings.BIOME_TEMPS.load(registries, true);
                ConfigSettings.BIOME_TEMPS.get(registries).put(site.level.getBiome(site.ground), file);
                ConfigSettings.BIOME_TEMPS.load(registries, false);
                site.assertNear(
                        site.coldSweat(site.ground), hasRow ? -12 : 26, GROUND, "with a data file of the pack, and a row: " + hasRow);
            }
            WorldSettingsConfig.BIOME_TEMPERATURES.set(before);
            reload.run();

            WorldSettingsConfig.BIOME_TEMP_OFFSETS.set(List.of(List.of(biome, 5, 5, "C")));
            reload.run();
            site.assertNear(site.coldSweat(site.ground), -7, GROUND, "with 5 degrees more in the biome");
            ConfigSettings.DIMENSION_OFFSETS.get(registries).put(site.level.dimensionTypeRegistration(), dimension(site, 2, true));
            site.assertNear(site.coldSweat(site.ground), -5, GROUND, "with 2 degrees more in the dimension");
            ConfigSettings.DIMENSION_TEMPS.get(registries).put(site.level.dimensionTypeRegistration(), dimension(site, 18, false));
            site.assertNear(site.coldSweat(site.ground), 18, GROUND, "with a temperature for the dimension");
        }
        helper.succeed();
    }

    private static DimensionTempData dimension(Site site, double celsius, boolean isOffset) {
        return new DimensionTempData(
                site.level.dimensionTypeRegistration(), celsius, celsius, Temperature.Units.C, isOffset);
    }

    // The event

    private static double result(TempModifierEvent.Calculate.Post event) {
        NeoForge.EVENT_BUS.post(event);
        return event.getFunction().apply(1.0);
    }

    /** Its part for Serene Seasons does nothing where Kern has seasons, or they would count twice. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void seasonsCountOnce(GameTestHelper helper) {
        try (Site site = new Site(helper)) {
            LivingEntity here = WorldHelper.getDummyPlayer(site.level);
            here.setPos(site.ground.getCenter());
            LivingEntity nether = WorldHelper.getDummyPlayer(site.server.getLevel(Level.NETHER));
            for (boolean on : new boolean[] {true, false}) {
                BrueckeColdSweatConfig.TEMPERATURE.set(on);
                helper.assertValueEqual(
                        result(new TempModifierEvent.Calculate.Post(new SereneSeasonsTempModifier(), here, 1, x -> x + 1, Temperature.Trait.WORLD)),
                        on ? 1.0 : 2.0, "season in the Overworld, on: " + on);
                helper.assertValueEqual(
                        result(new TempModifierEvent.Calculate.Post(new SereneSeasonsTempModifier(), nether, 1, x -> x + 1, Temperature.Trait.WORLD)),
                        2.0, "season in the Nether, on: " + on);
            }
        }
        helper.succeed();
    }

    /** Cold Sweat takes away what clothes protect from after this, at the usual time, so it must already see Kern's degrees. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void clothesProtectFromTheDegreesOfKern(GameTestHelper helper) {
        try (Site site = new Site(helper)) {
            TestClimate.fixed = -12f;
            List<Double> seen = new ArrayList<>();
            Consumer<TempModifierEvent.Calculate.Post> listener = event -> {
                if (event.getModifier() instanceof BiomeTempModifier) {
                    seen.add(Site.celsius(event.getFunction().apply(0.0)));
                }
            };
            NeoForge.EVENT_BUS.addListener(TempModifierEvent.Calculate.Post.class, listener);
            site.later(() -> NeoForge.EVENT_BUS.unregister(listener));
            site.coldSweat(site.ground);
            helper.assertValueEqual(seen.size(), 1, "times");
            site.assertNear(seen.getFirst(), -12, 0.001, "seen by others");
        }
        helper.succeed();
    }

    /** If anything goes wrong, Cold Sweat goes on with its own temperature. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void ownTemperatureReturnsAfterAnError(GameTestHelper helper) {
        try (Site site = new Site(helper)) {
            site.later(() -> ObfuscationReflectionHelper.setPrivateValue(Guard.class, BrueckeColdSweatMod.GUARD, false, "failed"));
            TestClimate.fixed = -12f;
            LivingEntity here = WorldHelper.getDummyPlayer(site.level);
            here.setPos(site.ground.getCenter());
            // As if an update of Cold Sweat had removed a method.
            TempModifierEvent.Calculate.Post event =
                    new TempModifierEvent.Calculate.Post(new BiomeTempModifier(), here, 1, x -> x + 1, Temperature.Trait.WORLD) {
                        @Override
                        public void setFunction(Function<Double, Double> function) {
                            throw new NoSuchMethodError("test");
                        }
                    };
            helper.assertValueEqual(result(event), 2.0, "result of the event with the error");
            helper.assertFalse(BrueckeColdSweatMod.GUARD.isOn(), "the part must be off");
            site.assertNear(site.coldSweat(site.ground), 28.9, 1, "afterwards");
        }
        helper.succeed();
    }
}
