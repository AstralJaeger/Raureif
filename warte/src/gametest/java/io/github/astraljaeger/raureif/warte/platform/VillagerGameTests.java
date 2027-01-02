package io.github.astraljaeger.raureif.warte.platform;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What real villagers do when a real bell rings once, and what the station does for those who never come out again. */
@GameTestHolder(WarteMod.ID)
@PrefixGameTestTemplate(false)
public final class VillagerGameTests {
    private static final String TEMPLATE = "empty";

    private VillagerGameTests() {}

    /** A room of glass in the air with a bell in a corner. */
    private record Room(GameTestHelper helper, ServerLevel level, BlockPos middle) {
        static Room build(GameTestHelper helper) {
            TestChunks.loadAround(helper, 1); // or nobody moves
            BlockPos origin = helper.absolutePos(BlockPos.ZERO);
            Room room = new Room(
                    helper, helper.getLevel(), new ChunkPos(origin).getMiddleBlockPosition(origin.getY() + 20));
            room.fill(-7, -1, 7, 4, Blocks.GLASS);
            room.fill(-6, 0, 6, 3, Blocks.AIR);
            room.fill(-7, -1, 7, -1, Blocks.STONE); // villagers do not flee over glass
            room.set(5, 0, 5, Blocks.BELL.defaultBlockState());
            return room;
        }

        private void fill(int from, int bottom, int to, int top, Block block) {
            BlockPos.betweenClosed(middle.offset(from, bottom, from), middle.offset(to, top, to))
                    .forEach(pos -> level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        }

        void set(int x, int y, int z, BlockState state) {
            level.setBlock(middle.offset(x, y, z), state, Block.UPDATE_ALL);
        }

        void bed(int x, int z) {
            BlockState foot = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
            set(x, 0, z, foot);
            set(x, 0, z - 1, foot.setValue(BedBlock.PART, BedPart.HEAD));
        }

        /** As a station does it: the signal goes on, and stays on. */
        void ring() {
            set(5, 0, 6, Blocks.REDSTONE_BLOCK.defaultBlockState());
        }

        <T extends Mob> T add(EntityType<T> type, int x, int z) {
            T mob = type.create(level);
            mob.moveTo(middle.offset(x, 0, z).getBottomCenter());
            level.addFreshEntity(mob);
            return mob;
        }

        void clear(Mob... mobs) {
            for (Mob mob : mobs) {
                mob.discard();
            }
            fill(-7, -1, 7, 4, Blocks.AIR);
        }
    }

    private static boolean isHiding(Villager villager) {
        return villager.getBrain().isActive(Activity.HIDE);
    }

    private static boolean remembersBell(Villager villager) {
        return villager.getBrain().hasMemoryValue(MemoryModuleType.HEARD_BELL_TIME);
    }

