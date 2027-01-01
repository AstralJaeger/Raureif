package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

/** The rules for roofs and heat, with a raft instead of a contraption. Those with real ones are in the project packtest. */
@GameTestHolder(BrueckeCreateMod.ID)
@PrefixGameTestTemplate(false)
public final class AboardGameTests {
    private static final String TEMPLATE = "empty";
    private static final BlockState PLANKS = Blocks.OAK_PLANKS.defaultBlockState();
    private static final BlockState CAMPFIRE = Blocks.CAMPFIRE.defaultBlockState();

    private static final Predicate<BlockPos> NO_WORLD = pos -> false;

    private AboardGameTests() {}

    /** Or the log would call it newer, or stay silent about a version that nobody has tested. */
    @GameTest(template = TEMPLATE)
    public static void testedVersionIsTheOneHere(GameTestHelper helper) {
        var mods = ModList.get();
        helper.assertValueEqual(
                BrueckeCreateMod.testedVersion(mods.getModContainerById(BrueckeCreateMod.ID).orElseThrow()),
                mods.getModContainerById("create").orElseThrow().getModInfo().getVersion().toString(),
                "version");
        helper.succeed();
    }

    /** Somewhere in the world, with an origin of its own. */
    private static class Raft implements MovingBlocks {
        final Map<BlockPos, BlockState> blocks = new HashMap<>();
        final HotBlocks hot = new HotBlocks();
        final Vec3 origin;
        final Set<BlockPos> hidden = new HashSet<>();
        Vec3 motion = Vec3.ZERO;
        int timesAsked;

        /** From the world into the raft, around its origin. */
        UnaryOperator<Vec3> rotation = UnaryOperator.identity();

        /** With a floor of planks from -3 to 3. */
        Raft(double x, double y, double z) {
            origin = new Vec3(x, y, z);
            for (BlockPos pos : BlockPos.betweenClosed(-3, 0, -3, 3, 0, 3)) {
                blocks.put(pos.immutable(), PLANKS);
            }
        }

        Raft with(int x, int y, int z, BlockState state) {
            blocks.put(new BlockPos(x, y, z), state);
            return this;
        }

        /** Somebody who stands on the raft, in the coordinates of the raft while it is not rotated. */
        Aboard at(double x, double y, double z) {
            return look(this, origin.add(x, y, z), 0);
        }

        @Override
        @Nullable
        public BlockState at(BlockPos local) {
            timesAsked++;
            return blocks.get(local);
        }

        @Override
        public boolean isHidden(BlockPos local) {
            return hidden.contains(local);
        }

        @Override
        public Set<BlockPos> positions() {
            return blocks.keySet();
        }

        @Override
        public Vec3 toLocal(Vec3 world) {
            return rotation.apply(world.subtract(origin));
        }

        @Override
        public Vec3 motionAt(Vec3 world) {
            return motion;
        }

        @Override
        public AABB box() {
            AABB all = new AABB(BlockPos.ZERO);
            for (BlockPos pos : blocks.keySet()) {
                all = all.minmax(new AABB(pos));
            }
            return MovingBlocks.boxAround(origin.add(0.5, 0.5, 0.5), all);
        }

        @Override
        public HotBlocks hot() {
            return hot;
        }
    }

    private static Aboard look(Raft raft, Vec3 feet, int lag) {
        return Aboard.look(List.of(raft), feet, false, lag, NO_WORLD, 0);
    }

    private static void assertAboard(GameTestHelper helper, Aboard aboard, boolean roof, boolean heat, String what) {
        helper.assertValueEqual(aboard, new Aboard(roof, heat), what);
    }

