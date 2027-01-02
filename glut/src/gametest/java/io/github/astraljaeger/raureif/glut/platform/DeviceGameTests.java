package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.glut.domain.Fuel;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.DeviceState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Clearable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What the devices do: burn, warm, cool, and obey their thermostat. */
@GameTestHolder(GlutMod.ID)
@PrefixGameTestTemplate(false)
public final class DeviceGameTests {
    private static final String TEMPLATE = "empty";

    /** Between two looks of a device. */
    private static final int PAUSE = 200;

    /** Longer than it takes to find a room, and then to look at it. */
    private static final int A_MOMENT = PAUSE + 30;

    private DeviceGameTests() {}

    private static void assertClimate(DeviceSession session, BlockPos at, boolean warm, boolean cold, String what) {
        session.helper.assertValueEqual(ClimateApi.get().isWarmed(session.level, at), warm, "warmed, " + what);
        session.helper.assertValueEqual(ClimateApi.get().isCooled(session.level, at), cold, "cooled, " + what);
    }

    private static int left(DeviceSession session, BlockPos at) {
        return session.device(at)
                .saveWithoutMetadata(session.level.registryAccess())
                .getInt("left");
    }

    private static boolean isLit(DeviceSession session, BlockPos at) {
        return session.state(at).getValue(DeviceBlock.LIT);
    }

    /** From the first coal to an empty oven, in a house and without a roof. */
    @GameTest(template = TEMPLATE, batch = "heater", skyAccess = true, timeoutTicks = 2_400)
    public static void aHeaterWarmsARoom(GameTestHelper helper) {
        DeviceSession session = new DeviceSession(helper);
        BlockPos pos = session.pos;
        session.house(4, 4, 4, Blocks.STONE);
        session.place(GlutMod.HEATER_ITEM.get(), pos, Direction.NORTH);
        TestClimate.fix(-10f);
        int[] before = {0};
        helper.startSequence()
                .thenExecuteAfter(A_MOMENT, () -> {
                    helper.assertValueEqual(session.device(pos).device().state(), DeviceState.EMPTY, "without fuel");
                    assertClimate(session, pos.east(3), false, false, "without fuel");
                    session.click(pos.above(), new ItemStack(Items.COAL, 2)); // the chimney will do
                })
                .thenExecuteAfter(A_MOMENT, () -> {
                    helper.assertTrue(isLit(session, pos) && isLit(session, pos.above()), "both blocks look as if they burn");
                    helper.assertValueEqual(session.state(pos).getLightEmission(session.level, pos), 13, "light");
                    helper.assertValueEqual(session.device(pos).fuel.getStackInSlot(0).getCount(), 1, "one coal burns, one is left");
                    assertClimate(session, pos.offset(4, 2, 4), true, false, "in the corner");
                    assertClimate(session, pos.east(6), false, false, "behind the wall");
                    before[0] = left(session, pos);
                })
                .thenExecuteAfter(PAUSE, () -> {
                    helper.assertValueEqual(before[0] - left(session, pos), PAUSE, "fuel for 10 seconds");
                    session.level.setBlockAndUpdate(pos.offset(2, 3, 2), Blocks.AIR.defaultBlockState());
                })
                .thenExecuteAfter(A_MOMENT, () -> {
                    assertClimate(session, pos.east(6), true, false, "through the open roof, it goes by distance");
                    before[0] = left(session, pos);
                })
                .thenExecuteAfter(PAUSE, () -> {
                    helper.assertValueEqual(before[0] - left(session, pos), 3 * PAUSE, "three times as much without a roof");
                    TestClimate.fix(20f);
                })
                .thenExecuteAfter(PAUSE + 1, () -> {
                    helper.assertFalse(isLit(session, pos) || isLit(session, pos.above()), "nobody needs it now");
                    assertClimate(session, pos.east(3), true, false, "but it still counts");
                    before[0] = left(session, pos);
                })
                .thenExecuteAfter(PAUSE, () -> {
                    helper.assertValueEqual(left(session, pos), before[0], "fuel in mild weather");
                    TestClimate.fix(-10f);
                    session.set(pos.above().north(), Blocks.REDSTONE_BLOCK);
                })
                .thenExecuteAfter(2, () -> {
                    helper.assertValueEqual(session.device(pos).device().state(), DeviceState.OFF, "redstone at the chimney");
                    session.close();
                })
                .thenSucceed();
    }

