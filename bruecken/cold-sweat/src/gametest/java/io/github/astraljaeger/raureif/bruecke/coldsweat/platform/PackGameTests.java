package io.github.astraljaeger.raureif.bruecke.coldsweat.platform;

import com.momosoftworks.coldsweat.api.util.Temperature;
import com.momosoftworks.coldsweat.util.world.WorldHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Cold Sweat next to all Raureif mods. */
@GameTestHolder("raureif_packtest_coldsweat")
@PrefixGameTestTemplate(false)
public final class PackGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "coldsweat";

    /** Blocks above the ground, in a world that is only four blocks thick. */
    private static final int CELLAR = 125;

    private PackGameTests() {}

    /**
     * @param celsius what a player feels after half a minute in a place
     * @param seconds until somebody who comes there is fully cold or hot, or -1 for never
     */
    private record Felt(double celsius, double seconds) {
        /** Somebody new each time, because Cold Sweat lets players get used to a place. */
        static Felt at(GameTestHelper helper, long time, int height, Consumer<Site> build) {
            try (Site site = new Site(helper)) {
                site.level.setDayTime(time);
                build.accept(site);
                ServerPlayer player = site.join(site.ground.above(height));
                player.baseTick(); // notices water
                Site.tick(player, 600);
                return new Felt(
                        Site.celsius(Temperature.get(player, Temperature.Trait.WORLD)), Site.secondsToFull(player));
            }
        }

        boolean isSafe() {
            return seconds < 0;
        }
    }

    private static void roof(Site site) {
        for (BlockPos pos : BlockPos.betweenClosed(site.ground.offset(-3, 3, -3), site.ground.offset(3, 3, 3))) {
            site.set(pos.immutable(), Blocks.STONE.defaultBlockState());
        }
        site.waitForLight();
    }

    private static Consumer<Site> roofAndFires(int fires) {
        return site -> {
            roof(site);
            Direction.Plane.HORIZONTAL.stream()
                    .limit(fires)
                    .forEach(side -> site.set(site.ground.relative(side), Blocks.CAMPFIRE.defaultBlockState()));
        };
    }

    /**
     * Wetter says: "Fires, a roof and deep cellars help." In real time, because the game itself brings the snow, and by day
     * and at night.
     */
    @GameTest(template = TEMPLATE, batch = "coldsweat_blizzard", skyAccess = true, timeoutTicks = 400)
    public static void whatHelpsInABlizzard(GameTestHelper helper) {
        Site site = new Site(helper);
        double usual;
        try {
            site.run("raureif season set winter 18");
            usual = site.kern(site.ground);
            site.startEvent("winter", "blizzard");
        } catch (RuntimeException e) {
            site.close();
            throw e;
        }
        helper.runAfterDelay(150, () -> {
            try (site) {
                site.level.setDayTime(Site.NOON);
                site.assertNear(site.kern(site.ground), usual - 10, 0.5, "of Kern in a blizzard");
                for (long time : new long[] {Site.NOON, Site.MIDNIGHT}) {
                    site.level.setDayTime(time);
                    double kern = site.kern(site.ground);
                    List<Felt> felt = new ArrayList<>(List.of(Felt.at(helper, time, 0, here -> {})));
                    for (int fires = 0; fires <= 2; fires++) {
                        felt.add(Felt.at(helper, time, 0, roofAndFires(fires)));
                    }
                    String all = "at " + time + " with " + kern + " °C: open, roof, 1 and 2 fires: " + felt;
                    // Cold Sweat takes the snow in plains for rain, which cools a bit more, most of all in the open.
                    helper.assertTrue(felt.getFirst().celsius < kern && felt.getFirst().celsius > kern - 11, all);
                    for (int i = 1; i < felt.size(); i++) {
                        helper.assertTrue(felt.get(i).celsius > felt.get(i - 1).celsius + 3, i + " does not help " + all);
                        helper.assertTrue(
                                felt.get(i).isSafe() || felt.get(i).seconds > felt.get(i - 1).seconds, i + " gives no time " + all);
                    }
                    helper.assertValueEqual(felt.getLast().isSafe(), time == Site.NOON, "safe with 2 fires " + all);
                    Felt cellar = Felt.at(helper, time, CELLAR, here -> here.ceiling(CELLAR + 25));
                    helper.assertTrue(cellar.isSafe(), "in a cellar at " + time + ": " + cellar);
                }
            }
            helper.succeed();
        });
    }

    /** Wetter says: "Shade, water and deep cellars help." In plains, somebody with Cold Sweat needs none of them. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whatHelpsInAHeatwave(GameTestHelper helper) {
        try (Site site = new Site(helper)) {
            site.run("raureif season set summer 18");
            double usual = site.kern(site.ground);
            site.startEvent("summer", "heatwave");
            double kern = site.kern(site.ground);
            site.assertNear(kern, usual + 12, 0.5, "of Kern in a heatwave");
            Felt open = Felt.at(helper, Site.NOON, 0, here -> {});
            Felt shade = Felt.at(helper, Site.NOON, 0, PackGameTests::roof);
            Felt water = Felt.at(helper, Site.NOON, 0, here -> here.set(here.ground, Blocks.WATER.defaultBlockState()));
            Felt cellar = Felt.at(helper, Site.NOON, CELLAR, here -> here.ceiling(CELLAR + 25));
            String all = "open " + open + ", shade " + shade + ", water " + water + ", cellar " + cellar;
            site.assertNear(open.celsius, kern, 0.2, "in the open");
            helper.assertTrue(open.isSafe(), all);
            helper.assertTrue(shade.celsius < open.celsius - 1, all);
            helper.assertTrue(water.celsius < open.celsius - 3, all);
            helper.assertTrue(cellar.celsius < open.celsius - 10, all);
        }
        helper.succeed();
    }

    /** Hitze leaves the player to Cold Sweat, and what others of Raureif still show is what Cold Sweat starts from. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void temperaturesAgree(GameTestHelper helper) {
        try (Site site = new Site(helper)) {
            for (String season : List.of("summer", "winter")) {
                site.run("raureif season set " + season + " 18");
                ServerPlayer player = site.join(site.ground);
                Site.tick(player, 100);
                double shown = Site.celsius(Temperature.get(player, Temperature.Trait.WORLD));
                site.assertNear(shown, site.kern(site.ground), 0.2, "on the thermometer in " + season);
                List<String> warmth = site.run(player.createCommandSourceStack(), "raureif warmth");
                helper.assertTrue(
                        warmth.getFirst().endsWith("because their body temperature comes from Cold Sweat."), "warmth: " + warmth);
                helper.assertFalse(warmth.toString().contains("°C"), "warmth: " + warmth);
                String degrees = Math.round(site.kern(site.ground)) + " °C by day";
                for (String command : List.of("raureif growth", "raureif water")) {
                    String answer = site.run(player.createCommandSourceStack(), command).toString();
                    helper.assertTrue(answer.contains(" " + degrees), command + " without " + degrees + ": " + answer);
                }
                site.leave(player);
            }
        }
        helper.succeed();
    }

    /** Cold Sweat melts ice by its own temperature. On the warmest day on which water freezes. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void iceOfWetterStays(GameTestHelper helper) {
        for (boolean on : new boolean[] {true, false}) {
            try (Site site = new Site(helper)) {
                TestClimate.fixed = 0f;
                // Far above the machines of the test itself, near which water never freezes.
                BlockPos pond = site.ground.above(40);
                site.set(pond.below(), Blocks.STONE.defaultBlockState());
                Direction.Plane.HORIZONTAL.forEach(side -> site.set(pond.relative(side), Blocks.STONE.defaultBlockState()));
                site.set(pond, Blocks.WATER.defaultBlockState());
                for (int i = 0; i < 2_000 && !site.level.getBlockState(pond).is(Blocks.ICE); i++) {
                    site.level.tickPrecipitation(pond);
                }
                helper.assertTrue(site.level.getBlockState(pond).is(Blocks.ICE), "Wetter must freeze the pond");
                BrueckeColdSweatConfig.TEMPERATURE.set(on);
                WorldHelper.getRoughTemperatureAt(site.level, pond, 2); // it keeps an old one for a while
                for (int i = 0; i < 100; i++) {
                    BlockState state = site.level.getBlockState(pond);
                    if (state.is(Blocks.ICE)) {
                        state.randomTick(site.level, pond, RandomSource.create(i));
                    }
                }
                helper.assertValueEqual(site.level.getBlockState(pond).is(Blocks.ICE), on, "ice stays, with the Brücke on: " + on);
            }
        }
        helper.succeed();
    }
}
