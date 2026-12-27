package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity.BeeReleaseStatus;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Each test runs within one tick of the server, and lets hives and bees tick in a loop instead. It undoes its changes
 * through {@link Session}. All random numbers start from a fixed seed.
 */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class BeeGameTests {
    private static final String TEMPLATE = "empty";

    /** Enough for a bee to leave its hive, and for the hive to ask a few more times. */
    private static final int LEAVE = BeehiveBlockEntity.MIN_OCCUPATION_TICKS_NECTARLESS + 3 * HiveRest.CHECK_INTERVAL;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState GLASS = Blocks.GLASS.defaultBlockState();
    private static final BlockState CAMPFIRE = Blocks.CAMPFIRE.defaultBlockState();

    private BeeGameTests() {}

    /** The dates in the README. They change during a day, and this looks at the start of each day. */
    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void restFollowsTheTemperature(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                assertRest(session, Biomes.PLAINS, 60, 11 + 24, 3 + 48);
                assertRest(session, Biomes.TAIGA, 60, 4 + 24, 10 + 48);
                assertRest(session, Biomes.SNOWY_PLAINS, 60, 12 + 12, 2 + 12 + 48);
                assertRest(session, Biomes.MEADOW, 120, 5 + 24, 9 + 48);
                assertRest(session, Biomes.DESERT, 60, 1, 0);

                session.setDate("winter", 7);
                ServerLevel nether = session.level.getServer().getLevel(Level.NETHER);
                helper.assertFalse(HiveRest.INSTANCE.isResting(nether, session.hive, false), "must not rest in the Nether");
            }
        });
    }

    /** Days are counted from day 1 of spring, and the last one can be in the next year. */
    private static void assertRest(Session session, ResourceKey<Biome> biome, int y, int first, int last) {
        BlockPos pos = session.hive.atY(y);
        session.setBiome(pos, biome);
        List<Integer> resting = new ArrayList<>();
        for (int day = 1; day <= 48; day++) {
            session.setDay(day);
            if (HiveRest.INSTANCE.isResting(session.level, pos, false)) {
                resting.add(day);
            }
        }
        List<Integer> expected = IntStream.rangeClosed(first, last)
                .map(day -> (day - 1) % 48 + 1)
                .sorted()
                .boxed()
                .toList();
        session.helper.assertValueEqual(resting, expected, "days of rest in " + biome.location());
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void hiveKeepsBeesInWhileTheyRest(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                session.placeHive(Blocks.BEEHIVE, 3);
                session.addBeeWithNectar();
                helper.assertValueEqual(session.beesIn(), 3, "a hive has room for three bees");
                session.tickHive(5_000);
                session.assertBees(3, 0, "in winter");

                session.setDate("summer", 7);
                session.tickHive(HiveRest.CHECK_INTERVAL);
                session.assertBees(0, 3, "as soon as it is warm");
            }
        });
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void honeyWaitsUntilSpring(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                session.placeHive(Blocks.BEEHIVE, 0);
                session.addBeeWithNectar();
                session.tickHive(5_000);
                session.assertBees(1, 0, "in winter");
                helper.assertValueEqual(session.honey(), 0, "honey in winter");
                session.setDate("summer", 7);
                session.tickHive(HiveRest.CHECK_INTERVAL);
                session.assertBees(0, 1, "in summer");
                helper.assertTrue(session.honey() > 0, "honey must arrive when the bee leaves");
            }
        });
    }

    /** A bee that may leave does so in the same tick as in vanilla. */
    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void warmHiveIsNotDelayed(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("summer", 7);
                session.placeHive(Blocks.BEEHIVE, 1);
                session.tickHive(BeehiveBlockEntity.MIN_OCCUPATION_TICKS_NECTARLESS + 1);
                session.assertBees(1, 0, "before the time is over");
                session.tickHive(1);
                session.assertBees(0, 1, "when the time is over");
            }
        });
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void beesLeaveInAnEmergency(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                BeehiveBlock block = (BeehiveBlock) Blocks.BEEHIVE;
                BlockState full = block.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5);

                // As with a dispenser, or with smoke.
                session.placeHive(Blocks.BEEHIVE, 3);
                session.set(session.hive, full);
                block.releaseBeesAndResetHoneyLevel(
                        session.level, full, session.hive, null, BeeReleaseStatus.BEE_RELEASED);
                session.assertBees(3, 0, "harvested by a dispenser");
                helper.assertValueEqual(session.honey(), 0, "honey after the harvest");

                // As by a player without smoke.
                session.set(session.hive, full);
                block.releaseBeesAndResetHoneyLevel(
                        session.level, full, session.hive, null, BeeReleaseStatus.EMERGENCY);
                session.assertBees(0, 3, "harvested without smoke");
                session.removeBees();

                // In summer, a dispenser empties the hive at once, however long the bees have been inside.
                session.setDate("summer", 7);
                for (int ticks : new int[] {0, 17}) {
                    session.placeHive(Blocks.BEEHIVE, 3);
                    session.tickHive(ticks);
                    block.releaseBeesAndResetHoneyLevel(
                            session.level, full, session.hive, null, BeeReleaseStatus.BEE_RELEASED);
                    session.assertBees(0, 3, "harvested by a dispenser in summer");
                    session.removeBees();
                }
            }
        });
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void explosionLosesNoBees(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                session.placeHive(Blocks.BEE_NEST, 3);
                BlockPos hive = session.hive;
                PrimedTnt tnt =
                        new PrimedTnt(session.level, hive.getX() + 0.5, hive.getY() + 1.5, hive.getZ() + 0.5, null);
                session.level.explode(
                        tnt, tnt.getX(), tnt.getY(), tnt.getZ(), 4f, Level.ExplosionInteraction.TNT);
                helper.assertTrue(session.level.getBlockState(hive).isAir(), "the nest must be destroyed");
                helper.assertValueEqual(session.beesOut().size(), 3, "bees outside");
            }
        });
    }

    /** Like a chunk that is unloaded in summer and loaded in winter, or a mod that moves the hive with its data. */
    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void savedHiveKeepsItsBees(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("summer", 7);
                session.placeHive(Blocks.BEEHIVE, 3);
                session.tickHive(300);
                CompoundTag saved = session.hiveEntity().saveWithFullMetadata(session.level.registryAccess());
                session.setDate("winter", 7);
                session.set(session.hive, AIR);
                session.set(session.hive, Blocks.BEEHIVE.defaultBlockState());
                session.level.setBlockEntity(BlockEntity.loadStatic(
                        session.hive,
                        session.level.getBlockState(session.hive),
                        saved,
                        session.level.registryAccess()));
                session.tickHive(3_000);
                session.assertBees(3, 0, "loaded in winter");

                // Broken with Silk Touch and placed again: the bees are in the item.
                BeehiveBlockEntity placed =
                        new BeehiveBlockEntity(session.hive, session.level.getBlockState(session.hive));
                placed.applyComponents(
                        session.hiveEntity().collectComponents(), DataComponentPatch.EMPTY);
                session.set(session.hive, AIR);
                session.set(session.hive, Blocks.BEEHIVE.defaultBlockState());
                session.level.setBlockEntity(placed);
                session.tickHive(3_000);
                session.assertBees(3, 0, "placed in winter");
                session.setDate("summer", 7);
                session.tickHive(LEAVE);
                session.assertBees(0, 3, "in the next summer");
            }
        });
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void heatedHiveStaysActive(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                session.assertResting(true, "open sky");
                session.set(session.hive.west(8), CAMPFIRE);
                session.assertResting(true, "campfire without a roof");
                session.set(session.hive.above(5), GLASS);
                session.assertResting(false, "roof and campfire 8 blocks away");
                session.placeHive(Blocks.BEEHIVE, 3);
                session.tickHive(LEAVE);
                session.assertBees(0, 3, "heated hive");
                // Its bees stay active outside, too, also where the fire does not reach.
                for (Bee bee : session.beesOut()) {
                    BlockPos away = session.hive.east(6);
                    bee.moveTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
                }
                session.tickBees(60);
                for (Bee bee : session.beesOut()) {
                    helper.assertTrue(
                            bee.ticksWithoutNectarSinceExitingHive < 200, "a bee of a heated hive must be active");
                }
                session.set(session.hive.west(8), CAMPFIRE.setValue(BlockStateProperties.LIT, false));
                session.assertResting(true, "roof and unlit campfire");
                session.set(session.hive.west(8), AIR);
                session.set(session.hive.west(9), CAMPFIRE);
                session.assertResting(true, "roof and campfire 9 blocks away");
            }
        });
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void beesFlyHomeAndStay(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.buildTerrarium();
                session.set(session.hive.offset(4, -1, 0), Blocks.GRASS_BLOCK.defaultBlockState());
                session.set(session.hive.offset(4, 0, 0), Blocks.DANDELION.defaultBlockState());
                session.placeHive(Blocks.BEEHIVE, 0);
                session.setDate("winter", 7);
                Bee named = session.addBee(session.hive.offset(5, 1, 2), session.hive);
                named.setCustomName(Component.literal("Maja"));
                session.addBee(session.hive.offset(5, 2, -2), null);
                int[] left = {0};
                for (int i = 0; i < 3_000; i++) {
                    int inside = session.beesIn();
                    session.tickHive(1);
                    left[0] += Math.max(0, inside - session.beesIn());
                    session.tickBees(1);
                    for (Bee bee : session.beesOut()) {
                        helper.assertFalse(bee.hasNectar(), "must not pollinate in winter");
                    }
                }
                session.assertBees(2, 0, "a bee with a hive, and one that had to find it");
                helper.assertValueEqual(left[0], 0, "bees that left again");

                session.setDate("summer", 7);
                boolean pollinated = false;
                for (int i = 0; i < 6_000 && !pollinated; i++) {
                    session.tickHive(1);
                    session.tickBees(1);
                    pollinated = session.beesOut().stream().anyMatch(Bee::hasNectar);
                }
                helper.assertTrue(pollinated, "must pollinate in summer");
                helper.assertValueEqual(session.beesIn() + session.beesOut().size(), 2, "bees in summer");
            }
        });
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void restingBeesGrowNoCrops(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            for (boolean winter : new boolean[] {true, false}) {
                try (Session session = new Session(helper)) {
                    session.setDate(winter ? "winter" : "summer", 7);
                    session.buildTerrarium();
                    session.placeHive(Blocks.BEEHIVE, 0);
                    BlockPos crop = session.hive.offset(5, 0, 0);
                    session.set(crop.below(), Blocks.FARMLAND.defaultBlockState());
                    session.set(crop, Blocks.WHEAT.defaultBlockState());
                    Bee bee = session.addBee(crop.above(), session.hive);
                    setNectar(bee);
                    session.set(crop, AIR);
                    session.tickBees(20); // until the bee is checked for the first time
                    session.set(crop, Blocks.WHEAT.defaultBlockState());
                    for (int i = 0; i < 1_500; i++) {
                        // Held above the crop, because it wants to fly home.
                        bee.moveTo(crop.getX() + 0.5, crop.getY() + 1.2, crop.getZ() + 0.5);
                        session.tickBees(1);
                    }
                    int age = ((CropBlock) Blocks.WHEAT).getAge(session.level.getBlockState(crop));
                    helper.assertTrue(
                            winter ? age == 0 : age > 0, "age of the wheat was " + age + ", winter: " + winter);
                }
            }
        });
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void beesWithoutAFreeHiveAreUnharmed(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                session.buildTerrarium();
                session.set(session.hive.offset(4, -1, 0), Blocks.GRASS_BLOCK.defaultBlockState());
                session.set(session.hive.offset(4, 0, 0), Blocks.DANDELION.defaultBlockState());
                Bee bee = session.addBee(session.hive.offset(4, 2, 1), null);
                session.tickBees(3_000);
                assertUnharmed(helper, bee, "without a hive");

                session.placeHive(Blocks.BEEHIVE, 3);
                for (int i = 0; i < 3_000; i++) {
                    session.tickHive(1);
                    session.tickBees(1);
                }
                session.assertBees(3, 1, "with a full hive");
                assertUnharmed(helper, bee, "with a full hive");

                // The hive disappears without its bees, and a new one is placed.
                session.set(session.hive, AIR);
                session.tickBees(100);
                session.placeHive(Blocks.BEEHIVE, 0);
                session.tickBees(3_000);
                session.assertBees(1, 0, "with a new hive");
            }
        });
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void beeOnALeadStays(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                session.buildTerrarium();
                session.placeHive(Blocks.BEEHIVE, 0);
                BlockPos fence = session.hive.offset(6, 0, 0);
                session.set(fence, Blocks.OAK_FENCE.defaultBlockState());
                session.set(fence.offset(1, -1, 0), Blocks.GRASS_BLOCK.defaultBlockState());
                session.set(fence.offset(1, 0, 0), Blocks.DANDELION.defaultBlockState());
                LeashFenceKnotEntity knot = LeashFenceKnotEntity.getOrCreateKnot(session.level, fence);
                session.restore.push(knot::discard);
                Bee bee = session.addBee(fence.above(), session.hive);
                bee.setLeashedTo(knot, true);
                session.tickBees(2_000);
                assertUnharmed(helper, bee, "on a lead");
                helper.assertTrue(bee.isLeashed(), "must still be on the lead");
                helper.assertValueEqual(bee.numCropsGrownSincePollination, BeeListener.RESTING, "mark of a resting bee");
            }
        });
    }

    private static void assertUnharmed(GameTestHelper helper, Bee bee, String name) {
        helper.assertTrue(bee.isAlive(), "must be alive and outside, " + name);
        helper.assertValueEqual(bee.getHealth(), bee.getMaxHealth(), "health " + name);
        helper.assertFalse(bee.hasNectar(), "must not pollinate, " + name);
    }

    /** The game ticks passengers in a different way, but with the same event. */
    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void beeInABoatRestsToo(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                session.buildTerrarium();
                BlockPos pos = session.hive.offset(5, 0, 0);
                Boat boat = EntityType.BOAT.create(session.level);
                boat.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                session.level.addFreshEntity(boat);
                session.restore.push(boat::discard);
                Bee bee = session.addBee(pos.above(), null);
                helper.assertTrue(bee.startRiding(boat, true), "the bee must sit in the boat");
                for (int i = 0; i < 40; i++) {
                    session.level.tickNonPassenger(boat);
                }
                helper.assertTrue(bee.isPassenger(), "the bee must still sit in the boat");
                helper.assertValueEqual(bee.numCropsGrownSincePollination, BeeListener.RESTING, "in winter");
                session.setDate("summer", 7);
                for (int i = 0; i < 40; i++) {
                    session.level.tickNonPassenger(boat);
                }
                helper.assertValueEqual(bee.numCropsGrownSincePollination, 0, "in summer");
            }
        });
    }

    /** Bees outside wake up when it gets warm or the rest is switched off, and cold nights alone do not matter. */
    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void beesOutsideRestOnlyWhileNightsFreeze(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.buildTerrarium();
                Bee bee = session.addBee(session.hive.offset(5, 2, 0), null);
                // About 9 degrees by day and 3 at night.
                session.setDate("fall", 8);
                for (int time : new int[] {6_000, 12_800, 18_000, 23_200}) {
                    session.setTime(time);
                    session.tickBees(40);
                    helper.assertValueEqual(bee.numCropsGrownSincePollination, 0, "fall day 8 at " + time);
                }
                // About 2 degrees by day and -4 at night.
                session.setDate("winter", 1);
                for (int time : new int[] {6_000, 12_800, 18_000, 23_200}) {
                    session.setTime(time);
                    session.tickBees(40);
                    helper.assertValueEqual(
                            bee.numCropsGrownSincePollination, BeeListener.RESTING, "winter day 1 at " + time);
                }
                session.setTime(6_000);
                WetterConfig.BEES_REST.set(false);
                session.tickBees(20);
                helper.assertValueEqual(bee.numCropsGrownSincePollination, 0, "after switching off");
            }
        });
    }

    /** It must notice the campfire although it has been resting, and must not fall back into its rest. */
    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void beeWithoutHiveWakesUpAtACampfire(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                session.buildTerrarium();
                session.set(session.hive.offset(4, -1, 0), Blocks.GRASS_BLOCK.defaultBlockState());
                session.set(session.hive.offset(4, 0, 0), Blocks.DANDELION.defaultBlockState());
                Bee bee = session.addBee(session.hive.offset(4, 2, 1), null);
                session.tickBees(2_000);
                assertUnharmed(helper, bee, "before the campfire is lit");
                session.set(session.hive.offset(4, -3, 0), CAMPFIRE);
                for (int i = 0; i < 6_000 && !bee.hasNectar(); i++) {
                    session.tickBees(1);
                }
                helper.assertTrue(bee.hasNectar(), "must pollinate in the heated terrarium");
            }
        });
    }

    /** From the middle of fall to the middle of spring. Hive and bees tick all the time, by day and at night. */
    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void noBeeIsLostOverTheWinter(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.buildTerrarium();
                session.placeHive(Blocks.BEE_NEST, 0);
                for (int i = 0; i < 3; i++) {
                    Bee bee = session.addBee(session.hive.offset(3 + i, 2, 0), session.hive);
                    bee.setCustomName(Component.literal("Bee " + i));
                }
                int longestRest = 0;
                for (int day = 24 + 7; day <= 48 + 7; day++) {
                    session.setDay((day - 1) % 48 + 1);
                    session.setTime(6_000); // the rule is about the temperature by day
                    boolean resting = HiveRest.INSTANCE.isResting(session.level, session.hive, false);
                    longestRest = resting ? longestRest + 1 : longestRest;
                    int left = 0;
                    for (int time : new int[] {1_000, 6_000, 18_000}) {
                        session.setTime(time);
                        for (int i = 0; i < 800; i++) {
                            int inside = session.beesIn();
                            session.tickHive(1);
                            left += Math.max(0, inside - session.beesIn());
                            session.tickBees(1);
                        }
                        helper.assertValueEqual(
                                session.beesIn() + session.beesOut().size(), 3, "bees on day " + day + " at " + time);
                    }
                    if (resting) {
                        helper.assertValueEqual(left, 0, "bees that left on day " + day);
                    }
                    if (longestRest > 1 && resting) {
                        helper.assertValueEqual(session.beesIn(), 3, "bees inside on day " + day);
                    }
                }
                // From day 11 of fall to day 3 of spring at the start of the day.
                helper.assertValueEqual(longestRest, 17, "days of rest");
                session.hiveEntity().emptyAllLivingFromHive(
                        null, session.level.getBlockState(session.hive), BeeReleaseStatus.EMERGENCY);
                List<String> names = session.beesOut().stream()
                        .map(bee -> bee.getName().getString())
                        .sorted()
                        .toList();
                helper.assertValueEqual(names, List.of("Bee 0", "Bee 1", "Bee 2"), "names after the winter");
            }
        });
    }

    /** Lets the calendar run through the exact moments when the rest begins and ends. */
    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void beesDoNotGoInAndOutWhenTheRestBeginsOrEnds(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.override(Session.kernSetting("calendar.pauseWhenEmpty"), false);
                session.buildTerrarium();
                session.placeHive(Blocks.BEEHIVE, 0);
                session.setDate("fall", 10);
                for (int i = 0; i < 3; i++) {
                    session.addBee(session.hive.offset(4 + i, 2, 0), session.hive);
                }
                session.assertResting(false, "at the start of day 10 of fall");
                int[] begin = countMoves(session, 3_000);
                session.assertResting(true, "later on day 10 of fall");
                helper.assertValueEqual(begin[0], 3, "bees that went in when the rest began");
                helper.assertValueEqual(begin[1], 0, "bees that left when the rest began");

                session.setDate("spring", 3);
                session.advanceCalendar(23_000);
                session.assertResting(true, "late on day 3 of spring");
                int[] end = countMoves(session, 1_500);
                session.assertResting(false, "at the start of day 4 of spring");
                helper.assertValueEqual(end[0], 0, "bees that went in when the rest ended");
                helper.assertValueEqual(end[1], 3, "bees that left when the rest ended");
            }
        });
    }

    /** @return how many bees went into the hive, and how many left it */
    private static int[] countMoves(Session session, int ticks) {
        int[] moves = new int[2];
        for (int i = 0; i < ticks; i++) {
            session.advanceCalendar(1);
            int before = session.beesIn();
            session.tickHive(1);
            int between = session.beesIn();
            session.tickBees(1);
            moves[0] += session.beesIn() - between;
            moves[1] += before - between;
        }
        return moves;
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void hivesOutsideTheTagNeverRest(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                session.placeHive(TestHives.HIVE.get(), 3);
                session.tickHive(LEAVE);
                session.assertBees(0, 3, "hive of another mod");
                session.tickBees(60);
                for (Bee bee : session.beesOut()) {
                    helper.assertTrue(bee.ticksWithoutNectarSinceExitingHive < 200, "its bees must be left alone");
                }
            }
        });
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void switchedOffIsVanilla(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                session.placeHive(Blocks.BEEHIVE, 3);
                session.tickHive(LEAVE);
                session.assertBees(3, 0, "switched on");
                WetterConfig.BEES_REST.set(false);
                session.tickHive(1);
                session.assertBees(0, 3, "one tick after switching off");
                session.tickBees(60);
                for (Bee bee : session.beesOut()) {
                    helper.assertTrue(bee.ticksWithoutNectarSinceExitingHive < 200, "bees must be left alone");
                }
            }
        });
    }

    @GameTest(template = TEMPLATE, skyAccess = true, timeoutTicks = 400)
    public static void nothingHappensWhileRaureifIsOff(GameTestHelper helper) {
        whenLoaded(helper, () -> {
            ClimateApi switchedOff = (ClimateApi) Proxy.newProxyInstance(
                    ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                        if (method.getName().equals("isActive")) {
                            return false;
                        }
                        throw new AssertionError("must not be called while Raureif is off: " + method);
                    });
            try (Session session = new Session(helper)) {
                session.setDate("winter", 7);
                HiveRest off = new HiveRest(switchedOff);
                BlockState hive = Blocks.BEEHIVE.defaultBlockState();
                BeehiveBlockEntity.Occupant occupant = BeehiveBlockEntity.Occupant.create(602);
                session.setTime(18_000);
                helper.assertTrue(
                        HiveRest.INSTANCE.keepsBeeIn(
                                session.level, session.hive, hive, occupant, null, BeeReleaseStatus.BEE_RELEASED),
                        "must not rely on the game at night");
                session.setTime(6_000);
                for (HiveRest rest : List.of(off, HiveRest.INSTANCE)) {
                    helper.assertValueEqual(
                            rest.keepsBeeIn(
                                    session.level, session.hive, hive, occupant, null, BeeReleaseStatus.BEE_RELEASED),
                            rest != off,
                            "kept in");
                }
                Bee bee = session.addBee(session.hive, null);
                assertSentHome(helper, bee, new BeeListener(off, () -> true), false, "Raureif is off");
                // If the mixin is missing, hives let bees out, so they must not be sent home either.
                assertSentHome(helper, bee, new BeeListener(HiveRest.INSTANCE, () -> false), false, "no mixin");
                assertSentHome(helper, bee, new BeeListener(HiveRest.INSTANCE, () -> true), true, "all is on");
                helper.assertValueEqual(bee.numCropsGrownSincePollination, BeeListener.RESTING, "mark, all is on");
                // A mod that breaks the mixin can be added while a bee rests outside.
                new BeeListener(HiveRest.INSTANCE, () -> false).onTick(new EntityTickEvent.Post(bee));
                helper.assertValueEqual(bee.numCropsGrownSincePollination, 0, "mark, no mixin");
            }
        });
    }

    private static void assertSentHome(
            GameTestHelper helper, Bee bee, BeeListener listener, boolean expected, String name) {
        bee.tickCount = 20;
        listener.onTick(new EntityTickEvent.Post(bee));
        helper.assertValueEqual(bee.ticksWithoutNectarSinceExitingHive > 3600, expected, "sent home, " + name);
    }

    @GameTest(template = TEMPLATE)
    public static void mixinIsInPlace(GameTestHelper helper) {
        helper.assertTrue(HiveMixinPlugin.isApplied(), "the mixin for hives is missing");
        helper.succeed();
    }

    /**
     * Waits until the entities of all chunks around the hive are loaded, and then runs the test in one tick. Before
     * that, bees there cannot be found. The framework only waits for the chunk of the test itself. It also releases the
     * chunks afterwards.
     */
    private static void whenLoaded(GameTestHelper helper, Runnable test) {
        ServerLevel level = helper.getLevel();
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(helper.absolutePos(BlockPos.ZERO)), 2)
                .toList();
        chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        helper.startSequence()
                .thenWaitUntil(() -> chunks.forEach(chunk -> helper.assertTrue(
                        level.areEntitiesLoaded(chunk.toLong())
                                && level.isPositionEntityTicking(chunk.getWorldPosition()),
                        "chunk " + chunk + " is not ready")))
                .thenExecute(test)
                .thenSucceed();
    }

    private static void setNectar(Bee bee) {
        CompoundTag data = new CompoundTag();
        bee.addAdditionalSaveData(data);
        data.putBoolean("HasNectar", true);
        bee.readAdditionalSaveData(data);
    }

    /**
     * A place in plains at noon, with 12 days per season and the default settings, whatever the config files say. On
     * close, also after a failure, all changes are undone and all bees are removed.
     */
    private static final class Session implements AutoCloseable {
        private static final long SEED = 20261227L;

        /** Nothing around it is updated, so nothing flows, falls or breaks. */
        private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        /** The game mixes biomes at their borders, so the position needs the same biome around it. */
        private static final int BIOME_MARGIN = 4;

        private static final List<String> SEASONS = List.of("spring", "summer", "fall", "winter");

        private final GameTestHelper helper;
        private final ServerLevel level;
        private final BlockPos hive;
        private final Deque<Runnable> restore = new ArrayDeque<>();
        private long nextSeed = SEED;

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            // Below the height where it gets colder.
            hive = helper.absolutePos(BlockPos.ZERO).atY(60);
            SeasonInfo date = ClimateApi.get().season(level);
            long dayTime = level.getDayTime();
            restore.push(() -> {
                runSeasonCommand(date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason());
                level.setDayTime(dayTime);
                level.updateSkyBrightness();
                level.random.setSeed(RandomSource.create().nextLong());
            });
            override(kernSetting("calendar.seasonLengthDays"), 12);
            override(kernSetting("climate.altitudeCooling"), true);
            override(WetterConfig.BEES_REST, WetterConfig.BEES_REST.getDefault());
            restore.push(this::removeBees);
            level.random.setSeed(SEED);
            setTime(6_000);
            setBiome(hive, Biomes.PLAINS);
        }

        private <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        /** Kern's settings are not part of its API, so this finds them by name. */
        private static <T> ModConfigSpec.ConfigValue<T> kernSetting(String path) {
            ModConfig config = ModConfigs.getConfigSet(ModConfig.Type.SERVER).stream()
                    .filter(each -> each.getModId().equals("raureif_kern"))
                    .findFirst()
                    .orElseThrow();
            return ((ModConfigSpec) config.getSpec()).getValues().get(path);
        }

        void setTime(int dayTime) {
            level.setDayTime(dayTime);
            level.updateSkyBrightness();
        }

        void setDate(String season, int day) {
            runSeasonCommand(season + " " + day);
            SeasonInfo date = ClimateApi.get().season(level);
            helper.assertValueEqual(
                    date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason(),
                    season + " " + day,
                    "date");
        }

        /** @param day 1 to 48, counted from day 1 of spring */
        void setDay(int day) {
            setDate(SEASONS.get((day - 1) / 12), (day - 1) % 12 + 1);
        }

        private void runSeasonCommand(String arguments) {
            level.getServer()
                    .getCommands()
                    .performPrefixedCommand(
                            level.getServer().createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set " + arguments);
        }

        /** Fires the end of server ticks, which is when Kern's calendar moves on. The time of day stays. */
        void advanceCalendar(int ticks) {
            for (int i = 0; i < ticks; i++) {
                EventHooks.fireServerTickPost(() -> true, level.getServer());
            }
        }

        void setBiome(BlockPos pos, ResourceKey<Biome> biome) {
            Holder<Biome> previous = level.getBiome(pos);
            restore.push(() -> fillBiome(pos, previous));
            fillBiome(pos, level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(biome));
            helper.assertTrue(level.getBiome(pos).is(biome), "the biome must be " + biome.location());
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

        void set(BlockPos target, BlockState state) {
            BlockState previous = level.getBlockState(target);
            restore.push(() -> level.setBlock(target, previous, FLAGS));
            level.setBlock(target, state, FLAGS);
        }

        /** Closed glass walls, so that no bee can fly away. The roof alone does not keep a hive active. */
        void buildTerrarium() {
            BlockPos from = hive.offset(-3, -2, -7);
            BlockPos to = hive.offset(11, 6, 7);
            AABB inside = AABB.encapsulatingFullBlocks(from.offset(1, 1, 1), to.offset(-1, -1, -1));
            for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                if (!inside.contains(pos.getCenter())) {
                    set(pos.immutable(), GLASS);
                }
            }
        }

        /** The hive faces east, where all tests have free space. */
        void placeHive(Block block, int bees) {
            set(hive, AIR);
            set(hive, block.defaultBlockState().setValue(BeehiveBlock.FACING, Direction.EAST));
            for (int i = 0; i < bees; i++) {
                hiveEntity().storeBee(BeehiveBlockEntity.Occupant.create(0));
            }
        }

        BeehiveBlockEntity hiveEntity() {
            return (BeehiveBlockEntity) level.getBlockEntity(hive);
        }

        Bee addBee(BlockPos pos, BlockPos home) {
            Bee bee = EntityType.BEE.create(level);
            bee.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            if (home != null) {
                bee.setHivePos(home);
            }
            bee.getRandom().setSeed(nextSeed++);
            level.addFreshEntity(bee);
            helper.assertTrue(level.getEntity(bee.getId()) == bee, "the bee must be in the world");
            return bee;
        }

        /** Puts a bee with nectar into the hive, if there is room. */
        void addBeeWithNectar() {
            Bee bee = addBee(hive.east(), hive);
            setNectar(bee);
            hiveEntity().addOccupant(bee);
            bee.discard();
        }

        void tickHive(int ticks) {
            for (int i = 0; i < ticks; i++) {
                BeehiveBlockEntity.serverTick(level, hive, level.getBlockState(hive), hiveEntity());
            }
        }

        /** Like the game does it, with all events. */
        void tickBees(int ticks) {
            for (int i = 0; i < ticks; i++) {
                for (Bee bee : beesOut()) {
                    if (bee.tickCount == 0) {
                        bee.getRandom().setSeed(nextSeed++); // has just left a hive
                    }
                    level.tickNonPassenger(bee);
                }
            }
        }

        int beesIn() {
            return hiveEntity().getOccupantCount();
        }

        List<Bee> beesOut() {
            return level.getEntitiesOfClass(Bee.class, new AABB(hive).inflate(24), Entity::isAlive);
        }

        int honey() {
            return level.getBlockState(hive).getValue(BeehiveBlock.HONEY_LEVEL);
        }

        void assertBees(int in, int out, String name) {
            helper.assertValueEqual(beesIn(), in, "bees in the hive, " + name);
            helper.assertValueEqual(beesOut().size(), out, "bees outside, " + name);
        }

        void assertResting(boolean expected, String name) {
            helper.assertValueEqual(HiveRest.INSTANCE.isResting(level, hive, false), expected, "resting, " + name);
        }

        void removeBees() {
            beesOut().forEach(Entity::discard);
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
