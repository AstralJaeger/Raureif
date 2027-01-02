package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.glut.domain.Joining;
import io.github.astraljaeger.raureif.glut.domain.Joining.Place;
import io.github.astraljaeger.raureif.glut.domain.Water;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.FarmlandWaterManager;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.DeferredBlock;

/** Each test runs within one tick, with a clock of its own. */
@GameTestHolder(GlutMod.ID)
@PrefixGameTestTemplate(false)
public final class RainGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "rain";

    private RainGameTests() {}

    /** With its own rain and its own time. */
    private static final class Rain implements AutoCloseable {
        final DeviceSession session;
        final BlockPos pos;
        private final float rainBefore;
        private final boolean fireBefore;
        long now;

        Rain(GameTestHelper helper) {
            session = new DeviceSession(helper);
            pos = session.pos;
            now = session.level.getGameTime();
            rainBefore = session.level.getRainLevel(1);
            fireBefore = session.level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK);
            rain(false);
            TestClimate.fix(15f);
        }

        void rain(boolean rains) {
            session.level.setRainLevel(rains ? 1 : 0);
        }

        void look(BlockPos at) {
            session.state(at).tick(session.level, at, RandomSource.create(1));
        }

        void add(BlockPos at) {
            session.set(at, GlutMod.RESERVOIR.get());
            look(at);
        }

        void square(BlockPos corner, int size) {
            BlockPos.betweenClosedStream(corner, corner.offset(size - 1, 0, size - 1)).map(BlockPos::immutable).forEach(this::add);
        }

        void piece(DeferredBlock<?> block, BlockPos at) {
            session.set(at, Block.updateFromNeighbourShapes(block.get().defaultBlockState(), session.level, at));
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                session.level.setBlock(
                        next,
                        session.state(next).updateShape(side.getOpposite(), session.state(at), session.level, next, at),
                        Block.UPDATE_ALL);
            }
        }

        ReservoirBlockEntity reservoir(BlockPos at) {
            return (ReservoirBlockEntity) session.level.getBlockEntity(at);
        }

        List<BlockState> states(int size, int height) {
            return BlockPos.betweenClosedStream(pos, pos.offset(size - 1, height - 1, size - 1)).map(session::state).toList();
        }

        boolean isFrozen(BlockPos at) {
            return session.state(at).getValue(ReservoirBlock.FROZEN);
        }

        boolean hasStraw(BlockPos at) {
            return session.state(at).getValue(ReservoirBlock.STRAW);
        }

        void showStraw(BlockPos at, boolean straw) {
            session.level.setBlock(at, session.state(at).setValue(ReservoirBlock.STRAW, straw), Block.UPDATE_ALL);
        }

        IFluidHandler tank(BlockPos at) {
            return session.level.getCapability(Capabilities.FluidHandler.BLOCK, at, null);
        }

        int fill(BlockPos at, Fluid fluid, int amount) {
            return tank(at).fill(new FluidStack(fluid, amount), FluidAction.EXECUTE);
        }

        void pass(int ticks) {
            for (int i = 0; i < ticks; i++) {
                Networks.of(session.level).tick(session.level, now++);
            }
        }

        /** Everything around is asked for the weather. */
        void weather(int ticks) {
            now += ticks;
            for (BlockPos at : BlockPos.betweenClosed(pos.offset(-4, -4, -4), pos.offset(8, 8, 8))) {
                if (session.level.getBlockEntity(at) instanceof ReservoirBlockEntity reservoir) {
                    reservoir.look(session.level, now);
                }
            }
        }

        boolean runs(BlockPos sprinkler) {
            return session.state(sprinkler).getValue(SprinklerBlock.FLOW) == SprinklerBlock.Flow.WATER;
        }

        <T extends Mob> T mob(EntityType<T> type, BlockPos at) {
            T mob = type.create(session.level);
            mob.moveTo(at.getBottomCenter());
            mob.setNoAi(true);
            session.level.addFreshEntity(mob);
            return mob;
        }

        @Override
        public void close() {
            session.close();
            session.level.setRainLevel(rainBefore);
            session.level.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(fireBefore, session.level.getServer());
            Networks.of(session.level).tick(session.level, now);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void rainFillsWhatItReaches(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            test.square(test.pos, 3);
            test.weather(200);
            helper.assertValueEqual(test.reservoir(test.pos).whole().water(), 0, "water in dry weather");
            test.session.set(test.pos.above(5), Blocks.STONE);
            test.rain(true);
            test.weather(200);
            helper.assertValueEqual(test.reservoir(test.pos).whole().water(), 8 * 200, "water with one of 9 blocks below a roof");
            test.weather(5_000);
            helper.assertValueEqual(test.reservoir(test.pos).whole().water(), 2 * 8 * 200, "a long break is not caught up with");
            test.square(test.pos.above(), 3);
            test.weather(200);
            helper.assertValueEqual(test.reservoir(test.pos).whole().water(), 3 * 8 * 200, "only the top collects");
            helper.assertValueEqual(test.reservoir(test.pos.above()).water(), 0, "it lies at the bottom");
        }
        helper.succeed();
    }

    /** Whatever players build and break, water is never made, and only lost if nothing has room for it. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void waterStaysTheSame(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            RandomSource random = RandomSource.create(7);
            List<BlockPos> blocks = new ArrayList<>();
            int water = 0;
            for (int step = 0; step < 1_200; step++) {
                BlockPos at = test.pos.offset(random.nextInt(4), random.nextInt(8), random.nextInt(4));
                if (!blocks.contains(at)) {
                    test.add(at);
                    blocks.add(at);
                    water += test.fill(at, Fluids.WATER, 5_000);
                } else if (random.nextInt(3) == 0) {
                    ReservoirBlockEntity block = test.reservoir(at);
                    Reservoir whole = block.whole();
                    int room = whole.capacity() - Water.MOST - (whole.water() - block.water());
                    water -= Math.max(0, block.water() - room);
                    test.session.set(at, Blocks.AIR);
                    blocks.remove(at);
                }
                int sum = blocks.stream().mapToInt(each -> test.reservoir(each).water()).sum();
                helper.assertValueEqual(sum, water, "water after step " + step);
            }
        }
        helper.succeed();
    }

    /** The largest one. What a client is told depends on how much is seen to change, and not on how large it is. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void sevenLayersFillFromBelow(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            for (int y = 0; y < Joining.HIGHEST; y++) {
                test.square(test.pos.above(y), 3);
            }
            Reservoir whole = test.reservoir(test.pos.above(6)).whole();
            helper.assertValueEqual(whole.capacity(), 756 * Water.BUCKET, "room in the largest one");
            helper.assertValueEqual(test.fill(test.pos.above(6), Fluids.WATER, 1_000_000), 756 * Water.BUCKET, "what goes in");
            helper.assertValueEqual(test.session.state(test.pos).getAnalogOutputSignal(test.session.level, test.pos), 15, "signal when full");
            whole.add(-whole.water());
            test.rain(true);
            test.weather(200);
            helper.assertValueEqual(whole.water(), 9 * 200, "only the top collects");
            helper.assertValueEqual(test.reservoir(test.pos).water(), 200, "and it lies at the bottom");
            List<BlockState> before = test.states(3, Joining.HIGHEST);
            test.weather(200);
            helper.assertValueEqual(test.states(3, Joining.HIGHEST), before, "nothing to see, nothing to send");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void bucketsPipesAndComparators(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            test.square(test.pos, 2);
            test.session.click(test.pos, new ItemStack(Items.WATER_BUCKET));
            helper.assertTrue(test.session.player.getMainHandItem().is(Items.BUCKET), "the bucket is empty");
            BlockPos other = test.pos.offset(1, 0, 1);
            helper.assertValueEqual(test.reservoir(other).whole().water(), 1_000, "water of all");
            helper.assertValueEqual(test.session.state(other).getAnalogOutputSignal(test.session.level, other), 1, "signal of a little");
            helper.assertValueEqual(test.fill(other, Fluids.LAVA, 1_000), 0, "lava");
            helper.assertValueEqual(test.fill(other, Fluids.WATER, 100_000), 47_000, "what has room");
            helper.assertValueEqual(test.session.state(other).getAnalogOutputSignal(test.session.level, other), 15, "signal when full");
            CompoundTag saved = test.reservoir(other).saveWithoutMetadata(test.session.level.registryAccess());
            helper.assertValueEqual(saved.getInt("water"), Water.MOST, "what a block saves");
            test.session.click(other, new ItemStack(Items.BUCKET));
            helper.assertTrue(test.session.player.getMainHandItem().is(Items.WATER_BUCKET), "the bucket is full");
            helper.assertValueEqual(test.tank(test.pos).drain(1_000_000, FluidAction.EXECUTE).getAmount(), 47_000, "the rest");
        }
        helper.succeed();
    }

    /** Nothing else about the lower block changes. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void comparatorsNoticeANewLayer(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            BlockPos comparator = test.pos.east();
            test.session.set(comparator.below(), Blocks.STONE);
            test.session.set(comparator, Blocks.COMPARATOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
            test.add(test.pos);
            test.fill(test.pos, Fluids.WATER, Water.MOST);
            for (int layers = 2; layers >= 1; layers--) {
                test.session.state(comparator).tick(test.session.level, comparator, RandomSource.create(1));
                test.session.level.getBlockTicks().clearArea(new BoundingBox(comparator));
                if (layers == 2) {
                    test.add(test.pos.above());
                } else {
                    test.session.set(test.pos.above(), Blocks.AIR);
                }
                helper.assertTrue(
                        test.session.level.getBlockTicks().hasScheduledTick(comparator, Blocks.COMPARATOR),
                        "the comparator looks again with " + layers + " layers");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void frostLocksItButTakesNothing(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            test.square(test.pos, 2);
            test.fill(test.pos, Fluids.WATER, 5_000);
            TestClimate.fix(-5f);
            test.weather(200);
            helper.assertValueEqual(test.tank(test.pos).drain(1_000, FluidAction.EXECUTE).getAmount(), 0, "water out of ice");
            helper.assertValueEqual(test.fill(test.pos, Fluids.WATER, 1_000), 0, "water into ice");
            helper.assertValueEqual(test.reservoir(test.pos).whole().water(), 5_000, "nothing is lost");
            test.session.set(test.pos.offset(4, 0, 0), Blocks.CAMPFIRE);
            test.weather(200);
            helper.assertValueEqual(test.tank(test.pos).drain(1_000, FluidAction.EXECUTE).getAmount(), 1_000, "water beside a fire");
            test.session.set(test.pos.offset(4, 0, 0), Blocks.AIR);
            test.weather(200);
            helper.assertTrue(test.isFrozen(test.pos), "frozen again");
            for (BlockPos roof : BlockPos.betweenClosed(test.pos.above(3), test.pos.offset(1, 3, 1))) {
                test.session.set(roof.immutable(), Blocks.STONE);
            }
            test.weather(200);
            helper.assertFalse(test.isFrozen(test.pos), "frozen below a roof");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void iceOnlyGrowsOnTop(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            test.square(test.pos, 2);
            test.square(test.pos.above(), 2);
            test.fill(test.pos, Fluids.WATER, 90_000);
            TestClimate.fix(-5f);
            test.weather(200);
            helper.assertTrue(test.isFrozen(test.pos.above()) && !test.isFrozen(test.pos), "ice only on top");
            helper.assertValueEqual(test.tank(test.pos).drain(1_000_000, FluidAction.EXECUTE).getAmount(), 48_000, "water below the ice");
            test.weather(200);
            helper.assertValueEqual(test.reservoir(test.pos).whole().water(), 42_000, "the ice stays on top");
            helper.assertValueEqual(test.reservoir(test.pos).water(), 0, "below it");
            helper.assertValueEqual(test.fill(test.pos, Fluids.WATER, 1_000_000), 48_000, "room below the ice");
            test.rain(true);
            test.weather(200);
            test.rain(false);
            helper.assertTrue(test.reservoir(test.pos).whole().water() > 90_000, "snow gathers on the ice");
            test.tank(test.pos).drain(1_000_000, FluidAction.EXECUTE);
            int ice = test.reservoir(test.pos).whole().water();
            TestClimate.fix(5f);
            test.weather(200);
            helper.assertValueEqual(test.reservoir(test.pos).whole().liquid(), ice, "all of it thaws");
            helper.assertTrue(test.reservoir(test.pos).water() > 0, "and sinks down");
        }
        helper.succeed();
    }

    /** One bale goes in, and never more than one comes out. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void strawKeepsItLiquid(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            BlockPos other = test.pos.offset(1, 0, 1);
            test.square(test.pos, 2);
            test.fill(test.pos, Fluids.WATER, 5_000);
            test.session.click(other, new ItemStack(Items.HAY_BLOCK, 2));
            helper.assertValueEqual(test.session.player.getMainHandItem().getCount(), 1, "bales left");
            helper.assertTrue(test.hasStraw(test.pos) && test.hasStraw(other), "straw all around");
            TestClimate.fix(-12f); // a blizzard in plains, in the middle of winter
            test.weather(200);
            helper.assertFalse(test.isFrozen(test.pos), "frozen at -12 degrees");
            TestClimate.fix(-14f);
            test.weather(200);
            helper.assertTrue(test.isFrozen(test.pos), "liquid at -14 degrees");

            test.square(test.pos.above(), 2);
            test.weather(200);
            helper.assertTrue(test.hasStraw(other.above()), "a new layer gets some too");
            test.session.player.getInventory().clearContent();
            // As right after it was built, or while the first block was not loaded: only that one knows of the bale.
            test.showStraw(other.above(), false);
            test.session.click(other.above(), new ItemStack(Items.SHEARS));
            helper.assertValueEqual(test.session.player.getInventory().countItem(Items.HAY_BLOCK), 1, "given back");
            test.showStraw(other, true);
            test.session.click(other, new ItemStack(Items.SHEARS));
            helper.assertValueEqual(test.session.player.getInventory().countItem(Items.HAY_BLOCK), 1, "given back only once");
            test.showStraw(other, false);
            helper.assertFalse(test.hasStraw(test.pos) || test.hasStraw(other.above()), "straw after that");

            for (BlockPos broken : List.of(other, test.pos)) {
                test.session.click(broken, new ItemStack(Items.HAY_BLOCK));
                test.session.set(broken, Blocks.AIR);
                helper.assertValueEqual(test.session.drops(Items.HAY_BLOCK), 1, "bales that fall off");
                helper.assertTrue(
                        BlockPos.betweenClosedStream(test.pos, other.above())
                                .map(test.session::state)
                                .noneMatch(state -> state.is(GlutMod.RESERVOIR.get()) && state.getValue(ReservoirBlock.STRAW)),
                        "no straw without a bale");
                test.add(broken);
            }
        }
        helper.succeed();
    }

    /** With what the game of a real player sends. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void clicksOfARealPlayer(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            ServerPlayer player = test.session.visitor();
            BlockPos pipe = test.pos.east(2);
            test.add(test.pos);
            test.piece(GlutMod.PIPE, pipe);
            DeviceSession.click(player, test.pos, new ItemStack(Items.HAY_BLOCK, 2));
            helper.assertTrue(test.hasStraw(test.pos), "straw");
            helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "bales left");
            DeviceSession.click(player, test.pos, new ItemStack(Items.SHEARS));
            helper.assertFalse(test.hasStraw(test.pos), "straw after the shears");
            helper.assertValueEqual(player.getInventory().countItem(Items.HAY_BLOCK), 1, "bales given back");

            DeviceSession.click(player, pipe, new ItemStack(GlutMod.GREENHOUSE_GLASS_ITEM.get(), 2));
            helper.assertTrue(test.session.state(pipe).is(GlutMod.PIPE_IN_GREENHOUSE_GLASS.get()), "a pipe in the glass");
            helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "glass left");
            player.setShiftKeyDown(true);
            DeviceSession.click(player, pipe, ItemStack.EMPTY);
            helper.assertTrue(test.session.state(pipe).is(GlutMod.PIPE.get()), "a pipe again");
            helper.assertValueEqual(player.getInventory().countItem(GlutMod.GREENHOUSE_GLASS_ITEM.get()), 1, "glass given back");
        }
        helper.succeed();
    }

    /** As a campfire does. Those of Strom and of Create are the same to Kern. */
    @GameTest(template = TEMPLATE, batch = "rain_heater", skyAccess = true, timeoutTicks = 600)
    public static void aHeaterThawsIt(GameTestHelper helper) {
        Rain test = new Rain(helper);
        BlockPos tank = test.pos.east(5);
        test.add(tank);
        test.fill(tank, Fluids.WATER, 5_000);
        TestClimate.fix(-5f);
        test.weather(200);
        helper.assertTrue(test.isFrozen(tank), "frozen without a heater");
        test.session.place(GlutMod.HEATER_ITEM.get(), test.pos, Direction.NORTH);
        test.session.click(test.pos.above(), new ItemStack(Items.COAL, 2));
        helper.startSequence()
                .thenExecuteAfter(ReservoirBlock.PAUSE + 30, () -> {
                    test.weather(200);
                    boolean isFrozen = test.isFrozen(tank);
                    test.close();
                    helper.assertFalse(isFrozen, "frozen beside a heater");
                })
                .thenSucceed();
    }

    /** As in a schematic or a structure. */
    @GameTest(template = TEMPLATE)
    public static void turnedReservoirsStillFit(GameTestHelper helper) {
        BlockState block = GlutMod.RESERVOIR.get().defaultBlockState();
        for (int size = 1; size <= 3; size++) {
            for (int i = 0; i < size * size; i++) {
                Place place = new Place(size, i % size, i / size, 2);
                for (Rotation rotation : Rotation.values()) {
                    BlockPos to = new BlockPos(place.x(), 0, place.z()).rotate(rotation);
                    BlockPos end = new BlockPos(size - 1, 0, size - 1).rotate(rotation);
                    Place expected = new Place(size, to.getX() - Math.min(0, end.getX()), to.getZ() - Math.min(0, end.getZ()), 2);
                    helper.assertValueEqual(
                            ReservoirBlock.place(ReservoirBlock.with(block, place).rotate(rotation)), expected, place + " with " + rotation);
                }
                helper.assertValueEqual(
                        ReservoirBlock.place(ReservoirBlock.with(block, place).mirror(Mirror.FRONT_BACK)),
                        new Place(size, size - 1 - place.x(), place.z(), 2),
                        place + " in a mirror");
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void sprinklersWaterTheirField(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            BlockPos sprinkler = test.pos.offset(5, 1, 0);
            BlockPos crop = sprinkler.offset(-4, -1, 4);
            ResourceLocation sprinkled = ResourceLocation.fromNamespaceAndPath(GlutMod.ID, "sprinkled");
            test.add(test.pos.above(2));
            for (int x = 1; x < 5; x++) {
                test.piece(GlutMod.PIPE, test.pos.offset(x, 2, 0));
            }
            test.piece(GlutMod.PIPE, test.pos.offset(5, 2, 0));
            test.piece(GlutMod.SPRINKLER, sprinkler);
            test.pass(1);
            helper.assertFalse(test.runs(sprinkler), "runs without water");
            test.fill(test.pos.above(2), Fluids.WATER, 25);
            test.pass(200);
            helper.assertTrue(test.runs(sprinkler), "runs with water");
            helper.assertValueEqual(test.reservoir(test.pos.above(2)).water(), 15, "water after one round");
            helper.assertTrue(FarmlandWaterManager.hasBlockWaterTicket(test.session.level, crop.below()), "wet farmland");
            helper.assertFalse(FarmlandWaterManager.hasBlockWaterTicket(test.session.level, crop.below().west()), "farmland beside it");
            helper.assertTrue(ClimateApi.get().isActiveAt(test.session.level, crop, sprinkled), "crops as in the rain");
            helper.assertFalse(ClimateApi.get().isActiveAt(test.session.level, crop.west(), sprinkled), "crops beside it");

            test.session.set(sprinkler.below(), Blocks.REDSTONE_BLOCK);
            Networks.of(test.session.level).serve(test.session.level, sprinkler);
            helper.assertFalse(test.runs(sprinkler), "runs with redstone");
            helper.assertFalse(FarmlandWaterManager.hasBlockWaterTicket(test.session.level, crop.below()), "wet with redstone");
            test.session.set(sprinkler.below(), Blocks.AIR);
            test.pass(200);
            helper.assertTrue(test.runs(sprinkler), "runs again");
            test.pass(400);
            helper.assertFalse(test.runs(sprinkler), "runs when the reservoir is empty");

            test.fill(test.pos.above(2), Fluids.WATER, 1_000);
            test.pass(200);
            test.rain(true);
            test.pass(200);
            helper.assertFalse(test.runs(sprinkler), "runs in the rain");
            test.rain(false);
            test.pass(200);
            test.session.set(test.pos.offset(3, 2, 0), Blocks.AIR);
            test.pass(400); // it has already paid for the first half
            helper.assertFalse(test.runs(sprinkler), "runs without a pipe in between");
        }
        helper.succeed();
    }

    /** Only where the water comes out counts. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void waterOnlyFlowsDown(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            test.add(test.pos.above());
            test.fill(test.pos.above(), Fluids.WATER, 1_000);
            test.piece(GlutMod.PIPE, test.pos.offset(1, 1, 0));
            test.piece(GlutMod.SPRINKLER, test.pos.offset(2, 1, 0));
            test.pass(200);
            helper.assertFalse(test.runs(test.pos.offset(2, 1, 0)), "runs at the same height");
            test.piece(GlutMod.PIPE, test.pos.offset(1, 2, 0));
            test.piece(GlutMod.PIPE, test.pos.offset(1, 2, 1));
            test.piece(GlutMod.PIPE, test.pos.offset(1, 1, 1));
            test.piece(GlutMod.SPRINKLER, test.pos.offset(1, 0, 1));
            test.pass(200);
            helper.assertTrue(test.runs(test.pos.offset(1, 0, 1)), "runs one block lower, whatever is in between");
            helper.assertValueEqual(Networks.of(test.session.level).all().size(), 1, "networks, also with a loop");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void pipesFillCauldrons(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            BlockPos first = test.pos.offset(1, 0, 0);
            BlockPos second = test.pos.offset(2, 0, 0);
            test.add(test.pos.above());
            test.fill(test.pos.above(), Fluids.WATER, 5_000);
            test.session.set(first, Blocks.CAULDRON);
            test.session.set(second, Blocks.CAULDRON);
            test.piece(GlutMod.PIPE, first.above());
            test.piece(GlutMod.PIPE, second.above());
            test.pass(39);
            helper.assertTrue(test.session.state(first).is(Blocks.CAULDRON), "it takes its time");
            test.pass(3);
            test.pass(38);
            helper.assertValueEqual(test.reservoir(test.pos.above()).water(), 4_000, "one bucket after 80 ticks");
            test.pass(10);
            helper.assertTrue(
                    test.session.state(first).is(Blocks.WATER_CAULDRON) && test.session.state(second).is(Blocks.WATER_CAULDRON), "both are full");
            test.pass(400);
            helper.assertValueEqual(test.reservoir(test.pos.above()).water(), 3_000, "full ones take nothing more");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void sticksHoldEverySecondPipe(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            for (int x = 0; x < 4; x++) {
                test.session.set(test.pos.offset(x, -1, 0), Blocks.STONE);
                test.piece(GlutMod.PIPE, test.pos.offset(x, 0, 0));
            }
            List<BambooPipeBlock.Sticks> line = test.states(4, 1).subList(0, 4).stream()
                    .map(state -> state.getValue(BambooPipeBlock.STICKS))
                    .toList();
            helper.assertValueEqual(line.getFirst(), BambooPipeBlock.Sticks.BELOW, "sticks at the first end");
            helper.assertValueEqual(line.getLast(), BambooPipeBlock.Sticks.BELOW, "sticks at the last end");
            helper.assertTrue(line.get(1) != line.get(2), "sticks at one of the two in between: " + line);
            test.pass(1);
            helper.assertValueEqual(Networks.of(test.session.level).all().getFirst().ends.size(), 2, "open ends");

            BlockPos wall = test.pos.offset(0, 4, 0);
            test.session.set(wall.north(), Blocks.STONE);
            test.piece(GlutMod.PIPE, wall);
            BlockState leaning = test.session.state(wall);
            helper.assertValueEqual(leaning.getValue(BambooPipeBlock.STICKS), BambooPipeBlock.Sticks.NORTH, "sticks at a wall");
            helper.assertValueEqual(
                    leaning.rotate(Rotation.CLOCKWISE_90).getValue(BambooPipeBlock.STICKS), BambooPipeBlock.Sticks.EAST, "turned with it");
            test.piece(GlutMod.PIPE, wall.above());
            test.session.set(wall.above(2), Blocks.STONE);
            test.piece(GlutMod.PIPE, wall.above());
            helper.assertValueEqual(
                    test.session.state(wall.above()).getValue(BambooPipeBlock.STICKS), BambooPipeBlock.Sticks.ABOVE, "sticks below a ceiling");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void pipesGoThroughWalls(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            BlockPos wall = test.pos.offset(1, 2, 0);
            BlockPos sprinkler = test.pos.offset(2, 1, 0);
            var level = test.session.level;
            test.add(test.pos.above(2));
            test.fill(test.pos.above(2), Fluids.WATER, 5_000);
            test.piece(GlutMod.PIPE, wall);
            test.piece(GlutMod.PIPE, sprinkler.above());
            test.piece(GlutMod.SPRINKLER, sprinkler);
            for (Item no : List.of(Items.SAND, Items.CHEST, Items.GLOWSTONE, Items.REDSTONE_BLOCK, Items.TINTED_GLASS, Items.OAK_SLAB)) {
                test.session.click(wall, new ItemStack(no));
                helper.assertTrue(test.session.state(wall).is(GlutMod.PIPE.get()), "a pipe through " + no);
                test.session.set(wall.above(), Blocks.AIR);
            }
            test.session.set(wall.above(), Blocks.OAK_SLAB);
            test.session.click(wall, new ItemStack(Items.OAK_SLAB));
            helper.assertTrue(test.session.state(wall).is(GlutMod.PIPE.get()), "one slab beside another is no full block");
            test.session.set(wall.above(), Blocks.AIR);
            Map<Item, DeferredBlock<?>> walls = Map.of(
                    Items.BRICKS, GlutMod.PIPE_IN_WALL,
                    Items.BLUE_STAINED_GLASS, GlutMod.PIPE_IN_GLASS,
                    GlutMod.GREENHOUSE_GLASS_ITEM.get(), GlutMod.PIPE_IN_GREENHOUSE_GLASS);
            walls.forEach((item, block) -> {
                test.session.player.getInventory().clearContent();
                test.session.click(wall, new ItemStack(item, 2));
                helper.assertTrue(test.session.state(wall).is(block.get()), item + " makes " + test.session.state(wall));
                helper.assertValueEqual(test.session.player.getMainHandItem().getCount(), 1, "left of " + item);
                helper.assertValueEqual(PipeInWallBlock.wall(level, wall).getBlock().asItem(), item, "what it looks like");
                helper.assertValueEqual(test.session.state(wall).canOcclude(), item == Items.BRICKS, "solid as " + item);
                helper.assertValueEqual(
                        ClimateApi.get().hasGreenhouseRoof(level, wall.below(2)),
                        item == GlutMod.GREENHOUSE_GLASS_ITEM.get(),
                        "greenhouse below " + item);
                test.pass(400);
                helper.assertTrue(test.runs(sprinkler), "water goes through " + item);

                var saved = level.getBlockEntity(wall).saveWithFullMetadata(level.registryAccess());
                var loaded = (PipeInWallEntity) BlockEntity.loadStatic(wall, test.session.state(wall), saved, level.registryAccess());
                helper.assertValueEqual(loaded.wall(), PipeInWallBlock.wall(level, wall), "after loading");

                List<Item> drops = Block.getDrops(test.session.state(wall), level, wall, level.getBlockEntity(wall)).stream()
                        .map(ItemStack::getItem)
                        .toList();
                helper.assertValueEqual(drops, List.of(GlutMod.PIPE_ITEM.get(), item), "drops");

                boolean axe = item == Items.BRICKS;
                test.session.player.getInventory().clearContent();
                test.session.player.setShiftKeyDown(!axe);
                test.session.click(wall, axe ? new ItemStack(Items.IRON_AXE) : ItemStack.EMPTY);
                test.session.player.setShiftKeyDown(false);
                helper.assertTrue(test.session.state(wall).is(GlutMod.PIPE.get()), "a pipe again, without " + item);
                helper.assertValueEqual(test.session.player.getInventory().countItem(item), 1, "given back");
                test.pass(400);
                helper.assertTrue(test.runs(sprinkler), "water still flows without " + item);
            });
        }
        helper.succeed();
    }

    /** See {@link SprinklerBlockEntity.Joke}. Each rule of it. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void somebodyAlwaysAsks(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            BlockPos sprinkler = new ChunkPos(test.pos).getBlockAt(14, test.pos.getY() + 3, 8);
            for (BlockPos floor : BlockPos.betweenClosed(sprinkler.offset(-4, -4, -4), sprinkler.offset(4, -4, 4))) {
                test.session.set(floor.immutable(), Blocks.STONE);
            }
            test.piece(GlutMod.SPRINKLER, sprinkler);
            helper.assertTrue(test.tank(sprinkler) == null, "pipes find nothing before the first bucket");
            test.session.click(sprinkler, new ItemStack(Items.LAVA_BUCKET));
            helper.assertTrue(test.session.player.getMainHandItem().is(Items.BUCKET), "the bucket is empty");
            helper.assertTrue(test.tank(sprinkler) != null, "now they do");

            Mob pig = test.mob(EntityType.PIG, sprinkler.offset(-1, -3, 0));
            Mob villager = test.mob(EntityType.VILLAGER, sprinkler.offset(-2, -3, 0));
            Mob neighbour = test.mob(EntityType.PIG, sprinkler.offset(3, -3, 0));
            Mob covered = test.mob(EntityType.PIG, sprinkler.offset(-3, -3, 2));
            test.session.set(sprinkler.offset(-3, -1, 2), Blocks.STONE);
            Wolf dog = test.mob(EntityType.WOLF, sprinkler.offset(0, -3, 2));
            dog.tame(test.session.player);
            ArmorStand stand = new ArmorStand(test.session.level, sprinkler.getX() + 0.5, sprinkler.getY() - 3, sprinkler.getZ() + 1.5);
            test.session.level.addFreshEntity(stand);
            List<LivingEntity> spared = List.of(villager, neighbour, covered, dog, stand);
            List<Float> before = spared.stream().map(LivingEntity::getHealth).toList();
            test.session.level.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(true, test.session.level.getServer());
            test.look(sprinkler);
            helper.assertValueEqual(test.session.state(sprinkler).getValue(SprinklerBlock.FLOW), SprinklerBlock.Flow.LAVA, "flow");
            helper.assertValueEqual(pig.getHealth(), pig.getMaxHealth() - 1, "health of a pig");
            helper.assertFalse(pig.isOnFire(), "a burning pig");
            helper.assertValueEqual(spared.stream().map(LivingEntity::getHealth).toList(), before, "villager, next chunk, roof, pet, stand");
            helper.assertFalse(stand.isOnFire(), "a burning armour stand");

            test.session.level.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(false, test.session.level.getServer());
            test.look(sprinkler);
            helper.assertValueEqual(test.session.state(sprinkler).getValue(SprinklerBlock.FLOW), SprinklerBlock.Flow.NONE, "without fire");
            test.session.level.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(true, test.session.level.getServer());
            test.piece(GlutMod.PIPE, sprinkler.above());
            test.look(sprinkler);
            helper.assertValueEqual(test.session.state(sprinkler).getValue(SprinklerBlock.FLOW), SprinklerBlock.Flow.NONE, "with a pipe");
            helper.assertValueEqual(test.fill(sprinkler, Fluids.LAVA, 1_000), 0, "lava with a pipe");
            List.of(pig, villager, neighbour, covered, dog, stand).forEach(LivingEntity::discard);
        }
        helper.succeed();
    }

    /** Lava that waits must not keep the field wet. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void lavaDoesNotWater(GameTestHelper helper) {
        try (Rain test = new Rain(helper)) {
            BlockPos sprinkler = test.pos.offset(1, 0, 0);
            test.add(test.pos.above());
            test.fill(test.pos.above(), Fluids.WATER, 1_000);
            test.piece(GlutMod.SPRINKLER, sprinkler);
            test.piece(GlutMod.PIPE, sprinkler.above());
            test.pass(200);
            helper.assertTrue(FarmlandWaterManager.hasBlockWaterTicket(test.session.level, sprinkler.below(2)), "wet while it runs");
            test.session.level.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(false, test.session.level.getServer());
            test.session.set(sprinkler.above(), Blocks.AIR);
            test.piece(GlutMod.SPRINKLER, sprinkler);
            test.session.click(sprinkler, new ItemStack(Items.LAVA_BUCKET));
            test.look(sprinkler);
            helper.assertFalse(FarmlandWaterManager.hasBlockWaterTicket(test.session.level, sprinkler.below(2)), "wet with lava");
        }
        helper.succeed();
    }

    /** Each of them takes memory in every game. Redstone has 1,296, and walls have 324 for each kind. */
    @GameTest(template = TEMPLATE)
    public static void thereAreFewStates(GameTestHelper helper) {
        for (DeferredBlock<?> block : List.of(GlutMod.RESERVOIR, GlutMod.PIPE, GlutMod.SPRINKLER)) {
            int states = block.get().getStateDefinition().getPossibleStates().size();
            helper.assertTrue(states <= 1_600, BuiltInRegistries.BLOCK.getKey(block.get()) + " has " + states);
        }
        helper.succeed();
    }
}
