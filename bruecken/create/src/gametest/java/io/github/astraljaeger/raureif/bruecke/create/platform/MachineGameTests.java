package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.simibubi.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour.ValueSettings;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.Verdict;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The heater and the cooler on shafts of the real Create. */
@GameTestHolder(BrueckeCreateMod.ID)
@PrefixGameTestTemplate(false)
public final class MachineGameTests {
    private static final String TEMPLATE = "empty";

    /** Longer than it takes to find a room, and then to look at it. */
    private static final int A_MOMENT = 230;

    /** Until a shaft that has changed turns everywhere. */
    private static final int A_LITTLE = 10;

    private MachineGameTests() {}

    private static void assertNear(GameTestHelper helper, double actual, double expected, double slack, String what) {
        helper.assertTrue(Math.abs(actual - expected) <= slack, what + ": " + actual + " instead of " + expected);
    }

    private static Verdict verdict(MechanicalBlockEntity machine) {
        machine.device().lookNow();
        return machine.reading().verdict();
    }

    private static float stress(MechanicalBlockEntity machine) {
        return machine.getOrCreateNetwork().calculateStress();
    }

    /** As cold as the snowy plains. The shaft comes through the wall, and the room is closed anyway. */
    @GameTest(template = TEMPLATE, batch = "bruecke_create_heater", skyAccess = true, timeoutTicks = 3_000)
    public static void aFasterShaftWarmsMore(GameTestHelper helper) {
        MachineSession session = new MachineSession(helper);
        BlockPos pos = session.pos.east(3);
        session.house(3, 4);
        MechanicalBlockEntity heater = session.place(Machines.HEATER.get(), pos, Direction.NORTH);
        CreativeMotorBlockEntity motor = session.drive(pos.east(2), 1, 32);
        TestCold.fixed = -20f;
        ClimateApi climate = ClimateApi.get();
        BlockPos corner = session.pos.offset(-3, 3, 3);
        int[] enough = {0};
        helper.startSequence()
                .thenExecuteAfter(A_MOMENT, () -> {
                    helper.assertTrue(climate.room(session.level, pos).isCovered(), "a shaft in the wall keeps the room closed");
                    helper.assertValueEqual(verdict(heater), Verdict.TOO_LITTLE_POWER, "32 RPM");
                    assertNear(helper, heater.device().drawn(), 3_000, 0, "all that comes in");
                    helper.assertFalse(climate.isWarmed(session.level, corner), "not enough for crops");
                    helper.assertTrue(climate.warmth(session.level, corner) > -12, "but warmer than outside");
                    helper.assertTrue(session.level.getBlockState(pos).getValue(MechanicalBlock.LIT), "it glows");
                    enough[0] = heater.reading().speed();
                    assertNear(helper, enough[0], 79, 3, "RPM for a small house in the snowy plains");
                    motor.generatedSpeed.setValue(-enough[0]); // the direction does not matter
                })
                .thenExecuteAfter(A_LITTLE, () -> {
                    helper.assertValueEqual(verdict(heater), Verdict.ENOUGH, "as fast as the goggles said");
                    assertNear(helper, climate.warmth(session.level, corner), 10, 0.05, "degrees in the corner");
                    helper.assertValueEqual(stress(heater), 16f * enough[0], "stress");
                    TestCold.fixed = 15f;
                    helper.assertValueEqual(verdict(heater), Verdict.NOT_NEEDED, "in mild weather");
                    helper.assertFalse(session.level.getBlockState(pos).getValue(MechanicalBlock.LIT), "it does not glow");
                    helper.assertValueEqual(stress(heater), 16f * enough[0], "stress in mild weather");
                    TestCold.fixed = -20f;
                    motor.generatedSpeed.setValue(0);
                })
                .thenExecuteAfter(A_LITTLE, () -> {
                    helper.assertValueEqual(heater.reading().verdict(), Verdict.NO_POWER, "it says at once that nothing turns");
                    helper.assertFalse(climate.isWarmed(session.level, corner), "warm without a shaft that turns");
                    motor.generatedSpeed.setValue(64);
                    session.set(session.pos.above(4), Blocks.AIR.defaultBlockState());
                })
                .thenExecuteAfter(A_MOMENT, () -> {
                    helper.assertValueEqual(verdict(heater), Verdict.TOO_OPEN, "a faster shaft is no help with an open roof");
                    helper.assertTrue(heater.device().verdict() == Verdict.TOO_LITTLE_POWER, "the test needs a shaft that could be faster");
                    session.close();
                })
                .thenSucceed();
    }