    /** In the wall between a house and the heat outdoors. */
    @GameTest(template = TEMPLATE, batch = "cooler", skyAccess = true, timeoutTicks = 2_400)
    public static void aCoolerHasAColdAndAHotSide(GameTestHelper helper) {
        DeviceSession session = new DeviceSession(helper);
        BlockPos pos = session.pos;
        session.house(3, 3, 3, Blocks.GLASS);
        BlockPos hole = pos.west(4);
        session.set(hole, Blocks.AIR);
        session.place(GlutMod.COOLER_ITEM.get(), hole, Direction.WEST);
        BlockPos main = hole.west();
        session.click(hole, new ItemStack(Items.OAK_PLANKS, 9));
        TestClimate.fix(48f);
        helper.startSequence()
                .thenExecuteAfter(A_MOMENT, () -> {
                    helper.assertTrue(isLit(session, main) && isLit(session, hole), "both blocks");
                    helper.assertTrue(ClimateApi.get().room(session.level, main).isCovered(), "its room is the house");
                    assertClimate(session, pos.offset(3, 2, 1), false, true, "inside");
                    assertClimate(session, main.west(2), true, false, "behind it, outdoors");
                    assertClimate(session, pos.east(5), false, false, "on the other side of the house");
                    TestClimate.fix(20f);
                })
                .thenExecuteAfter(PAUSE + 1, () -> {
                    assertClimate(session, pos, false, true, "inside in mild weather");
                    assertClimate(session, main.west(2), false, false, "no heat for nothing");
                    session.close();
                })
                .thenSucceed();
    }

    /** A clock must not run it for nothing, and a new one without fuel already knows its room. */
    @GameTest(template = TEMPLATE, batch = "redstone", skyAccess = true, timeoutTicks = 2_400)
    public static void redstoneGivesNoFreeHeat(GameTestHelper helper) {
        DeviceSession session = new DeviceSession(helper);
        BlockPos pos = session.pos;
        session.house(3, 3, 3, Blocks.STONE);
        session.place(GlutMod.HEATER_ITEM.get(), pos, Direction.NORTH);
        TestClimate.fix(-10f);
        int[] before = {0};
        long[] start = {0};
        helper.startSequence()
                .thenExecuteAfter(30, () -> {
                    helper.assertValueEqual(session.device(pos).device().state(), DeviceState.EMPTY, "without fuel");
                    helper.assertTrue(ClimateApi.get().room(session.level, pos).isCovered(), "its room is known without fuel");
                    session.click(pos, new ItemStack(Items.COAL_BLOCK, 1));
                })
                .thenExecuteAfter(2 * PAUSE, () -> {
                    session.set(pos.north(), Blocks.REDSTONE_BLOCK);
                    session.level.updateNeighborsAt(pos.north(), Blocks.REDSTONE_BLOCK);
                })
                .thenExecuteAfter(2, () -> {
                    before[0] = left(session, pos);
                    start[0] = session.level.getGameTime();
                    helper.onEachTick(() -> {
                        long time = session.level.getGameTime() - start[0];
                        if (start[0] > 0 && time <= 400 && time % 50 < 2) {
                            session.level.setBlockAndUpdate(
                                    pos.north(), (time % 50 == 0 ? Blocks.AIR : Blocks.REDSTONE_BLOCK).defaultBlockState());
                            if (time % 50 == 1) {
                                session.level.setBlockAndUpdate(pos.north(), Blocks.AIR.defaultBlockState());
                            }
                        }
                    });
                })
                .thenExecuteAfter(720, () -> {
                    int used = before[0] - left(session, pos);
                    helper.assertTrue(used >= 450, "fuel for more than 22 seconds: " + used);
                    start[0] = 0;
                    session.close();
                })
                .thenSucceed();
    }

