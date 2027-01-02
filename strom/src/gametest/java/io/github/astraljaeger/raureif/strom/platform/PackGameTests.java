package io.github.astraljaeger.raureif.strom.platform;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.logging.LogUtils;
import java.util.UUID;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;

/** The first generator of each large tech mod, with its own cable, next to the real mods. */
@GameTestHolder("raureif_packtest_machines")
@PrefixGameTestTemplate(false)
public final class PackGameTests {
    private static final String TEMPLATE = "empty";
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Until a generator burns and its cable is full. */
    private static final int WARM_UP = 100;

    private static final int MEASURED = 100;

    private PackGameTests() {}

    /** A generator, two blocks of cable, and a heater, in a line to the east. */
    private record Line(GameTestHelper helper, ServerLevel level, BlockPos generator, FakePlayer player) {
        static Line start(GameTestHelper helper) {
            TestChunks.loadAround(helper, 1); // or no machine ticks
            ServerLevel level = helper.getLevel();
            // Above its own place, as all tests of this run. Their machines stay, and a structure of Immersive Engineering falls
            // apart when something is built into it.
            BlockPos pos = helper.absolutePos(BlockPos.ZERO).above(20);
            FakePlayer player = FakePlayerFactory.get(level, new GameProfile(new UUID(7, 10), "strom-worker"));
            player.setPos(pos.getCenter().add(0, 2, 0));
            Line line = new Line(helper, level, pos, player);
            for (BlockPos at : line.space()) {
                helper.assertTrue(level.isEmptyBlock(at), "another test has left " + level.getBlockState(at) + " at " + at.toShortString());
            }
            return line;
        }

        BlockPos heater() {
            return generator.east(3);
        }

        private Iterable<BlockPos> space() {
            return BlockPos.betweenClosed(generator.below(), heater().above());
        }

        void set(BlockPos at, String block) {
            level.setBlockAndUpdate(
                    at, BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(block)).orElseThrow().defaultBlockState());
        }