    /** What stops rain in the world is a roof, at any height. */
    @GameTest(template = TEMPLATE)
    public static void roofsAreThoseOfTheWorld(GameTestHelper helper) {
        for (Block block : List.of(
                Blocks.GLASS, Blocks.OAK_LEAVES, Blocks.STONE_SLAB, Blocks.OAK_TRAPDOOR, Blocks.OAK_PLANKS, Blocks.WHITE_CARPET,
                Blocks.TORCH, Blocks.RAIL, Blocks.OAK_FENCE)) {
            // The game itself is asked, so this cannot differ from what counts in the world.
            BlockPos pos = helper.absolutePos(BlockPos.ZERO).above(60);
            helper.getLevel().setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            boolean expected = ClimateApi.get().isSheltered(helper.getLevel(), pos.below(5));
            helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            for (int y : new int[] {2, 3, 11}) {
                Raft raft = new Raft(100.3, 70.6, -20.2).with(1, y, 1, block.defaultBlockState());
                assertAboard(helper, raft.at(1.5, 1, 1.5), expected, false, block + " at height " + y);
                assertAboard(helper, raft.at(0.5, 1, 1.5), false, false, "beside " + block);
            }
        }
        Raft raft = new Raft(0, 100, 0).with(0, 1, 0, Blocks.OAK_SLAB.defaultBlockState()).with(1, 2, 0, PLANKS);
        assertAboard(helper, raft.at(0.5, 1.5, 0.5), false, false, "a slab at the feet");
        raft.with(0, 1, 0, Blocks.OAK_TRAPDOOR.defaultBlockState());
        assertAboard(helper, raft.at(0.5, 1.19, 0.5), false, false, "a trapdoor at the feet");
        helper.assertFalse(new Raft(0, 100, 0).at(0.5, 1, 0.5).roof(), "the floor");
        helper.succeed();
    }

    /** A train that passes does not change anything for somebody beside it. */
    @GameTest(template = TEMPLATE)
    public static void onlyForSomebodyOnIt(GameTestHelper helper) {
        Raft raft = new Raft(0, 100, 0);
        for (BlockPos pos : BlockPos.betweenClosed(-6, 5, -6, 6, 5, 6)) {
            raft.with(pos.getX(), 5, pos.getZ(), PLANKS);
        }
        raft.with(0, 1, 0, CAMPFIRE);
        assertAboard(helper, raft.at(2.5, 1, 0.5), true, true, "on the floor");
        assertAboard(helper, raft.at(2.5, 2.25, 0.5), true, true, "at the top of a jump");
        assertAboard(helper, raft.at(5.5, 1, 0.5), false, false, "beside it, below its roof and next to its fire");
        assertAboard(helper, raft.at(2.5, -2, 0.5), false, false, "below it");
        helper.assertValueEqual(
                Aboard.look(List.of(raft), raft.origin.add(5.5, 1, 0.5), true, 0, NO_WORLD, 0), new Aboard(true, true), "in a seat without a floor");
        helper.assertValueEqual(Aboard.look(List.of(), raft.origin, true, 0, NO_WORLD, 0), new Aboard(false, false), "without any");
        helper.succeed();
    }

    /** Whoever stands on a bridge is not on the train below it. */
    @GameTest(template = TEMPLATE)
    public static void theGroundComesFirst(GameTestHelper helper) {
        Raft train = new Raft(0, 100, 0).with(1, 1, 0, CAMPFIRE);
        Predicate<BlockPos> bridge = pos -> pos.getY() == 101;
        Predicate<BlockPos> ground = pos -> pos.getY() <= 99;
        Vec3 onBridge = new Vec3(0.5, 102, 0.5);
        helper.assertValueEqual(Aboard.look(List.of(train), onBridge, false, 0, bridge, 0), new Aboard(false, false), "on a bridge");
        helper.assertValueEqual(
                Aboard.look(List.of(train), onBridge, false, 0, NO_WORLD, 0), new Aboard(false, true), "the same height in a jump on the train");
        helper.assertValueEqual(
                Aboard.look(List.of(train), new Vec3(0.5, 101, 0.5), false, 0, ground, 0), new Aboard(false, true), "on a train just above the ground");
        helper.succeed();
    }

    /** 8 blocks in a straight line, walls do not matter, and only while it is lit. */
    @GameTest(template = TEMPLATE)
    public static void heatIsThatOfTheWorld(GameTestHelper helper) {
        for (int[] place : new int[][] {{8, 1, 0, 1}, {9, 1, 0, 0}, {5, 1, 6, 1}, {6, 1, 6, 0}, {0, 9, 0, 1}, {0, 10, 0, 0}}) {
            Raft raft = new Raft(0.7, 100.2, 0.1).with(place[0], place[1], place[2], CAMPFIRE);
            helper.assertValueEqual(
                    raft.at(0.5, 1, 0.5).heat(), place[3] == 1, "a campfire at " + new BlockPos(place[0], place[1], place[2]));
        }
        Raft raft = new Raft(0, 100, 0).with(2, 1, 0, CAMPFIRE.setValue(CampfireBlock.LIT, false));
        assertAboard(helper, raft.at(0.5, 1, 0.5), false, false, "a campfire that is out");
        raft.with(2, 1, 0, CAMPFIRE);
        assertAboard(helper, raft.at(0.5, 1, 0.5), false, true, "at once when somebody lights it");
        raft.with(2, 1, 0, CAMPFIRE.setValue(CampfireBlock.LIT, false));
        assertAboard(helper, raft.at(0.5, 1, 0.5), false, false, "at once when it goes out");
        helper.succeed();
    }

