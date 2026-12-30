package io.github.astraljaeger.raureif.zeit.platform;

import java.util.Collection;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** Compares two blocks in everything that a building or a machine could depend on, in all of their states. */
@SuppressWarnings("deprecation") // the game itself asks blocks in this way
final class SameBlock {
    /** Mossy stone brick slabs break 1.33 times as fast as others in the game itself. */
    private static final float MOST_TIMES = 2;

    private static final EmptyBlockGetter NOWHERE = EmptyBlockGetter.INSTANCE;
    private static final BlockPos ZERO = BlockPos.ZERO;

    private SameBlock() {}

    /** Something that must be equal, by its name in the log. */
    private record Trait(String name, Function<BlockState, Object> of) {}

    private static final Trait[] TRAITS = {
        new Trait("light that it gives", state -> state.getLightEmission(NOWHERE, ZERO)),
        new Trait("light that it stops", state -> state.getLightBlock(NOWHERE, ZERO)),
        new Trait("way for light from the sky", state -> state.propagatesSkylightDown(NOWHERE, ZERO)),
        new Trait("shape for light", BlockState::useShapeForLightOcclusion),
        new Trait("opaque sides", BlockState::canOcclude),
        new Trait("redstone signal", BlockState::isSignalSource),
        new Trait("comparator signal", BlockState::hasAnalogOutputSignal),
        new Trait("conduction of redstone", state -> state.isRedstoneConductor(NOWHERE, ZERO)),
        new Trait("reaction to pistons", BlockState::getPistonPushReaction),
        new Trait("random changes", BlockState::isRandomlyTicking),
        new Trait("right tool", BlockState::requiresCorrectToolForDrops),
        new Trait("solidity", BlockState::blocksMotion),
        new Trait("replacing", BlockState::canBeReplaced),
        new Trait("burning", BlockState::ignitedByLava),
        new Trait("fluid", BlockState::getFluidState),
        new Trait("friction", state -> state.getBlock().getFriction()),
        new Trait("speed", state -> state.getBlock().getSpeedFactor()),
        new Trait("jumping", state -> state.getBlock().getJumpFactor()),
        new Trait("note", BlockState::instrument),
    };

    /** Shapes are compared by what they fill, because equal ones can be different objects. */
    private record Form(String name, Function<BlockState, VoxelShape> of) {}

    private static final Form[] FORMS = {
        new Form("shape", state -> state.getShape(NOWHERE, ZERO, CollisionContext.empty())),
        new Form("collision", state -> state.getCollisionShape(NOWHERE, ZERO, CollisionContext.empty())),
        new Form("support", state -> state.getBlockSupportShape(NOWHERE, ZERO)),
        new Form("hidden sides", state -> state.getOcclusionShape(NOWHERE, ZERO)),
    };

    /** The first thing that is different, in words for the log, or null. */
    @Nullable
    static String difference(Block from, Block to) {
        try {
            return compare(from, to);
        } catch (RuntimeException | LinkageError e) {
            return "one of them cannot be read outside of a world (" + e + ")"; // some blocks of mods expect more
        }
    }

    @Nullable
    private static String compare(Block from, Block to) {
        if (from == to) {
            return "it is the same block";
        }
        if (to instanceof InfestedBlock || from instanceof InfestedBlock) {
            return "infested blocks are never changed or made";
        }
        if (from instanceof FallingBlock || to instanceof FallingBlock) {
            return "blocks that can fall do so when they change";
        }
        if (from instanceof DropExperienceBlock || to instanceof DropExperienceBlock) {
            return "ores are never changed or made";
        }
        Collection<Property<?>> properties = from.getStateDefinition().getProperties();
        if (!Set.copyOf(properties).equals(Set.copyOf(to.getStateDefinition().getProperties()))) {
            return "they have different properties";
        }
        if (!isClose(from.getExplosionResistance(), to.getExplosionResistance())) {
            return "they differ too much in: resistance to explosions";
        }
        for (BlockState before : from.getStateDefinition().getPossibleStates()) {
            BlockState after = AgingBlocks.change(before, to);
            if (before.hasBlockEntity() || after.hasBlockEntity()) {
                return "blocks with a block entity are never changed or made";
            }
            if (!isClose(before.getDestroySpeed(NOWHERE, ZERO), after.getDestroySpeed(NOWHERE, ZERO))) {
                return "they differ too much in: hardness";
            }
            for (Trait trait : TRAITS) {
                if (!trait.of.apply(before).equals(trait.of.apply(after))) {
                    return "they differ in: " + trait.name;
                }
            }
            for (Form form : FORMS) {
                if (Shapes.joinIsNotEmpty(form.of.apply(before), form.of.apply(after), BooleanOp.NOT_SAME)) {
                    return "they differ in: " + form.name;
                }
            }
            for (Direction side : Direction.values()) {
                if (before.isFaceSturdy(NOWHERE, ZERO, side) != after.isFaceSturdy(NOWHERE, ZERO, side)) {
                    return "they differ in: sides that carry something";
                }
            }
        }
        return null;
    }

    /** Below 0, a block cannot be broken at all. */
    private static boolean isClose(float one, float other) {
        return one == other
                || one > 0 && other > 0 && Math.max(one, other) <= MOST_TIMES * Math.min(one, other);
    }
}
