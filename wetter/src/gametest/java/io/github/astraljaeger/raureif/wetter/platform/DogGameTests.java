package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.WolfVariants;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Dogs in snow and heat. Each test runs within one tick of the server, and lets the dogs tick in a loop. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class DogGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "dogs";

    /** Each look only leads to something by chance, so this is enough for dozens of them. */
    private static final int LONG = 40 * DogGoal.PAUSE;

    private DogGameTests() {}

    private static EventSession ground(GameTestHelper helper, Block block) {
        EventSession session = new EventSession(helper);
        session.floor(0, block.defaultBlockState());
        return session;
    }

    private static Wolf wolf(EventSession session, int x, int z) {
        Wolf wolf = EntityType.WOLF.create(session.level);
        wolf.moveTo(session.at(x, 1, z).getBottomCenter());
        wolf.goalSelector.removeAllGoals(RandomStrollGoal.class::isInstance); // by chance, it would walk away first
        session.later(wolf::discard);
        session.level.addFreshEntity(wolf);
        return wolf;
    }

    private static boolean does(Wolf wolf, Class<? extends DogGoal> what) {
        return wolf.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.isRunning() && what.isInstance(goal.getGoal()));
    }

    private static void tick(Wolf... wolves) {
        for (Wolf wolf : wolves) {
            wolf.tickCount++;
            wolf.tick();
        }
    }

    private static boolean tickUntil(int most, BooleanSupplier isSo, Wolf... wolves) {
        for (int i = 0; i < most && !isSo.getAsBoolean(); i++) {
            tick(wolves);
        }
        return isSo.getAsBoolean();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void dogsPlayInSnow(GameTestHelper helper) {
        try (EventSession session = ground(helper, Blocks.SNOW_BLOCK)) {
            Wolf wolf = wolf(session, 8, 8);
            ServerPlayer owner = session.join(session.at(3, 1, 3));
            wolf.tame(owner);
            helper.assertTrue(tickUntil(LONG, () -> does(wolf, DogsInTheSnow.class), wolf), "it never plays");
            Set<BlockPos> places = new HashSet<>();
            boolean shakes = false;
            for (int i = 0; i < 1_200 && does(wolf, DogsInTheSnow.class); i++) {
                tick(wolf);
                places.add(wolf.blockPosition());
                shakes |= wolf.getBodyRollAngle(1, 0) != 0;
                helper.assertTrue(wolf.distanceTo(owner) < 12, "too far from its owner: " + wolf.distanceTo(owner));
            }
            helper.assertFalse(does(wolf, DogsInTheSnow.class), "it never stops");
            helper.assertTrue(places.size() >= 6, "places it has run to: " + places.size());
            helper.assertTrue(shakes, "it shakes off the snow");
            helper.assertFalse(tickUntil(3_000, () -> does(wolf, DogsInTheSnow.class), wolf), "it is tired");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void dogsPlayTogether(GameTestHelper helper) {
        try (EventSession session = ground(helper, Blocks.SNOW_BLOCK)) {
            Wolf one = wolf(session, 6, 8);
            Wolf two = wolf(session, 9, 8);
            helper.assertTrue(
                    tickUntil(LONG, () -> does(one, DogsInTheSnow.class) && does(two, DogsInTheSnow.class), one, two), "both at once");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void snowIsNotImportant(GameTestHelper helper) {
        for (int i = 0; i < 4; i++) {
            try (EventSession session = ground(helper, i == 0 ? Blocks.STONE : Blocks.SNOW_BLOCK)) {
                Wolf wolf = wolf(session, 8, 8);
                if (i == 1) {
                    wolf.setTame(true, false);
                    wolf.setOrderedToSit(true);
                } else if (i == 2) {
                    session.override(WetterConfig.DOGS_PLAY, false);
                } else if (i == 3) {
                    wolf.setInLoveTime(LONG);
                }
                helper.assertFalse(tickUntil(LONG / 2, () -> does(wolf, DogsInTheSnow.class), wolf), "it plays in case " + i);
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void aGuardSitsInTheSnowAtNight(GameTestHelper helper) {
        try (EventSession session = ground(helper, Blocks.SNOW_BLOCK)) {
            Wolf wolf = wolf(session, 8, 8);
            wolf.tame(session.join(session.at(5, 1, 5))); // without its owner, a dog of the game sits down by itself
            KernCalendar.setDayTime(session.level, 18_000);
            helper.assertTrue(tickUntil(LONG, () -> does(wolf, DogsInTheSnow.class), wolf), "it never sits down");
            tick(wolf, wolf, wolf);
            helper.assertTrue(wolf.isInSittingPose() && !wolf.isOrderedToSit(), "it sits without an order");
            KernCalendar.setDayTime(session.level, 6_000);
            tick(wolf, wolf, wolf);
            helper.assertFalse(wolf.isInSittingPose(), "it gets up in the morning");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void dogsSitInTheShade(GameTestHelper helper) {
        try (EventSession session = ground(helper, Blocks.STONE)) {
            for (BlockPos pos : BlockPos.betweenClosed(session.at(10, 5, 10), session.at(14, 5, 14))) {
                session.set(pos.immutable(), Blocks.OAK_PLANKS.defaultBlockState());
            }
            Wolf wolf = wolf(session, 5, 5);
            Wolf striped = wolf(session, 5, 6);
            striped.setVariant(session.level.registryAccess().registryOrThrow(Registries.WOLF_VARIANT).getHolderOrThrow(WolfVariants.STRIPED));
            helper.assertFalse(tickUntil(LONG / 8, () -> does(wolf, DogsInTheHeat.class), wolf), "at 15 degrees");
            TestClimate.fix(35f);
            helper.assertTrue(tickUntil(LONG, wolf::isInSittingPose, wolf), "it never sits down");
            helper.assertTrue(ClimateApi.get().isSheltered(session.level, wolf.blockPosition()), "in the sun");
            helper.assertFalse(tickUntil(LONG / 4, () -> does(striped, DogsInTheHeat.class), striped), "one from a hot place");
            TestClimate.fix(20f);
            tick(wolf, wolf, wolf);
            helper.assertFalse(wolf.isInSittingPose(), "it gets up when it is cooler");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void dogsStandInShallowWater(GameTestHelper helper) {
        try (EventSession session = ground(helper, Blocks.STONE)) {
            session.floor(-1, Blocks.STONE.defaultBlockState());
            Wolf wolf = wolf(session, 10, 10);
            TestClimate.fix(35f);
            for (BlockPos pos : BlockPos.betweenClosed(session.at(3, 0, 3), session.at(6, 0, 6))) {
                session.set(pos.immutable(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
            }
            helper.assertFalse(tickUntil(LONG / 8, () -> does(wolf, DogsInTheHeat.class), wolf), "it goes into a stream");
            for (BlockPos pos : BlockPos.betweenClosed(session.at(3, 0, 3), session.at(6, 0, 6))) {
                session.set(pos.immutable(), Blocks.WATER.defaultBlockState());
            }
            helper.assertTrue(
                    tickUntil(LONG, () -> wolf.isInWater() && does(wolf, DogsInTheHeat.class), wolf), "it never goes into the water");
            for (int i = 0; i < 200; i++) {
                tick(wolf);
            }
            helper.assertTrue(wolf.isInWater() && !wolf.isInSittingPose(), "it stands there");
        }
        helper.succeed();
    }
}