    /** A large structure is not searched again and again. */
    @GameTest(template = TEMPLATE)
    public static void allBlocksAreOnlyLookedAtOnceAMinute(GameTestHelper helper) {
        Raft raft = new Raft(0, 100, 0);
        int[] all = {0};
        Raft counting = new Raft(0, 100, 0) {
            @Override
            public Set<BlockPos> positions() {
                Set<BlockPos> positions = blocks.keySet();
                return new AbstractSet<>() {
                    @Override
                    public Iterator<BlockPos> iterator() {
                        all[0]++;
                        return positions.iterator();
                    }

                    @Override
                    public int size() {
                        return positions.size();
                    }
                };
            }
        };
        Vec3 feet = raft.origin.add(0.5, 1, 0.5);
        for (int tick = 0; tick < HotBlocks.KEEP; tick += 20) {
            Aboard.look(List.of(counting), feet, false, 0, NO_WORLD, 5_000 + tick);
        }
        helper.assertValueEqual(all[0], 1, "searches in a minute");
        // As many blocks as before, so only the time says that it has to look again.
        counting.with(3, 0, 3, CAMPFIRE);
        helper.assertTrue(Aboard.look(List.of(counting), feet, false, 0, NO_WORLD, 5_000 + HotBlocks.KEEP).heat(), "another block, a minute later");
        counting.with(-3, 1, 3, CAMPFIRE);
        Aboard.look(List.of(counting), feet, false, 0, NO_WORLD, 5_001 + HotBlocks.KEEP);
        helper.assertValueEqual(all[0], 3, "searches after a new block");
        Aboard.look(List.of(counting), feet, false, 0, NO_WORLD, 10);
        helper.assertValueEqual(all[0], 4, "searches after the clock was put back");
        helper.succeed();
    }

    /** A wagon on a slope or a wheel: up is up in the world, whatever the structure thinks. */
    @GameTest(template = TEMPLATE)
    public static void upIsUpInTheWorld(GameTestHelper helper) {
        // A quarter around the axis z, so that x of the raft is up.
        Raft wheel = new Raft(0, 100, 0);
        wheel.rotation = pos -> new Vec3(pos.y, -pos.x, pos.z);
        wheel.blocks.clear();
        wheel.with(-1, -1, 0, PLANKS).with(4, -1, 0, PLANKS).with(-1, 5, 0, PLANKS);
        assertAboard(helper, look(wheel, new Vec3(0.5, 100, 0.5), 0), true, false, "in a rotated structure");
        wheel.blocks.remove(new BlockPos(4, -1, 0));
        assertAboard(helper, look(wheel, new Vec3(0.5, 100, 0.5), 0), false, false, "what is up in the structure is beside in the world");
        // Half of a right angle around the axis z.
        double half = Math.sqrt(0.5);
        Raft slope = new Raft(0, 100, 0);
        slope.rotation = pos -> new Vec3((pos.x + pos.y) * half, (pos.y - pos.x) * half, pos.z);
        for (int x = -3; x <= 12; x++) {
            for (int z = -3; z <= 3; z++) {
                slope.with(x, 0, z, PLANKS).with(x, 5, z, Blocks.GLASS.defaultBlockState());
            }
        }
        assertAboard(helper, look(slope, new Vec3(0, 101.5, 0.5), 0), true, false, "in a wagon on a slope");
        // Its upper end is higher than any block of it would be on flat land.
        assertAboard(helper, look(slope, new Vec3(4.45, 106.15, 0.5), 0), true, false, "at the upper end of a wagon on a slope");
        assertAboard(helper, look(slope, new Vec3(6.36, 104.24, 0.5), 0), false, false, "below that end");
        helper.succeed();
    }

