package io.github.astraljaeger.raureif.strom.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.strom.domain.Energy;
import io.github.astraljaeger.raureif.strom.domain.Verdict;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What the devices draw, and what that does to a room. */
@GameTestHolder(StromMod.ID)
@PrefixGameTestTemplate(false)
public final class ElectricGameTests {
    private static final String TEMPLATE = "empty";

    /** Between two looks of a device. */
    private static final int PAUSE = 200;

    /** Longer than it takes to find a room, and then to look at it. */
    private static final int A_MOMENT = PAUSE + 30;

    private ElectricGameTests() {}

    private static int drawn(ElectricBlockEntity device) {
        return Energy.perTick(device.device().drawn());
    }

    private static Verdict verdict(ElectricBlockEntity device) {
        return new Reading(device).verdict();
    }

    private static void assertNear(GameTestHelper helper, double actual, double expected, double slack, String what) {
        helper.assertTrue(Math.abs(actual - expected) <= slack, what + ": " + actual + " instead of " + expected);
    }

    /** 7 x 7 x 4 blocks, as cold as the snowy plains: 243 W per degree, and 30 degrees are missing. */
    @GameTest(template = TEMPLATE, batch = "strom_heater", skyAccess = true, timeoutTicks = 3_000)
    public static void aHeaterDrawsWhatItsRoomNeeds(GameTestHelper helper) {
        ElectricSession session = new ElectricSession(helper);
        BlockPos pos = session.pos;
        session.house(3, 4);
        ElectricBlockEntity heater = session.place(StromMod.HEATER.get(), pos, Direction.NORTH);
        TestClimate.fix(-20f);
        ClimateApi climate = ClimateApi.get();
        BlockPos corner = pos.offset(3, 3, -3);
        int[] before = {0};
        helper.startSequence()
                .thenExecuteAfter(A_MOMENT, () -> {
                    helper.assertValueEqual(verdict(heater), Verdict.NO_POWER, "without energy");
                    helper.assertFalse(climate.isWarmed(session.level, corner), "warm without energy");
                    session.fill(pos, 1_000_000);
                })
                .thenExecuteAfter(2, () -> session.fill(pos, 1_000_000))
                .thenExecuteAfter(2, () -> {
                    for (int i = 0; i < 50; i++) {
                        session.fill(pos, 1_000_000);
                    }
                    heater.device().lookNow();
                    assertNear(helper, drawn(heater), 37, 1, "FE per tick at -20 degrees");
                    helper.assertValueEqual(verdict(heater), Verdict.ENOUGH, "a full store");
                    helper.assertTrue(session.level.getBlockState(pos).getValue(ElectricBlock.LIT), "it glows");
                    assertNear(helper, climate.warmth(session.level, corner), 10, 0.05, "degrees in the corner");
                    helper.assertTrue(climate.isWarmed(session.level, corner), "warm enough for crops");
                    before[0] = heater.energy.getEnergyStored();
                })
                .thenExecuteAfter(PAUSE, () -> {
                    heater.device().lookNow();
                    assertNear(helper, before[0] - heater.energy.getEnergyStored(), PAUSE * 37.1, 100, "FE in 10 seconds");
                    TestClimate.fix(0f);
                    heater.device().lookNow();
                    assertNear(helper, drawn(heater), 13, 1, "a third of it at 0 degrees");
                    TestClimate.fix(15f);
                    heater.device().lookNow();
                    helper.assertValueEqual(drawn(heater), 0, "in mild weather");
                    helper.assertValueEqual(verdict(heater), Verdict.NOT_NEEDED, "in mild weather");
                    helper.assertTrue(climate.isWarmed(session.level, corner), "and crops still grow");
                    TestClimate.fix(-20f);
                    session.level.setBlockAndUpdate(pos.offset(1, 4, 1), Blocks.AIR.defaultBlockState());
                })
                .thenExecuteAfter(A_MOMENT, () -> {
                    heater.energy.set(40_000);
                    heater.device().lookNow();
                    helper.assertValueEqual(drawn(heater), 100, "all that it can through an open roof");
                    helper.assertValueEqual(verdict(heater), Verdict.TOO_OPEN, "an open roof");
                    helper.assertFalse(climate.isWarmed(session.level, corner), "not warm enough for crops");
                    helper.assertTrue(climate.warmth(session.level, corner) > -20, "but a little warmer");
                    session.set(pos.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                    heater.device().lookNow();
                    helper.assertValueEqual(verdict(heater), Verdict.OFF, "redstone");
                    helper.assertValueEqual(drawn(heater), 0, "switched off");
                    session.close();
                })
                .thenSucceed();
    }

    /** As much energy as the smallest generators give. It warms less, and not for a moment and then not at all. */
    @GameTest(template = TEMPLATE, batch = "strom_weak", skyAccess = true, timeoutTicks = 3_000)
    public static void aWeakGeneratorWarmsALittle(GameTestHelper helper) {
        ElectricSession session = new ElectricSession(helper);
        BlockPos pos = session.pos;
        session.house(3, 4);
        ElectricBlockEntity heater = session.place(StromMod.HEATER.get(), pos, Direction.NORTH);
        TestClimate.fix(-20f);
        boolean[] over = {false};
        helper.onEachTick(() -> {
            if (!over[0]) {
                session.fill(pos, 20);
            }
        });
        helper.startSequence()
                .thenIdle(6 * PAUSE)
                .thenExecute(() -> {
                    assertNear(helper, drawn(heater), 20, 2, "FE per tick");
                    helper.assertValueEqual(verdict(heater), Verdict.TOO_LITTLE_POWER, "20 of 37 FE");
                    assertNear(helper, ClimateApi.get().warmth(session.level, pos.east(3)), -3.5, 2, "degrees");
                    helper.assertFalse(ClimateApi.get().isWarmed(session.level, pos.east(3)), "not enough for crops");
                    over[0] = true;
                    session.close();
                })
                .thenSucceed();
    }

    /** A hall that is too much for one. The third one has nothing to do, and the room is as warm as it should be. */
    @GameTest(template = TEMPLATE, batch = "strom_hall", skyAccess = true, timeoutTicks = 4_000)
    public static void severalHeatersWarmAHall(GameTestHelper helper) {
        ElectricSession session = new ElectricSession(helper);
        BlockPos pos = session.pos;
        session.house(9, 5);
        TestClimate.fix(-15f);
        BlockPos[] places = {pos, pos.east(4), pos.west(4)};
        for (BlockPos place : places) {
            session.place(StromMod.HEATER.get(), place, Direction.NORTH);
        }
        BlockPos[] empty = {null};
        boolean[] over = {false};
        helper.onEachTick(() -> {
            for (BlockPos place : places) {
                if (!over[0] && !place.equals(empty[0])) {
                    session.fill(place, 200);
                }
            }
        });
        helper.startSequence()
                .thenIdle(3 * A_MOMENT)
                .thenExecute(() -> {
                    int sum = 0;
                    for (BlockPos place : places) {
                        ElectricBlockEntity heater = session.device(place);
                        sum += drawn(heater);
                        assertNear(helper, heater.device().reached(), 10, 0.1, "degrees, says the one at " + place.subtract(pos));
                        helper.assertTrue(
                                verdict(heater) == (drawn(heater) == 0 ? Verdict.OTHERS : Verdict.ENOUGH), "enough: " + verdict(heater));
                    }
                    // The heaters stand in it, and their sides count like walls.
                    double needed = (1_102 + 3 * 4 + 1_802 * 0.17) * 25 / Energy.WATTS;
                    assertNear(helper, sum, needed, 3, "FE per tick together");
                    helper.assertTrue(needed > 100, "the test needs a hall that is too much for one");
                    for (BlockPos place : places) {
                        if (drawn(session.device(place)) > 0) {
                            empty[0] = place;
                            session.device(place).energy.set(0);
                            session.device(place).device().lookNow();
                            break;
                        }
                    }
                })
                .thenIdle(2 * A_MOMENT)
                .thenExecute(() -> {
                    helper.assertTrue(ClimateApi.get().isWarmed(session.level, pos.offset(4, 2, 4)), "the others take over");
                    over[0] = true;
                    session.close();
                })
                .thenSucceed();
    }

    /** It does not wait for its next turn, and it does not forget what the last seconds have cost. */
    @GameTest(template = TEMPLATE, batch = "strom_cable", skyAccess = true, timeoutTicks = 3_000)
    public static void aNewCableWarmsSoon(GameTestHelper helper) {
        ElectricSession session = new ElectricSession(helper);
        BlockPos pos = session.pos;
        session.house(3, 4);
        ElectricBlockEntity heater = session.place(StromMod.HEATER.get(), pos, Direction.NORTH);
        TestClimate.fix(-2f);
        boolean[] over = {false};
        int[] before = {0};
        helper.startSequence()
                .thenExecuteAfter(A_MOMENT, () -> {
                    helper.assertValueEqual(verdict(heater), Verdict.NO_POWER, "no cable");
                    helper.onEachTick(() -> {
                        if (!over[0]) {
                            session.fill(pos, 100);
                        }
                    });
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertValueEqual(verdict(heater), Verdict.ENOUGH, "3 seconds later");
                    helper.assertTrue(ClimateApi.get().isWarmed(session.level, pos.east(3)), "warm 3 seconds later");
                    over[0] = true;
                    heater.device().lookNow();
                    before[0] = heater.energy.getEnergyStored();
                })
                .thenExecuteAfter(100, () -> {
                    int drawn = drawn(heater);
                    int saved = heater.saveWithoutMetadata(session.level.registryAccess()).getInt("energy");
                    assertNear(helper, before[0] - saved, 100.0 * drawn, 110, "FE that are gone when the chunk is saved");
                    session.close();
                })
                .thenSucceed();
    }

    /** Each of them alone is too weak. When the room is measured again, they still know of each other. */
    @GameTest(template = TEMPLATE, batch = "strom_again", skyAccess = true, timeoutTicks = 3_000)
    public static void theySeeEachOtherAfterAChange(GameTestHelper helper) {
        ElectricSession session = new ElectricSession(helper);
        BlockPos pos = session.pos;
        session.house(9, 5);
        TestClimate.fix(-15f);
        BlockPos[] places = {pos.east(4), pos.west(4)};
        for (BlockPos place : places) {
            session.place(StromMod.HEATER.get(), place, Direction.NORTH).energy.set(40_000);
        }
        helper.startSequence()
                .thenExecuteAfter(40, () -> {
                    for (BlockPos place : places) {
                        session.device(place).energy.set(40_000);
                        session.device(place).device().lookNow();
                    }
                    helper.assertTrue(ClimateApi.get().isWarmed(session.level, pos), "both together");
                    session.set(pos.above(5), Blocks.GLASS.defaultBlockState());
                    session.level.setBlockAndUpdate(pos.above(4), Blocks.STONE.defaultBlockState());
                    session.set(pos.above(4), Blocks.STONE.defaultBlockState());
                })
                .thenExecuteAfter(60, () -> {
                    for (BlockPos each : new BlockPos[] {pos, pos.east(9), pos.west(9)}) {
                        helper.assertTrue(ClimateApi.get().isWarmed(session.level, each), "still both together, at " + each.subtract(pos));
                    }
                    session.device(places[0]).energy.set(0);
                    session.device(places[0]).device().lookNow();
                    helper.assertFalse(ClimateApi.get().isWarmed(session.level, pos.west(9)), "one alone, at once for everybody");
                    session.close();
                })
                .thenSucceed();
    }

    /** Otherwise, people would leave a hole in the roof. 31 x 31 x 8 blocks, with a hole right above the heater. */
    @GameTest(template = TEMPLATE, batch = "strom_roof", skyAccess = true, timeoutTicks = 3_000)
    public static void closingARoofMakesItCheaper(GameTestHelper helper) {
        ElectricSession session = new ElectricSession(helper);
        BlockPos pos = session.pos;
        session.house(15, 8);
        BlockPos hole = pos.above(8);
        session.set(hole, Blocks.AIR.defaultBlockState());
        ElectricBlockEntity heater = session.place(StromMod.HEATER.get(), pos, Direction.NORTH);
        TestClimate.fix(4f);
        int[] open = {0};
        helper.startSequence()
                .thenExecuteAfter(60, () -> {
                    helper.assertFalse(ClimateApi.get().room(session.level, pos).isCovered(), "a hole");
                    open[0] = heater.device().needed();
                    session.level.setBlockAndUpdate(hole, Blocks.STONE.defaultBlockState());
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(ClimateApi.get().room(session.level, pos).isCovered(), "closed");
                    assertNear(helper, open[0] / (double) heater.device().needed(), 3, 0.05, "times as much with the hole");
                    session.close();
                })
                .thenSucceed();
    }

    /** What warms nobody must not cost anything, and it says why. */
    @GameTest(template = TEMPLATE, batch = "strom_left_out", skyAccess = true, timeoutTicks = 1_000)
    public static void aModThatIsLeftOutDrawsNothing(GameTestHelper helper) {
        ElectricSession session = new ElectricSession(helper);
        BlockPos pos = session.pos;
        session.house(3, 4);
        ElectricBlockEntity heater = session.place(StromMod.HEATER.get(), pos, Direction.NORTH);
        heater.energy.set(40_000);
        TestClimate.fix(-20f);
        ModConfig config = ModConfigs.getFileMap().get("raureif_kern-server.toml");
        ModConfigSpec.ConfigValue<List<? extends String>> ignored =
                ((ModConfigSpec) config.getSpec()).getValues().get("heat.ignoredMods");
        int[] before = {0};
        helper.startSequence()
                .thenExecuteAfter(40, () -> {
                    helper.assertValueEqual(verdict(heater), Verdict.ENOUGH, "as usual");
                    ignored.set(List.of(StromMod.ID));
                    heater.device().lookNow();
                    helper.assertValueEqual(verdict(heater), Verdict.DISABLED, "left out");
                    helper.assertValueEqual(drawn(heater), 0, "FE per tick");
                    helper.assertFalse(session.level.getBlockState(pos).getValue(ElectricBlock.LIT), "it does not glow");
                    before[0] = heater.energy.getEnergyStored();
                })
                .thenExecuteAfter(PAUSE + 1, () -> {
                    helper.assertValueEqual(heater.energy.getEnergyStored(), before[0], "energy after 10 seconds");
                    ignored.set(List.of());
                    heater.device().lookNow();
                    helper.assertValueEqual(verdict(heater), Verdict.ENOUGH, "as before");
                    session.close();
                })
                .thenSucceed();
    }

    /** In the wall of a house in the desert. */
    @GameTest(template = TEMPLATE, batch = "strom_cooling", skyAccess = true, timeoutTicks = 3_000)
    public static void anAirConditionerCoolsItsFront(GameTestHelper helper) {
        ElectricSession session = new ElectricSession(helper);
        BlockPos pos = session.pos;
        session.house(3, 4);
        BlockPos wall = pos.north(4);
        ElectricBlockEntity device = session.place(StromMod.AIR_CONDITIONER.get(), wall, Direction.SOUTH);
        device.energy.set(10_000);
        TestClimate.fix(48f);
        ClimateApi climate = ClimateApi.get();
        helper.startSequence()
                .thenExecuteAfter(A_MOMENT, () -> {
                    assertNear(helper, drawn(device), 243 * 23 / 3.0 / Energy.WATTS, 1, "FE per tick at 48 degrees");
                    helper.assertValueEqual(verdict(device), Verdict.ENOUGH, "a small house");
                    assertNear(helper, climate.coolness(session.level, pos.offset(3, 3, 3)), 25, 0.1, "degrees in the corner");
                    helper.assertTrue(climate.isCooled(session.level, pos), "inside");
                    helper.assertTrue(climate.isWarmed(session.level, wall.north(2)), "behind it");
                    helper.assertFalse(climate.isCooled(session.level, wall.north(2)), "behind it, no cold");
                    session.level.setBlockAndUpdate(
                            wall, session.level.getBlockState(wall).setValue(ElectricBlock.FACING, Direction.NORTH));
                    helper.assertFalse(climate.isCooled(session.level, pos), "turned around with a wrench");
                    session.level.setBlockAndUpdate(
                            wall, session.level.getBlockState(wall).setValue(ElectricBlock.FACING, Direction.SOUTH));
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(climate.isCooled(session.level, pos), "turned back");
                    device.energy.set(1_000);
                    device.device().lookNow();
                    helper.assertValueEqual(verdict(device), Verdict.TOO_LITTLE_POWER, "almost no energy");
                    helper.assertFalse(climate.isCooled(session.level, pos), "not cool enough");
                    session.close();
                })
                .thenSucceed();
    }

    @GameTest(template = TEMPLATE, batch = "strom_screen")
    public static void theButtonsOfTheScreenWork(GameTestHelper helper) {
        try (ElectricSession session = new ElectricSession(helper)) {
            BlockPos pos = session.pos;
            ElectricBlockEntity heater = session.place(StromMod.HEATER.get(), pos, Direction.NORTH);
            session.player.gameMode.useItemOn(
                    session.player,
                    session.level,
                    ItemStack.EMPTY,
                    InteractionHand.MAIN_HAND,
                    new BlockHitResult(pos.getCenter(), Direction.UP, pos, true));
            DeviceMenu menu = new DeviceMenu(
                    1, heater, ContainerLevelAccess.create(session.level, pos), heater);
            helper.assertTrue(menu.stillValid(session.player), "close to it");
            helper.assertTrue(menu.clickMenuButton(session.player, DeviceMenu.HIGHER), "one degree warmer");
            helper.assertValueEqual(heater.device().thermostat().target(), 11f, "one click");
            for (int i = 0; i < 50; i++) {
                menu.clickMenuButton(session.player, DeviceMenu.HIGHER);
            }
            helper.assertValueEqual(heater.device().thermostat().target(), 30f, "the highest target");
            for (int i = 0; i < 50; i++) {
                menu.clickMenuButton(session.player, DeviceMenu.LOWER);
            }
            helper.assertValueEqual(heater.device().thermostat().target(), 0f, "the lowest target");
            helper.assertTrue(menu.clickMenuButton(session.player, DeviceMenu.SHOW_ROOM), "the room");
            helper.assertFalse(menu.clickMenuButton(session.player, 17), "a button that is not there");
            session.player.setGameMode(GameType.ADVENTURE);
            helper.assertFalse(menu.clickMenuButton(session.player, DeviceMenu.HIGHER), "in Adventure mode");
            helper.assertValueEqual(heater.device().thermostat().target(), 0f, "nothing has changed");
            session.player.setPos(pos.getCenter().add(20, 0, 0));
            helper.assertFalse(menu.stillValid(session.player), "too far away");
            for (Reading.Value value : Reading.Value.values()) {
                int number = heater.get(value.ordinal());
                helper.assertTrue(number == (short) number, value + " must fit into 16 bits: " + number);
            }
        }
        helper.succeed();
    }

    /** Cables can fill it and never take anything out. What it knows stays in the world. */
    @GameTest(template = TEMPLATE, batch = "strom_store")
    public static void energyGoesInAndStays(GameTestHelper helper) {
        try (ElectricSession session = new ElectricSession(helper)) {
            BlockPos pos = session.pos;
            ElectricBlockEntity heater = session.place(StromMod.HEATER.get(), pos, Direction.NORTH);
            helper.assertValueEqual(session.fill(pos, 5_000), 1_000, "no more than 10 times of what it needs in a tick");
            helper.assertFalse(heater.energy.canExtract(), "no battery");
            helper.assertValueEqual(heater.energy.extractEnergy(100, false), 0, "nothing comes out");
            heater.use(150);
            helper.assertValueEqual(heater.energy.getEnergyStored(), 1_000, "less than one FE");
            heater.use(150);
            helper.assertValueEqual(heater.energy.getEnergyStored(), 999, "but it adds up");
            heater.step(7);
            CompoundTag saved = heater.saveWithFullMetadata(session.level.registryAccess());
            ElectricBlockEntity loaded = ElectricBlockEntity.heater(pos, session.level.getBlockState(pos));
            loaded.loadWithComponents(saved, session.level.registryAccess());
            helper.assertValueEqual(loaded.energy.getEnergyStored(), heater.energy.getEnergyStored(), "energy after loading");
            helper.assertValueEqual(loaded.device().thermostat().target(), 17f, "target after loading");
            heater.energy.set(40_000);
            helper.assertValueEqual(heater.signal(), 15, "comparator, full");
            helper.assertValueEqual(verdict(heater), Verdict.MEASURING, "a new one does not know its room");
        }
        helper.succeed();
    }
}