    /** Before its first tick, so that nothing freezes when a chunk is loaded. And commands that move it do not double the fuel. */
    @GameTest(template = TEMPLATE, batch = "loading", skyAccess = true, timeoutTicks = 400)
    public static void aLoadedDeviceGoesOnAtOnce(GameTestHelper helper) {
        DeviceSession session = new DeviceSession(helper);
        BlockPos pos = session.pos;
        session.place(GlutMod.HEATER_ITEM.get(), pos, Direction.NORTH);
        TestClimate.fix(-10f);
        session.click(pos, new ItemStack(Items.COAL, 8));
        helper.startSequence()
                .thenExecuteAfter(3, () -> {
                    CompoundTag saved = session.device(pos).saveWithFullMetadata(session.level.registryAccess());
                    session.device(pos).setRemoved();
                    assertClimate(session, pos.east(5), false, false, "without the block entity");
                    DeviceBlockEntity loaded = DeviceBlockEntity.heater(pos, session.state(pos));
                    loaded.loadWithComponents(saved, session.level.registryAccess());
                    loaded.setLevel(session.level);
                    loaded.onLoad();
                    assertClimate(session, pos.east(5), true, false, "as soon as it is loaded");
                    loaded.setRemoved();
                    session.device(pos).clearRemoved();
                    Clearable.tryClear(session.device(pos));
                    session.set(pos, Blocks.AIR);
                    helper.assertValueEqual(session.drops(Items.COAL), 0, "fuel that /clone has moved");
                    session.close();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "greenhouse", skyAccess = true, timeoutTicks = 2_400)
    public static void heatReachesFurtherBelowGreenhouseGlass(GameTestHelper helper) {
        DeviceSession session = new DeviceSession(helper);
        BlockPos pos = session.pos;
        session.house(1, 17, 1, GlutMod.GREENHOUSE_GLASS.get());
        session.place(GlutMod.HEATER_ITEM.get(), pos, Direction.NORTH);
        session.click(pos, new ItemStack(Items.STICK, 64));
        TestClimate.fix(-20f);
        helper.startSequence()
                .thenExecuteAfter(A_MOMENT, () -> {
                    helper.assertTrue(ClimateApi.get().hasGreenhouseRoof(session.level, pos.east(3)), "the tag");
                    assertClimate(session, pos.east(16), true, false, "16 blocks");
                    assertClimate(session, pos.east(17), false, false, "17 blocks");
                    session.level.setBlockAndUpdate(pos.above(3), Blocks.GLASS.defaultBlockState());
                })
                .thenExecuteAfter(PAUSE + 1, () -> {
                    assertClimate(session, pos.east(10), true, false, "10 blocks below other glass");
                    assertClimate(session, pos.east(11), false, false, "11 blocks below other glass");
                    session.close();
                })
                .thenSucceed();
    }

    /** Four clicks, seen on both blocks. While sneaking, nothing changes. */
    @GameTest(template = TEMPLATE, batch = "thermostat")
    public static void aClickSetsTheThermostat(GameTestHelper helper) {
        try (DeviceSession session = new DeviceSession(helper)) {
            BlockPos pos = session.pos;
            session.place(GlutMod.HEATER_ITEM.get(), pos, Direction.NORTH);
            float[] targets = {10, 15, 0, 5, 10};
            int[] steps = {3, 4, 1, 2, 3};
            for (int i = 0; i < targets.length; i++) {
                helper.assertValueEqual(session.device(pos).device().thermostat().target(), targets[i], "after clicks: " + i);
                for (BlockPos each : new BlockPos[] {pos, pos.above()}) {
                    helper.assertValueEqual(session.state(each).getValue(DeviceBlock.THERMOSTAT), steps[i], "look after clicks: " + i);
                }
                session.player.setShiftKeyDown(true);
                session.click(pos, ItemStack.EMPTY);
                helper.assertValueEqual(session.device(pos).device().thermostat().target(), targets[i], "only looked at");
                session.player.setShiftKeyDown(false);
                session.click(i % 2 == 0 ? pos : pos.above(), ItemStack.EMPTY);
            }
            session.click(pos, new ItemStack(Items.CHARCOAL, 3));
            CompoundTag saved = session.device(pos).saveWithFullMetadata(session.level.registryAccess());
            DeviceBlockEntity loaded = DeviceBlockEntity.heater(pos, session.state(pos));
            loaded.loadWithComponents(saved, session.level.registryAccess());
            helper.assertValueEqual(loaded.device().thermostat().target(), 15f, "target after loading");
            helper.assertValueEqual(loaded.fuel.getStackInSlot(0).getCount(), 3, "fuel after loading");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "fuel")
    public static void fuelComesFromHandsAndHoppers(GameTestHelper helper) {
        try (DeviceSession session = new DeviceSession(helper)) {
            BlockPos pos = session.pos;
            session.place(GlutMod.HEATER_ITEM.get(), pos, Direction.NORTH);
            DeviceBlockEntity device = session.device(pos);
            session.click(pos, new ItemStack(Items.COAL, 60));
            session.click(pos, new ItemStack(Items.COAL, 10));
            helper.assertValueEqual(session.player.getMainHandItem().getCount(), 6, "what does not fit stays in the hand");
            helper.assertValueEqual(device.signal(), 15, "comparator, full");
            session.click(pos, new ItemStack(Items.OAK_LOG, 10));
            helper.assertValueEqual(session.player.getMainHandItem().getCount(), 10, "only one kind at a time");

            device.fuel.setStackInSlot(0, ItemStack.EMPTY);
            helper.assertValueEqual(device.signal(), 0, "comparator, empty");
            session.set(pos.above(2), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
            HopperBlockEntity hopper = (HopperBlockEntity) session.level.getBlockEntity(pos.above(2));
            hopper.setItem(0, new ItemStack(Items.DIRT));
            hopper.setItem(1, new ItemStack(Items.COAL, 2));
            for (int i = 0; i < 3; i++) {
                hopper.setCooldown(0);
                HopperBlockEntity.pushItemsTick(session.level, pos.above(2), session.state(pos.above(2)), hopper);
            }
            helper.assertValueEqual(device.fuel.getStackInSlot(0).getCount(), 2, "coal through a hopper above the chimney");
            helper.assertValueEqual(hopper.getItem(0).getCount(), 1, "dirt does not burn");
            var below = session.level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.DOWN);
            helper.assertTrue(below.extractItem(0, 1, false).isEmpty(), "nothing takes the fuel out again");

            device.fuel.setStackInSlot(0, ItemStack.EMPTY);
            session.click(pos, new ItemStack(Items.LAVA_BUCKET));
            int lava = Fuel.ticks(20_000);
            helper.assertTrue(device.has(lava) && !device.has(lava + 1), "a bucket of lava");
            device.use(20);
            helper.assertTrue(device.fuel.getStackInSlot(0).is(Items.BUCKET), "an empty bucket");
            helper.assertTrue(device.has(lava - 20) && !device.has(lava), "it is no fuel");
            session.click(pos, new ItemStack(Items.COAL, 3));
            helper.assertValueEqual(device.fuel.getStackInSlot(0).getCount(), 3, "coal takes the place of the bucket");
            helper.assertTrue(session.player.getInventory().contains(new ItemStack(Items.BUCKET)), "the player gets the bucket");
            session.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            device.fuel.setStackInSlot(0, new ItemStack(Items.BUCKET));
            helper.assertTrue(below.extractItem(0, 1, false).is(Items.BUCKET), "a hopper takes the bucket out");
        }
        helper.succeed();
    }
}