    /** The server knows the place of a standing player a bit too late, and the train is further by then. */
    @GameTest(template = TEMPLATE)
    public static void fastTrainsDoNotLeaveTheirPassengers(GameTestHelper helper) {
        Raft wagon = new Raft(0, 100, 0);
        for (BlockPos pos : BlockPos.betweenClosed(-3, 4, -3, 3, 4, 3)) {
            wagon.with(pos.getX(), 4, pos.getZ(), PLANKS);
        }
        wagon.with(3, 1, 0, CAMPFIRE);
        wagon.motion = new Vec3(1.4, 0, 0);
        Vec3 late = new Vec3(0.5 - 1.4 * 5, 101, 0.5);
        assertAboard(helper, look(wagon, late, 0), false, false, "where the server believes the player to be");
        assertAboard(helper, look(wagon, late, 5), true, true, "with the way since then");
        assertAboard(helper, look(wagon, new Vec3(0.5 + 1.4 * 5, 101, 0.5), 5), false, false, "in front of the train");
        assertAboard(helper, look(wagon, new Vec3(0.5 - 1.4 * 9, 101, 0.5), 5), false, false, "far behind it");
        wagon.motion = new Vec3(2, 0, 0); // with fuel
        assertAboard(helper, look(wagon, new Vec3(0.5 - 2 * 10, 101, 0.5), 10), true, true, "with fuel and a slow connection");
        wagon.motion = new Vec3(4, 0, 0); // somebody has changed the settings of Create
        assertAboard(helper, look(wagon, new Vec3(0.5 - 4 * 5, 101, 0.5), 10), true, true, "as far as it looks");
        helper.assertValueEqual(
                List.of(Aboard.lag(0), Aboard.lag(100), Aboard.lag(5_000), Aboard.lag(-1)), List.of(5, 7, 10, 5), "ticks");
        helper.succeed();
    }

    /** An open lift is open, although the server still believes the player to be below its floor. */
    @GameTest(template = TEMPLATE)
    public static void anOpenLiftHasNoRoof(GameTestHelper helper) {
        for (double speed : new double[] {0.1, 0.3, 0.49, -0.1, -0.49}) {
            for (int lag : new int[] {5, 10}) {
                for (int layers = 1; layers <= 2; layers++) {
                    Raft lift = new Raft(0, 100, 0);
                    if (layers == 2) {
                        for (BlockPos pos : BlockPos.betweenClosed(-3, -1, -3, 3, -1, 3)) {
                            lift.with(pos.getX(), -1, pos.getZ(), PLANKS);
                        }
                    }
                    lift.motion = new Vec3(0, speed, 0);
                    String what = "a lift with " + layers + " layers at " + speed + ", " + lag + " ticks late";
                    // Each time that the connection really needs
                    for (int late = 0; late <= lag; late++) {
                        Vec3 feet = new Vec3(0.5, 101 - speed * late, 0.5);
                        assertAboard(helper, look(lift, feet, lag), false, false, "open, " + what + ", really " + late);
                        lift.with(0, 4, 0, PLANKS);
                        assertAboard(helper, look(lift, feet, lag), true, false, "with a roof, " + what + ", really " + late);
                        lift.blocks.remove(new BlockPos(0, 4, 0));
                    }
                }
            }
        }
        // Places are never exact.
        Raft raft = new Raft(0, 100, 0).with(0, 4, 0, PLANKS);
        for (double y : new double[] {0.8, 0.999, 1.001}) {
            assertAboard(helper, raft.at(0.5, y, 0.5), true, false, "with the feet at " + y);
        }
        helper.succeed();
    }

    /** A windmill at the other end of the world can turn as fast as it wants. */
    @GameTest(template = TEMPLATE)
    public static void farStructuresCostNothing(GameTestHelper helper) {
        Raft mill = new Raft(0, 100, 0);
        mill.motion = new Vec3(130, 0, 0);
        helper.assertValueEqual(Aboard.look(List.of(mill), new Vec3(200, 101, 0), false, 5, NO_WORLD, 0), new Aboard(false, false), "far away");
        helper.assertValueEqual(mill.timesAsked, 0, "blocks looked at far away");
        Aboard.look(List.of(mill), new Vec3(20, 101, 0), false, 5, NO_WORLD, 0);
        helper.assertTrue(mill.timesAsked < 200, "blocks looked at beside a fast mill: " + mill.timesAsked);
        helper.succeed();
    }

