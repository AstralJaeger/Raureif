package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Villagers on cold evenings. Each test runs within one tick of the server, and lets time pass in a loop. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class VillagerGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "villagers";

    private static final int EVENING = 10_000;

    /** Long enough to look, and to walk there. */
    private static final int A_WHILE = 1_000;

    private static final BlockState FIRE = Blocks.CAMPFIRE.defaultBlockState();

    private VillagerGameTests() {}

    /** A square with a bell and a fire, on a cold evening. */
    private static EventSession square(GameTestHelper helper, BlockState fire) {
        EventSession session = new EventSession(helper);
        session.later(() -> VillagersByTheFire.onStop(null));
        session.floor(0, Blocks.STONE.defaultBlockState());
        session.set(session.at(2, 1, 2), Blocks.BELL.defaultBlockState());
        session.set(session.at(8, 1, 8), fire);
        KernCalendar.setDayTime(session.level, EVENING);
        TestClimate.fix(-3f);
        return session;
    }

    private static Villager villager(EventSession session, int x, int z) {
        Villager villager = EntityType.VILLAGER.create(session.level);
        villager.moveTo(session.at(x, 1, z).getBottomCenter());
        villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(session.level.dimension(), session.at(2, 1, 2)));
        session.later(villager::discard);
        session.level.addFreshEntity(villager);
        return villager;
    }

    private static void tick(EventSession session, int count, Villager... villagers) {
        for (int i = 0; i < count; i++) {
            session.step(1);
            for (Villager villager : villagers) {
                villager.tickCount++;
                villager.tick();
            }
        }
    }

    private static boolean gathers(Villager villager) {
        return goal(villager).isRunning();
    }

    private static WrappedGoal goal(Villager villager) {
        return villager.goalSelector.getAvailableGoals().stream()
                .filter(goal -> goal.getGoal() instanceof VillagersByTheFire)
                .findFirst()
                .orElseThrow();
    }

    private static boolean isAtFire(EventSession session, Villager villager) {
        BlockPos away = villager.blockPosition().subtract(session.at(8, 1, 8));
        return Math.max(Math.abs(away.getX()), Math.abs(away.getZ())) == 2;
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void villagersGatherAtAFire(GameTestHelper helper) {
        try (EventSession session = square(helper, FIRE)) {
            Villager[] all = {villager(session, 3, 4), villager(session, 4, 3), villager(session, 12, 12)};
            tick(session, A_WHILE, all);
            for (Villager villager : all) {
                helper.assertTrue(isAtFire(session, villager), "not at the fire: " + villager.blockPosition().subtract(session.at(0, 0, 0)));
                helper.assertTrue(villager.getHealth() == villager.getMaxHealth(), "burnt");
            }
            List<BlockPos> places = Stream.of(all).map(Villager::blockPosition).distinct().toList();
            helper.assertValueEqual(places.size(), all.length, "places");

            all[0].getBrain().setActiveActivityIfPossible(Activity.PANIC);
            helper.assertFalse(goal(all[0]).canContinueToUse(), "danger is more important");

            KernCalendar.setDayTime(session.level, 12_000);
            tick(session, 4, all);
            helper.assertFalse(gathers(all[1]) || gathers(all[2]), "they go to bed");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void theyLeaveAFireThatGoesOut(GameTestHelper helper) {
        try (EventSession session = square(helper, FIRE)) {
            Villager villager = villager(session, 4, 4);
            tick(session, A_WHILE / 2, villager);
            helper.assertTrue(gathers(villager), "at the fire");
            session.set(session.at(8, 1, 8), FIRE.setValue(CampfireBlock.LIT, false));
            tick(session, A_WHILE / 2, villager);
            helper.assertFalse(gathers(villager), "at cold ashes");
        }
        helper.succeed();
    }

    /** The one on the roof is closer to the bell. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void aFireOnARoofDoesNotStopThem(GameTestHelper helper) {
        try (EventSession session = square(helper, Blocks.AIR.defaultBlockState())) {
            for (BlockPos pos : BlockPos.betweenClosed(session.at(6, 4, 6), session.at(10, 4, 10))) {
                session.set(pos.immutable(), Blocks.STONE.defaultBlockState());
            }
            session.set(session.at(8, 5, 8), FIRE);
            session.set(session.at(13, 1, 3), FIRE);
            Villager villager = villager(session, 4, 4);
            tick(session, A_WHILE, villager);
            helper.assertTrue(gathers(villager), "it has found no fire");
            BlockPos away = villager.blockPosition().subtract(session.at(13, 1, 3));
            helper.assertValueEqual(Math.max(Math.abs(away.getX()), Math.abs(away.getZ())), 2, "blocks to the fire on the ground");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void otherwiseTheyDoNotCare(GameTestHelper helper) {
        for (int i = 0; i < 6; i++) {
            try (EventSession session = square(helper, i == 0 ? FIRE.setValue(CampfireBlock.LIT, false) : FIRE)) {
                Villager villager = villager(session, 4, 4);
                switch (i) {
                    case 1 -> TestClimate.fix(5f);
                    case 2 -> KernCalendar.setDayTime(session.level, 7_000);
                    case 3 -> session.override(WetterConfig.VILLAGERS, false);
                    case 4 -> villager.setBaby(true);
                    case 5 -> session.install(session.event(WeatherEvent.BLIZZARD, 1, 4_000));
                    default -> {}
                }
                for (int j = 0; j < A_WHILE / 2; j++) {
                    tick(session, 1, villager);
                    helper.assertFalse(gathers(villager), "it goes to the fire in case " + i);
                }
            }
        }
        helper.succeed();
    }
}
