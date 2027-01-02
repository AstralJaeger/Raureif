package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.glut.platform.DeviceBlock.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Both devices are two blocks that come and go together, whatever happens to one of them. */
@GameTestHolder(GlutMod.ID)
@PrefixGameTestTemplate(false)
public final class TwoBlocksGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "two_blocks";

    private TwoBlocksGameTests() {}

    private static DeviceBlock[] blocks() {
        return new DeviceBlock[] {GlutMod.HEATER.get(), GlutMod.COOLER.get()};
    }

    /** Puts one there, filled with coal, and gives back the main block. */
    private static BlockPos place(DeviceSession session, DeviceBlock block, Direction look) {
        session.helper.assertTrue(session.place(block.asItem(), session.pos, look), "it must fit here");
        BlockPos main = block.placedFirst() == Part.MAIN ? session.pos : session.pos.relative(look);
        session.assertWhole(main, block, look.getOpposite(), "after placing, to the " + look);
        session.click(main, new ItemStack(Items.COAL, 5));
        session.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return main;
    }

    private static BlockPos second(DeviceSession session, DeviceBlock block, BlockPos main) {
        return main.relative(block.toSecond(session.state(main)));
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theyArePlacedTogether(GameTestHelper helper) {
        for (DeviceBlock block : blocks()) {
            for (Direction look : Direction.Plane.HORIZONTAL) {
                try (DeviceSession session = new DeviceSession(helper)) {
                    place(session, block, look);
                }
                try (DeviceSession session = new DeviceSession(helper)) {
                    BlockPos other = block == GlutMod.HEATER.get() ? session.pos.above() : session.pos.relative(look);
                    session.set(other, Blocks.STONE);
                    helper.assertFalse(session.place(block.asItem(), session.pos, look), "no room for the second block");
                    helper.assertTrue(session.state(session.pos).isAir(), "nothing is placed");
                    session.set(other, Blocks.SHORT_GRASS);
                    helper.assertTrue(session.place(block.asItem(), session.pos, look), "grass makes room");
                }
            }
        }
        helper.succeed();
    }

    /** One item and all fuel, no matter which half was hit. Nothing for bare hands and in Creative, except for the fuel. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void breakingOneBreaksBoth(GameTestHelper helper) {
        for (DeviceBlock block : blocks()) {
            for (boolean hitMain : new boolean[] {true, false}) {
                for (int way = 0; way < 3; way++) {
                    try (DeviceSession session = new DeviceSession(helper)) {
                        BlockPos main = place(session, block, Direction.EAST);
                        BlockPos second = second(session, block, main);
                        session.mode(way == 2 ? GameType.CREATIVE : GameType.SURVIVAL);
                        session.player.setItemInHand(
                                InteractionHand.MAIN_HAND, way == 0 ? new ItemStack(Items.IRON_PICKAXE) : ItemStack.EMPTY);
                        session.player.gameMode.destroyBlock(hitMain ? main : second);
                        String what = block + ", main " + hitMain + ", way " + way;
                        helper.assertTrue(session.state(main).isAir() && session.state(second).isAir(), "both are gone, " + what);
                        helper.assertValueEqual(session.drops(block.asItem()), way == 0 ? 1 : 0, "devices, " + what);
                        helper.assertValueEqual(session.drops(Items.COAL), 5, "coal, " + what);
                    }
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void nothingLeavesHalfADevice(GameTestHelper helper) {
        for (DeviceBlock block : blocks()) {
            for (boolean hitMain : new boolean[] {true, false}) {
                try (DeviceSession session = new DeviceSession(helper)) {
                    BlockPos main = place(session, block, Direction.EAST);
                    BlockPos second = second(session, block, main);
                    String what = block + ", main " + hitMain;
                    for (BlockPos each : new BlockPos[] {main, second}) {
                        BlockState state = session.state(each);
                        helper.assertFalse(state.canBeReplaced(Fluids.WATER), "water washes nothing away, " + what);
                        for (Direction side : Direction.values()) {
                            helper.assertFalse(
                                    PistonBaseBlock.isPushable(state, session.level, each, side, true, side), "pistons, " + what);
                        }
                    }
                    session.set(hitMain ? main : second, Blocks.STONE); // as with /setblock
                    session.level.updateNeighborsAt(hitMain ? main : second, Blocks.STONE);
                    Blocks.STONE.defaultBlockState().updateNeighbourShapes(session.level, hitMain ? main : second, 3);
                    helper.assertTrue(session.state(hitMain ? second : main).isAir(), "the other half, " + what);
                    helper.assertValueEqual(session.drops(Items.COAL), 5, "coal, " + what);
                }
            }
            try (DeviceSession session = new DeviceSession(helper)) {
                BlockPos main = place(session, block, Direction.EAST);
                BlockPos second = second(session, block, main);
                session.level.explode(null, second.getX() + 0.5, second.getY() + 1.5, second.getZ() + 0.5, 4, Level.ExplosionInteraction.BLOCK);
                helper.assertTrue(
                        session.state(main).isAir() && session.state(second).isAir(), "both are gone after an explosion, " + block);
                helper.assertTrue(session.drops(block.asItem()) <= 1, "not two of them, " + block);
            }
        }
        helper.succeed();
    }

    /** As for a house of the world or a schematic, also turned around. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void structuresKeepThem(GameTestHelper helper) {
        for (DeviceBlock block : blocks()) {
            for (Rotation rotation : Rotation.values()) {
                try (DeviceSession session = new DeviceSession(helper)) {
                    BlockPos main = place(session, block, Direction.EAST);
                    StructureTemplate template = new StructureTemplate();
                    template.fillFromWorld(session.level, session.pos.offset(-1, 0, -1), new BlockPos(3, 2, 3), false, null);
                    BlockPos origin = session.pos.above(6);
                    for (BlockPos each : BlockPos.betweenClosed(origin.offset(-4, 0, -4), origin.offset(4, 2, 4))) {
                        session.set(each, Blocks.AIR);
                    }
                    template.placeInWorld(
                            session.level,
                            origin,
                            origin,
                            new StructurePlaceSettings().setRotation(rotation),
                            session.level.random,
                            3);
                    BlockPos placed = origin.offset(StructureTemplate.transform(
                            main.subtract(session.pos.offset(-1, 0, -1)),
                            Mirror.NONE,
                            rotation,
                            BlockPos.ZERO));
                    session.assertWhole(placed, block, rotation.rotate(Direction.WEST), "from a structure, " + rotation);
                    helper.assertValueEqual(
                            session.device(placed).fuel.getStackInSlot(0).getCount(), 5, "its fuel, " + rotation);
                }
            }
        }
        helper.succeed();
    }
}