    /** As a damaged file could have it. Without a limit, the server would look for a roof for ever. */
    @GameTest(template = TEMPLATE)
    public static void aSizeWithoutEndEnds(GameTestHelper helper) {
        for (double top : new double[] {1e30, Double.POSITIVE_INFINITY, Double.NaN}) {
            Raft endless = new Raft(0, 100, 0) {
                @Override
                public AABB box() {
                    AABB box = super.box();
                    return new AABB(box.minX, box.minY, box.minZ, box.maxX, top, box.maxZ);
                }
            };
            assertAboard(helper, endless.at(0.5, 1, 0.5), false, false, "in a structure up to " + top);
            helper.assertTrue(endless.timesAsked < 5_000, "blocks looked at up to " + top + ": " + endless.timesAsked);
        }
        helper.succeed();
    }

    /** While a train goes through a portal, all of it exists on both sides, but only a part can be seen. */
    @GameTest(template = TEMPLATE)
    public static void hiddenBlocksDoNotCount(GameTestHelper helper) {
        Raft wagon = new Raft(0, 100, 0).with(0, 4, 0, PLANKS).with(3, 1, 0, CAMPFIRE);
        wagon.hidden.addAll(List.of(new BlockPos(0, 4, 0), new BlockPos(3, 1, 0)));
        assertAboard(helper, wagon.at(0.5, 1, 0.5), false, false, "with a hidden roof and fire");
        wagon.hidden.clear();
        assertAboard(helper, wagon.at(0.5, 1, 0.5), true, true, "as soon as they are there");
        wagon.hidden.addAll(wagon.blocks.keySet());
        assertAboard(helper, wagon.at(0.5, 1, 0.5), false, false, "in the part that is still on the other side");
        helper.succeed();
    }

    /** The fire in the engine also warms the front of the next wagon, and a roof of the one above another counts too. */
    @GameTest(template = TEMPLATE)
    public static void allStructuresAroundCount(GameTestHelper helper) {
        Raft wagon = new Raft(0, 100, 0);
        Raft engine = new Raft(8, 100, 0).with(-3, 1, 0, CAMPFIRE);
        Raft crane = new Raft(0, 108, 0);
        Vec3 feet = new Vec3(0.5, 101, 0.5);
        helper.assertValueEqual(Aboard.look(List.of(wagon), feet, false, 0, NO_WORLD, 0), new Aboard(false, false), "the wagon alone");
        helper.assertValueEqual(Aboard.look(List.of(wagon, engine), feet, false, 0, NO_WORLD, 0), new Aboard(false, true), "with an engine");
        helper.assertValueEqual(Aboard.look(List.of(crane, wagon), feet, false, 0, NO_WORLD, 0), new Aboard(true, false), "below a crane");
        helper.assertValueEqual(Aboard.look(List.of(crane), feet, false, 0, NO_WORLD, 0), new Aboard(false, false), "only below a crane");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void textsAreComplete(GameTestHelper helper) throws IOException {
        List<Set<String>> keys = new ArrayList<>();
        for (String language : List.of("en_us", "de_de")) {
            try (var file = new InputStreamReader(
                    BrueckeCreateMod.class.getResourceAsStream("/assets/" + BrueckeCreateMod.ID + "/lang/" + language + ".json"),
                    StandardCharsets.UTF_8)) {
                keys.add(JsonParser.parseReader(file).getAsJsonObject().keySet());
            }
        }
        String prefix = BrueckeCreateMod.ID + ".configuration.";
        helper.assertValueEqual(
                keys.get(0),
                Set.of(
                        prefix + "contraptions",
                        prefix + "shelter",
                        prefix + "shelter.tooltip",
                        "fml.menu.mods.info.description." + BrueckeCreateMod.ID),
                "texts");
        helper.assertValueEqual(keys.get(1), keys.get(0), "German texts");
        helper.assertValueEqual(
                ModList.get().getModContainerById(BrueckeCreateMod.ID).orElseThrow().getModInfo().getDisplayName(),
                "Raureif: Br\u00fccke Create",
                "name with its umlaut");
        helper.succeed();
    }
}