        /** Turned so that energy comes out to the east, if only some of its sides give any. */
        void setGenerator(String block) {
            Block found = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(block)).orElseThrow();
            for (BlockState state : found.getStateDefinition().getPossibleStates()) {
                boolean isPlain = state.getValues().entrySet().stream()
                        .allMatch(each -> each.getKey() == BlockStateProperties.HORIZONTAL_FACING
                                || each.getKey() == BlockStateProperties.FACING
                                || each.getValue().equals(found.defaultBlockState().getValue(each.getKey())));
                if (isPlain) {
                    level.setBlockAndUpdate(generator, state);
                    IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, generator, Direction.EAST);
                    if (storage != null && storage.canExtract()) {
                        return;
                    }
                }
            }
            helper.fail(block + " gives no energy to the east");
        }

        void insert(String item, int count) {
            ItemStack left = new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(item)).orElseThrow(), count);
            for (Direction side : Direction.values()) {
                IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, generator, side);
                for (int slot = 0; items != null && slot < items.getSlots() && !left.isEmpty(); slot++) {
                    left = items.insertItem(slot, left, false);
                }
            }
            helper.assertTrue(left.isEmpty(), "the generator does not take " + item);
        }

        void load(String data) {
            try {
                var entity = level.getBlockEntity(generator);
                CompoundTag all = entity.saveCustomOnly(level.registryAccess()).merge(TagParser.parseTag(data));
                entity.loadCustomOnly(all, level.registryAccess());
                entity.setChanged();
            } catch (CommandSyntaxException e) {
                throw new IllegalArgumentException(data, e);
            }
        }

        ItemStack item(String text) {
            try {
                var found = new ItemParser(level.registryAccess()).parse(new StringReader(text));
                return new ItemStack(found.item(), 1, found.components());
            } catch (CommandSyntaxException e) {
                throw new IllegalArgumentException(text, e);
            }
        }

        /** While sneaking, because a click on a machine or a cable could open its screen. */
        void place(BlockPos at, Direction side, String item) {
            player.setShiftKeyDown(true);
            click(at, side, item(item));
            player.setShiftKeyDown(false);
            helper.assertFalse(level.isEmptyBlock(at.relative(side)), item + " was not placed");
        }

        /** As a player, at one side of a block. */
        void click(BlockPos at, Direction side, ItemStack stack) {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.gameMode.useItemOn(
                    player,
                    level,
                    stack,
                    InteractionHand.MAIN_HAND,
                    new BlockHitResult(at.getCenter().relative(side, 0.5), side, at, false));
        }

        void placeHeater() {
            level.setBlockAndUpdate(heater(), StromMod.HEATER.get().defaultBlockState());
        }

        /** In mild weather, so that nothing is used up, and the store shows what comes in. */
        void measure(String what, int least, int most) {
            TestClimate.fix(20f);
            int[] before = {0};
            helper.startSequence()
                    .thenExecuteAfter(WARM_UP, () -> before[0] = stored())
                    .thenExecuteAfter(MEASURED, () -> {
                        double perTick = (stored() - before[0]) / (double) MEASURED;
                        TestClimate.fix(null); // first, or all other tests would have it too if this one fails
                        LOGGER.info("{} gives {} FE per tick to a heater", what, perTick);
                        helper.assertTrue(
                                perTick >= least && perTick <= most,
                                what + " gives " + perTick + " FE per tick, not " + least + " to " + most);
                        for (BlockPos at : space()) {
                            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        }
                    })
                    .thenSucceed();
        }

        private int stored() {
            return ((ElectricBlockEntity) level.getBlockEntity(heater())).energy.getEnergyStored();
        }
    }

    /** Less than its settings say, and a stack of coal only lasts for about half a minute. */
    @GameTest(template = TEMPLATE, batch = "strom_mekanism", timeoutTicks = 1_000)
    public static void mekanism(GameTestHelper helper) {
        Line line = Line.start(helper);
        line.setGenerator("mekanismgenerators:heat_generator");
        line.insert("minecraft:coal", 32);
        line.set(line.generator.east(), "mekanism:basic_universal_cable");
        line.set(line.generator.east(2), "mekanism:basic_universal_cable");
        line.placeHeater();
        line.measure("Mekanism, Heat Generator", 40, 50);
    }

    @GameTest(template = TEMPLATE, batch = "strom_powah", timeoutTicks = 1_000)
    public static void powah(GameTestHelper helper) {
        Line line = Line.start(helper);
        line.setGenerator("powah:furnator_starter");
        line.insert("minecraft:coal", 32);
        line.placeHeater();
        line.place(line.generator, Direction.EAST, "powah:energy_cable_starter");
        line.place(line.generator.east(), Direction.EAST, "powah:energy_cable_starter");
        line.measure("Powah, Furnator (Starter)", 18, 22);
    }

    @GameTest(template = TEMPLATE, batch = "strom_enderio", timeoutTicks = 1_000)
    public static void enderIo(GameTestHelper helper) {
        Line line = Line.start(helper);
        line.setGenerator("enderio:stirling_generator");
        line.load("{Items: {Size: 2, Items: ["
                + "{Slot: 0, count: 8, id: \"minecraft:coal\"}, {Slot: 1, count: 1, id: \"enderio:basic_capacitor\"}]}}");
        line.placeHeater();
        String conduit = "enderio:conduit[enderio:conduit=\"enderio:energy\"]";
        line.place(line.generator, Direction.EAST, conduit);
        line.place(line.generator.east(), Direction.EAST, conduit);
        line.measure("EnderIO, Stirling Generator", 35, 50);
    }

    /** Two connectors and a wire. Its generators are large, so the energy comes from its endless capacitor. */
    @GameTest(template = TEMPLATE, batch = "strom_immersive", timeoutTicks = 1_000)
    public static void immersiveEngineering(GameTestHelper helper) {
        Line line = Line.start(helper);
        line.set(line.generator, "immersiveengineering:capacitor_creative");
        line.placeHeater();
        BlockPos first = line.generator.above();
        BlockPos last = line.heater().above();
        line.place(line.generator, Direction.UP, "immersiveengineering:connector_lv");
        line.place(line.heater(), Direction.UP, "immersiveengineering:connector_lv");
        ItemStack coil = line.item("immersiveengineering:wirecoil_copper");
        line.click(first, Direction.UP, coil);
        line.click(last, Direction.UP, coil);
        helper.assertTrue(coil.isEmpty(), "the wire was not connected");
        // The store is full after a while, so it counts from an empty one.
        helper.runAfterDelay(WARM_UP - 1, () -> ((ElectricBlockEntity) line.level.getBlockEntity(line.heater())).energy.set(0));
        line.measure("Immersive Engineering, LV wire", 100, 256);
    }

    /** Batteries as their mods make them, each with what its mod allows. */
    @GameTest(template = TEMPLATE, batch = "strom_batteries")
    public static void realBatteriesRunAHeater(GameTestHelper helper) {
        for (String id : new String[] {"mekanism:energy_tablet", "powah:battery_starter"}) {
            try (ElectricSession session = new ElectricSession(helper)) {
                ElectricBlockEntity heater = session.place(StromMod.HEATER.get(), session.pos, Direction.NORTH);
                var pipe = session.level.getCapability(Capabilities.ItemHandler.BLOCK, session.pos, Direction.UP);
                ItemStack battery = new ItemStack(BuiltInRegistries.ITEM
                        .getOptional(ResourceLocation.parse(id))
                        .orElseThrow());
                helper.assertFalse(pipe.insertItem(0, battery.copy(), false).isEmpty(), "an empty one has nothing to give: " + id);
                var energy = battery.getCapability(Capabilities.EnergyStorage.ITEM);
                int charged = 0;
                for (int i = 0; i < 1_000 && charged < 5_000; i++) {
                    charged += energy.receiveEnergy(5_000 - charged, false);
                }
                helper.assertTrue(pipe.insertItem(0, battery, false).isEmpty(), "a charged one goes in: " + id);
                helper.assertTrue(pipe.extractItem(0, 1, false).isEmpty(), "and stays in: " + id);
                for (int i = 0; i < 20; i++) {
                    heater.use(0);
                }
                int stored = heater.energy.getEnergyStored();
                helper.assertTrue(charged >= 4_990 && Math.abs(stored - charged) <= 10, id + " had " + charged + " and gave " + stored);
                helper.assertFalse(pipe.extractItem(0, 1, false).isEmpty(), "the empty one comes out: " + id);
            }
        }
        helper.succeed();
    }
}