    @GameTest(template = TEMPLATE, batch = "warte_bed", timeoutTicks = 1_000)
    public static void aVillagerWithABedHidesForAMoment(GameTestHelper helper) {
        Room room = Room.build(helper);
        room.bed(-4, -4);
        Villager villager = room.add(EntityType.VILLAGER, 2, 2);
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    helper.assertFalse(isHiding(villager), "before the bell");
                    room.ring();
                })
                .thenExecuteAfter(5, () -> helper.assertTrue(isHiding(villager), "right after the bell"))
                .thenExecuteAfter(320, () -> {
                    helper.assertFalse(isHiding(villager), "16 seconds after the bell, which is still powered");
                    helper.assertFalse(remembersBell(villager), "it has forgotten the bell");
                    room.clear(villager);
                })
                .thenSucceed();
    }

    /** Nothing ends its hiding, because only somebody at a hiding place forgets the bell. */
    @GameTest(template = TEMPLATE, batch = "warte_no_bed", timeoutTicks = 2_000)
    public static void aVillagerWithoutABedIsStuck(GameTestHelper helper) {
        Room room = Room.build(helper);
        Villager villager = room.add(EntityType.VILLAGER, 2, 2);
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    helper.assertFalse(isHiding(villager), "before the bell");
                    room.ring();
                })
                .thenExecuteAfter(5, () -> helper.assertTrue(isHiding(villager), "right after the bell"))
                .thenExecuteAfter(1_200, () -> {
                    helper.assertTrue(isHiding(villager), "a minute after the bell, it still hides");
                    helper.assertTrue(remembersBell(villager), "a minute after the bell, it remembers it");
                    room.bed(-4, -4);
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertFalse(isHiding(villager), "a bed frees it");
                    room.clear(villager);
                })
                .thenSucceed();
    }

    /** The same villager and the same bell, but with a station. Its chunk is loaded again meanwhile, while that of the villager stays. */
    @GameTest(template = TEMPLATE, batch = "warte_all_clear", skyAccess = true, timeoutTicks = 2_000)
    public static void theStationFreesThoseWithoutABed(GameTestHelper helper) {
        Room room = Room.build(helper);
        TestWeather.fix(List.of());
        room.set(5, 4, 6, Blocks.AIR.defaultBlockState()); // it needs the open sky
        room.set(5, 0, 6, WarteMod.STATION.get().defaultBlockState());
        BlockPos station = room.middle.offset(5, 0, 6);
        Villager villager = room.add(EntityType.VILLAGER, 2, 2);
        helper.startSequence()
                .thenExecuteAfter(20, () -> {
                    helper.assertFalse(isHiding(villager), "before the bell");
                    TestWeather.fix(List.of(TestWeather.storm(room.level, 0, true, true)));
                    ((StationBlockEntity) room.level.getBlockEntity(station)).look(room.level);
                })
                .thenExecuteAfter(200, () -> {
                    StuckVillagers.free(room.level, station);
                    helper.assertTrue(remembersBell(villager), "nobody is disturbed while they may still hide");
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(isHiding(villager), "10 seconds after the bell");
                    StationGameTests.reload(room.level, station);
                })
                .thenExecuteAfter(400, () -> {
                    helper.assertValueEqual(
                            room.level.getBlockState(station).getValue(StationBlock.SIGN), Sign.DANGER, "the signal stays on");
                    helper.assertFalse(isHiding(villager), "30 seconds after the bell");
                    helper.assertFalse(remembersBell(villager), "it has forgotten the bell");
                    TestWeather.reset();
                    room.clear(villager);
                })
                .thenSucceed();
    }

    /** Both see the same zombie. Only the one that has not heard the bell walks away from it. */
    @GameTest(template = TEMPLATE, batch = "warte_zombie", timeoutTicks = 2_000)
    public static void aVillagerThatIsStuckDoesNotFlee(GameTestHelper helper) {
        Room room = Room.build(helper);
        Villager villager = room.add(EntityType.VILLAGER, 2, 2);
        double[] before = new double[1];
        var zombie = EntityType.ZOMBIE.create(room.level);
        zombie.setNoAi(true);
        helper.startSequence()
                .thenExecuteAfter(20, room::ring)
                .thenExecuteAfter(400, () -> {
                    zombie.moveTo(villager.position().add(villager.getX() > room.middle.getX() ? 3 : -3, 0, 0));
                    room.level.addFreshEntity(zombie);
                    before[0] = villager.distanceTo(zombie);
                })
                .thenExecuteAfter(100, () -> {
                    helper.assertTrue(villager.getBrain().hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE), "it sees the zombie");
                    helper.assertTrue(villager.distanceTo(zombie) < before[0] + 1, "it stays: " + villager.distanceTo(zombie));
                    villager.getBrain().eraseMemory(MemoryModuleType.HEARD_BELL_TIME);
                })
                .thenExecuteAfter(100, () -> {
                    helper.assertTrue(villager.distanceTo(zombie) > before[0] + 1, "it flees: " + villager.distanceTo(zombie) + ", hides: " + isHiding(villager));
                    room.clear(villager, zombie);
                })
                .thenSucceed();
    }
}