    /** Somebody who switches it off gets the stress back, also after the world was closed. */
    @GameTest(template = TEMPLATE, batch = "bruecke_create_redstone", skyAccess = true, timeoutTicks = 3_000)
    public static void redstoneTakesTheStressAway(GameTestHelper helper) {
        MachineSession session = new MachineSession(helper);
        BlockPos pos = session.pos;
        session.house(3, 4);
        session.place(Machines.HEATER.get(), pos, Direction.NORTH);
        CreativeMotorBlockEntity motor = session.drive(pos.east(4), 3, 128);
        TestCold.fixed = -20f;
        helper.startSequence()
                .thenExecuteAfter(A_MOMENT, () -> {
                    helper.assertValueEqual(verdict(session.machine(pos)), Verdict.ENOUGH, "on");
                    session.set(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                    helper.assertValueEqual(stress(session.machine(pos)), 0f, "stress at once");
                })
                .thenExecuteAfter(A_LITTLE, () -> {
                    helper.assertValueEqual(session.machine(pos).reading().verdict(), Verdict.OFF, "switched off");
                    helper.assertValueEqual(Math.abs(session.machine(pos).getSpeed()), 128f, "the shaft still turns");
                    helper.assertFalse(ClimateApi.get().isWarmed(session.level, pos.west(3)), "no heat");
                    reload(session, pos);
                })
                .thenExecuteAfter(A_LITTLE, () -> {
                    helper.assertValueEqual(stress(session.machine(pos)), 0f, "stress after loading");
                    session.level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
                    helper.assertValueEqual(stress(session.machine(pos)), 16f * 128, "stress when it is on again");
                    reload(session, pos);
                    session.level.setBlockAndUpdate(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState()); // before its first tick
                })
                .thenExecuteAfter(A_LITTLE, () -> {
                    helper.assertValueEqual(stress(session.machine(pos)), 0f, "stress if it changes right after loading");
                    session.level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
                })
                .thenExecuteAfter(A_MOMENT, () -> {
                    MechanicalBlockEntity heater = session.machine(pos);
                    helper.assertValueEqual(stress(heater), 16f * 128, "stress at the end");
                    helper.assertValueEqual(verdict(heater), Verdict.ENOUGH, "on again");
                    // As if somebody had connected too many machines.
                    heater.getOrCreateNetwork().updateCapacityFor(motor, 1);
                    helper.assertTrue(heater.isOverStressed(), "the test needs a network with too much stress");
                })
                .thenExecuteAfter(A_LITTLE, () -> {
                    helper.assertValueEqual(session.machine(pos).reading().verdict(), Verdict.NO_POWER, "overstressed");
                    helper.assertFalse(ClimateApi.get().isWarmed(session.level, pos.west(3)), "no heat from a shaft that stands still");
                    session.close();
                })
                .thenSucceed();
    }

    private static void reload(MachineSession session, BlockPos pos) {
        MechanicalBlockEntity old = session.machine(pos);
        CompoundTag saved = old.saveWithFullMetadata(session.level.registryAccess());
        old.onChunkUnloaded(); // or Create would take it out of the network, as if somebody had broken it
        session.level.removeBlockEntity(pos);
        session.level.setBlockEntity(
                BlockEntity.loadStatic(pos, session.level.getBlockState(pos), saved, session.level.registryAccess()));
    }

    /** A hall that is too much for two. All three are on one shaft, and the last one has little or nothing to do. */
    @GameTest(template = TEMPLATE, batch = "bruecke_create_hall", skyAccess = true, timeoutTicks = 3_000)
    public static void aRowOfHeatersWarmsAHall(GameTestHelper helper) {
        MachineSession session = new MachineSession(helper);
        BlockPos pos = session.pos;
        session.house(9, 5);
        TestCold.fixed = -15f;
        session.drive(pos.east(11), 1, 160);
        BlockPos[] places = {pos.east(9), pos.east(8), pos.east(7)};
        for (BlockPos place : places) {
            session.place(Machines.HEATER.get(), place, Direction.NORTH);
        }
        helper.startSequence()
                .thenExecuteAfter(2 * A_MOMENT, () -> {
                    int sum = 0;
                    for (BlockPos place : places) {
                        MechanicalBlockEntity heater = session.machine(place);
                        Verdict verdict = verdict(heater);
                        sum += heater.device().drawn();
                        helper.assertTrue(
                                verdict == (heater.device().drawn() == 0 ? Verdict.OTHERS : Verdict.ENOUGH),
                                "at " + place.subtract(pos) + ": " + verdict);
                    }
                    helper.assertTrue(sum > 2 * 160 * 16 * 5.9, "the test needs a hall that is too much for two: " + sum);
                    helper.assertValueEqual(stress(session.machine(places[2])), 3f * 16 * 160, "stress of all three");
                    assertNear(helper, ClimateApi.get().warmth(session.level, pos.west(2)), 10, 0.05, "degrees in the hall");
                    session.set(places[0].above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                })
                .thenExecuteAfter(2 * A_MOMENT, () -> {
                    MechanicalBlockEntity heater = session.machine(places[1]);
                    helper.assertValueEqual(verdict(heater), Verdict.TOO_LITTLE_POWER, "two of them");
                    int faster = heater.reading().speed();
                    helper.assertTrue(faster > 160 && faster < 256, "the other one counts for the speed: " + faster);
                    session.set(places[2].above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                })
                .thenExecuteAfter(2 * A_MOMENT, () -> {
                    MechanicalBlockEntity heater = session.machine(places[1]);
                    helper.assertValueEqual(verdict(heater), Verdict.TOO_WEAK, "one alone, which cannot do it at any speed");
                    assertNear(helper, heater.reading().stress(), heater.device().needed() / 5.859, 1, "SU for the whole hall");
                    session.close();
                })
                .thenSucceed();
    }

    /** In the wall of a house in the desert, and the shaft in the wall too. */
    @GameTest(template = TEMPLATE, batch = "bruecke_create_cooler", skyAccess = true, timeoutTicks = 3_000)
    public static void aCoolerInTheWall(GameTestHelper helper) {
        MachineSession session = new MachineSession(helper);
        BlockPos pos = session.pos;
        session.house(3, 4);
        BlockPos wall = pos.north(4);
        MechanicalBlockEntity cooler = session.place(Machines.COOLER.get(), wall, Direction.SOUTH);
        session.drive(wall.east(5), 4, 128);
        TestCold.fixed = 48f;
        ClimateApi climate = ClimateApi.get();
        helper.startSequence()
                .thenExecuteAfter(A_MOMENT, () -> {
                    helper.assertValueEqual(verdict(cooler), Verdict.ENOUGH, "a small house");
                    helper.assertValueEqual(stress(cooler), 4f * 128, "stress");
                    assertNear(helper, cooler.reading().heat(), 243 * 23, 60, "watts of heat that it takes away");
                    assertNear(helper, climate.coolness(session.level, pos.offset(3, 3, 3)), 25, 0.1, "degrees in the corner");
                    helper.assertTrue(climate.isCooled(session.level, pos), "inside");
                    helper.assertTrue(climate.isWarmed(session.level, wall.north(2)), "behind it");
                    session.player.setItemInHand(
                            InteractionHand.MAIN_HAND, new ItemStack(PackGameTests.item("create:wrench")));
                    click(session, wall, 0.5, 0.5);
                    session.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    helper.assertValueEqual(
                            session.level.getBlockState(wall).getValue(MechanicalBlock.HORIZONTAL_FACING).getAxis(),
                            Direction.Axis.X,
                            "axis of the front after a wrench in the middle of the top");
                    helper.assertFalse(climate.isCooled(session.level, pos), "turned around with a wrench");
                })
                .thenExecuteAfter(A_LITTLE, () -> {
                    helper.assertValueEqual(session.machine(wall).getSpeed(), 0f, "speed with the shaft at its front");
                    session.player.getInventory().clearContent();
                    session.player.setItemInHand(
                            InteractionHand.MAIN_HAND, new ItemStack(PackGameTests.item("create:wrench")));
                    session.player.setShiftKeyDown(true);
                    click(session, wall, 0.5, 0.5);
                    session.player.setShiftKeyDown(false);
                    helper.assertTrue(session.level.getBlockState(wall).isAir(), "a wrench takes it away while sneaking");
                    helper.assertTrue(
                            session.player.getInventory().contains(new ItemStack(Machines.COOLER_ITEM.get())), "and the player has it");
                    session.player.getInventory().clearContent();
                    session.close();
                })
                .thenSucceed();
    }

    /** On the top of a block. */
    private static void click(MachineSession session, BlockPos pos, double x, double z) {
        session.player.gameMode.useItemOn(
                session.player,
                session.level,
                session.player.getMainHandItem(),
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atLowerCornerOf(pos).add(x, 1, z), Direction.UP, pos, false));
    }

    /** From the value box, in the world, in a schematic, and on the way to the client. */
    @GameTest(template = TEMPLATE, batch = "bruecke_create_target")
    public static void theTargetStays(GameTestHelper helper) {
        MachineSession session = new MachineSession(helper);
        session.place(Machines.HEATER.get(), session.pos, Direction.NORTH);
        session.place(Machines.COOLER.get(), session.pos.east(3), Direction.NORTH);
        helper.startSequence()
                .thenExecuteAfter(A_LITTLE, () -> {
                    theTargetStays(session, session.machine(session.pos));
                    theTargetStays(session, session.machine(session.pos.east(3)));
                    session.close();
                })
                .thenSucceed();
    }

    private static void theTargetStays(MachineSession session, MechanicalBlockEntity entity) {
        GameTestHelper helper = session.helper;
        Machine machine = entity.machine();
        BlockPos pos = entity.getBlockPos();
        helper.assertValueEqual(entity.device().thermostat().target(), (float) machine.usual, "usual target");
        click(session, pos, 0.5, 0.5); // without a wrench and without a client
        set(session, entity, 0);
        helper.assertValueEqual(entity.device().thermostat().target(), (float) machine.lowest, "left end of the slider");
        set(session, entity, machine.highest - machine.lowest);
        helper.assertValueEqual(entity.device().thermostat().target(), (float) machine.highest, "right end of the slider");
        set(session, entity, 7);
        helper.assertValueEqual(entity.target().getValueSettings(), new ValueSettings(0, 7), "where the slider stands");
        float target = machine.lowest + 7;
        helper.assertValueEqual(entity.device().thermostat().target(), target, "a target between them");
        entity.device().lookNow();

        var registries = session.level.registryAccess();
        CompoundTag schematic = new CompoundTag();
        entity.writeSafe(schematic, registries);
        for (CompoundTag tag : new CompoundTag[] {entity.saveWithoutMetadata(registries), schematic}) {
            MechanicalBlockEntity loaded = new MechanicalBlockEntity(pos, entity.getBlockState());
            loaded.loadWithComponents(tag, registries);
            helper.assertValueEqual(loaded.device().thermostat().target(), target, "target after loading " + tag);
        }
        MechanicalBlockEntity empty = new MechanicalBlockEntity(pos, entity.getBlockState());
        empty.loadWithComponents(new CompoundTag(), registries);
        helper.assertValueEqual(empty.device().thermostat().target(), (float) machine.usual, "target without any data");
        MechanicalBlockEntity client = new MechanicalBlockEntity(pos, entity.getBlockState());
        client.handleUpdateTag(entity.getUpdateTag(registries), registries);
        helper.assertTrue(entity.reading() != null, "the server knows something");
        helper.assertTrue(entity.reading().equals(client.reading()), "what the goggles show: " + client.reading());
        helper.assertValueEqual(client.target().getValue(), (int) target, "what the value box shows");
    }

    private static void set(MachineSession session, MechanicalBlockEntity entity, int mark) {
        entity.target().setValueSettings(session.player, new ValueSettings(0, mark), false);
    }

    /** It would glow there and warm nobody. */
    @GameTest(template = TEMPLATE, batch = "bruecke_create_contraption", skyAccess = true, timeoutTicks = 400)
    public static void itStaysWhereItIsWhenAContraptionMoves(GameTestHelper helper) {
        MachineSession session = new MachineSession(helper);
        BlockPos bearing = session.pos;
        session.set(bearing, PackGameTests.state("create:mechanical_bearing", "facing=up"));
        session.set(bearing.above(), PackGameTests.state("create:andesite_casing"));
        session.set(bearing.above().east(), PackGameTests.state("create:andesite_casing"));
        session.place(Machines.HEATER.get(), bearing.above(2), Direction.NORTH);
        session.level.addFreshEntity(new SuperGlueEntity(
                session.level, new AABB(Vec3.atLowerCornerOf(bearing.above()), Vec3.atLowerCornerOf(bearing.offset(2, 3, 1)))));
        helper.startSequence()
                .thenExecuteAfter(A_LITTLE, () -> {
                    ((MechanicalBearingBlockEntity) session.level.getBlockEntity(bearing)).assemble();
                    helper.assertTrue(session.level.getBlockState(bearing.above()).isAir(), "the test needs a contraption that moves");
                    helper.assertTrue(session.level.getBlockState(bearing.above(2)).is(Machines.HEATER.get()), "the heater");
                    session.close();
                })
                .thenSucceed();
    }

    /** A click with an empty hand shows the room, as for the other heaters. */
    @GameTest(template = TEMPLATE, batch = "bruecke_create_click", skyAccess = true, timeoutTicks = 1_000)
    public static void aClickShowsTheRoom(GameTestHelper helper) {
        MachineSession session = new MachineSession(helper);
        session.house(3, 4);
        session.place(Machines.HEATER.get(), session.pos, Direction.NORTH);
        helper.startSequence()
                .thenExecuteAfter(A_MOMENT, () -> {
                    try (Passenger passenger = new Passenger(helper, 4)) {
                        passenger.player.setPos(session.pos.east().getBottomCenter());
                        List<Object> packets = passenger.receives(() -> helper.assertTrue(
                                session.level.getBlockState(session.pos).useWithoutItem(
                                                session.level,
                                                passenger.player,
                                                new BlockHitResult(session.pos.getCenter(), Direction.NORTH, session.pos, false))
                                        .consumesAction(),
                                "a click with an empty hand"));
                        List<Component> texts = packets.stream()
                                .filter(ClientboundSystemChatPacket.class::isInstance)
                                .map(packet -> ((ClientboundSystemChatPacket) packet).content())
                                .toList();
                        helper.assertValueEqual(
                                texts,
                                List.of(Component.translatable(
                                        "room.raureif_kern.covered", ClimateApi.get().room(session.level, session.pos).size())),
                                "what the player reads");
                        helper.assertTrue(packets.stream().anyMatch(ClientboundLevelParticlesPacket.class::isInstance), "particles in the room");
                    }
                    session.close();
                })
                .thenSucceed();
    }
}
