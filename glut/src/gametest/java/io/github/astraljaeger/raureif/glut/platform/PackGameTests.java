package io.github.astraljaeger.raureif.glut.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.glut.domain.Water;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Rainwater next to the pumps, pipes and tanks of real mods. */
@GameTestHolder("raureif_packtest_machines")
@PrefixGameTestTemplate(false)
public final class PackGameTests {
    private static final String TEMPLATE = "empty";

    private PackGameTests() {}

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    /** Above its own place, as all tests of this run. */
    private static BlockPos start(GameTestHelper helper) {
        TestChunks.loadAround(helper, 1); // or no machine ticks
        return helper.absolutePos(BlockPos.ZERO).above(20);
    }

    private static int water(ServerLevel level, BlockPos tank, Direction side) {
        IFluidHandler found = level.getCapability(Capabilities.FluidHandler.BLOCK, tank, side);
        return found == null ? 0 : found.getFluidInTank(0).getAmount();
    }

    private static void fill(ServerLevel level, BlockPos reservoir) {
        level.getCapability(Capabilities.FluidHandler.BLOCK, reservoir, null)
                .fill(new FluidStack(Fluids.WATER, Water.MOST), FluidAction.EXECUTE);
    }

    private static void clear(ServerLevel level, BlockPos pos) {
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-1, -2, -1), pos.offset(4, 2, 2))) {
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** Waits until a tank has water, and then checks that nothing was made or lost on the way. */
    private static void waitForWater(GameTestHelper helper, BlockPos reservoir, BlockPos tank, Direction side, int inPipes) {
        ServerLevel level = helper.getLevel();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(water(level, tank, side) >= 1_000, "the tank has " + water(level, tank, side)))
                .thenExecute(() -> {
                    int sum = water(level, reservoir, null) + water(level, tank, side);
                    helper.assertTrue(
                            sum <= Water.MOST && sum >= Water.MOST - inPipes, "together they have " + sum + " of " + Water.MOST);
                    clear(level, reservoir);
                })
                .thenSucceed();
    }

    /** A pump, driven by a motor through a second cogwheel. */
    @GameTest(template = TEMPLATE, batch = "glut_create", timeoutTicks = 1_000)
    public static void createPumpsItOut(GameTestHelper helper) {
        BlockPos pos = start(helper);
        ServerLevel level = helper.getLevel();
        level.setBlockAndUpdate(pos, GlutMod.RESERVOIR.get().defaultBlockState());
        fill(level, pos);
        level.setBlockAndUpdate(pos.east(2), block("create:fluid_tank").defaultBlockState());
        level.setBlockAndUpdate(
                pos.east(), block("create:mechanical_pump").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(
                pos.east().above(), block("create:cogwheel").defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        level.setBlockAndUpdate(
                pos.east(2).above(),
                block("create:creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST));
        waitForWater(helper, pos, pos.east(2), Direction.UP, 0);
    }

    /** Half a reservoir on a train would be water from nothing. */
    @GameTest(template = TEMPLATE, batch = "glut_create")
    public static void createDoesNotCarryReservoirsAway(GameTestHelper helper) throws ReflectiveOperationException {
        var isAllowed = Class.forName("com.simibubi.create.api.contraption.BlockMovementChecks")
                .getMethod("isMovementAllowed", BlockState.class, Level.class, BlockPos.class);
        BlockPos pos = start(helper);
        BlockState reservoir = GlutMod.RESERVOIR.get().defaultBlockState();
        helper.assertValueEqual(isAllowed.invoke(null, reservoir, helper.getLevel(), pos), false, "a reservoir");
        BlockState pipe = GlutMod.PIPE.get().defaultBlockState();
        helper.assertValueEqual(isAllowed.invoke(null, pipe, helper.getLevel(), pos), true, "a pipe");
        helper.succeed();
    }

    /** A pipe that was told with a configurator to pull on one side. */
    @GameTest(template = TEMPLATE, batch = "glut_mekanism", timeoutTicks = 1_000)
    public static void mekanismPipesItOut(GameTestHelper helper) {
        BlockPos pos = start(helper);
        ServerLevel level = helper.getLevel();
        FakePlayer player = FakePlayerFactory.get(level, new GameProfile(new UUID(7, 11), "glut-worker"));
        player.setPos(pos.getCenter().add(0, 2, 0));
        level.setBlockAndUpdate(pos, GlutMod.RESERVOIR.get().defaultBlockState());
        fill(level, pos);
        level.setBlockAndUpdate(pos.east(2), block("mekanism:basic_fluid_tank").defaultBlockState());
        level.setBlockAndUpdate(pos.east(), block("mekanism:basic_mechanical_pipe").defaultBlockState());
        ItemStack configurator = new ItemStack(
                BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("mekanism:configurator")).orElseThrow());
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, configurator);
        // From normal to push, and then to pull.
        for (int i = 0; i < 2; i++) {
            player.gameMode.useItemOn(
                    player,
                    level,
                    configurator,
                    InteractionHand.MAIN_HAND,
                    new BlockHitResult(pos.east().getCenter().relative(Direction.WEST, 0.4), Direction.WEST, pos.east(), false));
        }
        player.setShiftKeyDown(false);
        waitForWater(helper, pos, pos.east(2), Direction.UP, 2_000);
    }

    /** Pipes end at the tanks of every mod. */
    @GameTest(template = TEMPLATE, batch = "glut_tanks", timeoutTicks = 1_000)
    public static void pipesFillRealTanks(GameTestHelper helper) {
        BlockPos pos = start(helper);
        ServerLevel level = helper.getLevel();
        List<String> tanks = List.of(
                "create:fluid_tank", "mekanism:basic_fluid_tank", "immersiveengineering:metal_barrel", "enderio:fluid_tank");
        level.setBlockAndUpdate(pos, GlutMod.RESERVOIR.get().defaultBlockState());
        fill(level, pos);
        for (int i = 0; i < tanks.size(); i++) {
            level.setBlockAndUpdate(pos.offset(i, -2, 0), block(tanks.get(i)).defaultBlockState());
        }
        for (int i = 0; i < tanks.size(); i++) {
            BlockPos at = pos.offset(i, -1, 0);
            level.setBlockAndUpdate(at, Block.updateFromNeighbourShapes(GlutMod.PIPE.get().defaultBlockState(), level, at));
        }
        helper.startSequence()
                .thenWaitUntil(() -> {
                    for (int i = 0; i < tanks.size(); i++) {
                        helper.assertTrue(water(level, pos.offset(i, -2, 0), Direction.UP) >= 1_000, tanks.get(i) + " is empty");
                    }
                })
                .thenExecute(() -> {
                    int sum = water(level, pos, null);
                    for (int i = 0; i < tanks.size(); i++) {
                        sum += water(level, pos.offset(i, -2, 0), Direction.UP);
                    }
                    helper.assertValueEqual(sum, Water.MOST, "water of all together");
                    clear(level, pos);
                })
                .thenSucceed();
    }
}
