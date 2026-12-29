package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.wasser.api.WaterSourceFormedEvent;
import io.github.astraljaeger.raureif.wasser.platform.WaterRules.Answer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

/**
 * Notices what flowing water really does: each source that has formed costs one, and water that got none waits for it. Public
 * only because the mixin runs inside a class of the game.
 */
public final class SourceCount {
    /** Whether something was denied while the water that ticks now has looked around. Only used on the server thread. */
    private static boolean denied;

    private SourceCount() {}

    /** Called by the mixin instead of a tick of water. */
    public static void whileTicking(LevelAccessor accessor, BlockPos pos, Runnable tick) {
        if (!(accessor instanceof ServerLevel level) || !WaterRules.INSTANCE.isOn()) {
            tick.run();
            return;
        }
        boolean before = denied;
        denied = false;
        try {
            tick.run();
            if (denied) {
                await(level, pos);
            }
        } finally {
            denied = before;
        }
    }

    static void onDenied() {
        denied = true;
    }

    /** Called by the mixin instead of each change of a block by flowing water, also if it fills a block with water. */
    public static boolean whileSetting(LevelAccessor accessor, BlockPos pos, BooleanSupplier change) {
        if (!(accessor instanceof ServerLevel level) || !WaterRules.INSTANCE.isOn() || WaterRules.isSource(level, pos)) {
            return change.getAsBoolean();
        }
        boolean result = change.getAsBoolean();
        // Something may have prevented or replaced it, so only the result counts.
        if (WaterRules.isSource(level, pos)) {
            onFormed(level, pos.immutable());
        }
        return result;
    }

    private static void onFormed(ServerLevel level, BlockPos pos) {
        BlockPos payer = null;
        Answer best = Answer.EMPTY;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(side);
            if (feeds(level, next, pos, side)) {
                Answer answer = WaterRules.INSTANCE.askWithout(level, next, pos);
                // Another source of the same tick can have taken the last water. Then this one is still not free.
                if (payer == null || answer.compareTo(best) < 0) {
                    payer = next;
                    best = answer;
                }
            }
        }
        boolean free = payer == null || best == Answer.FREE || Boolean.TRUE.equals(WaterRules.isLarge(level, payer, pos));
        if (!free) {
            WaterRules.pay(level, level.getChunkAt(payer));
        }
        NeoForge.EVENT_BUS.post(new WaterSourceFormedEvent(level, pos, free));
    }

    /** Whether a source stands beside a position and is not cut off by the shape of a block, such as a slab. */
    private static boolean feeds(ServerLevel level, BlockPos source, BlockPos pos, Direction side) {
        if (level.getChunkSource().getChunkNow(source.getX() >> 4, source.getZ() >> 4) == null) {
            return false;
        }
        BlockState state = level.getBlockState(source);
        FluidState fluid = state.getFluidState();
        return fluid.isSource()
                && fluid.is(WaterRules.LIMITED)
                && fluid.getType() instanceof FlowingFluid type
                && type.canPassThroughWall(side, level, pos, level.getBlockState(pos), source, state);
    }

    /** Whether water at this position waits for a source, as in a hole of a pond. */
    static boolean isHole(ServerLevel level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        return !fluid.isSource() && fluid.is(WaterRules.LIMITED) && countFeeding(level, pos) >= 2;
    }

    private static int countFeeding(ServerLevel level, BlockPos pos) {
        int count = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (feeds(level, pos.relative(side), pos, side)) {
                count++;
            }
        }
        return count;
    }

    /** The sources from which another one could form at a position. The game needs two. */
    static List<BlockPos> feeding(ServerLevel level, BlockPos pos) {
        List<BlockPos> sources = new ArrayList<>(4);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = pos.relative(side);
            if (feeds(level, next, pos, side)) {
                sources.add(next);
            }
        }
        return sources;
    }

    /**
     * The game only looks at this water again if something beside it changes. So it is remembered, and gets another tick when
     * there is water again. That tick then follows the rule of the game, whatever is there by that time.
     */
    private static void await(ServerLevel level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        if (!fluid.is(WaterRules.LIMITED)) {
            return;
        }
        BlockPos hole = fluid.isSource() ? emptyBlockBeside(level, pos) : isHole(level, pos) ? pos : null;
        if (hole == null) {
            return;
        }
        // Only a source that would feed it can tell what it waits for. The water has also looked at others further away.
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos source = hole.relative(side);
            if (!feeds(level, source, hole, side)) {
                continue;
            }
            Answer answer = WaterRules.INSTANCE.ask(level, source);
            if (answer == Answer.UNKNOWN) {
                level.scheduleTick(pos, fluid.getType(), fluid.getType().getTickDelay(level));
                return;
            }
            if (answer == Answer.EMPTY) {
                WaitingWater.of(level).await(level, source, pos);
                return;
            }
        }
    }

    /** A block that water could fill, such as a slab. Only a source can do that, so nothing flows in before. */
    @Nullable
    private static BlockPos emptyBlockBeside(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (side == Direction.UP) {
                continue;
            }
            BlockPos next = pos.relative(side);
            if (level.isLoaded(next)) {
                BlockState state = level.getBlockState(next);
                if (state.getBlock() instanceof LiquidBlockContainer
                        && state.getFluidState().isEmpty()
                        && countFeeding(level, next) >= 2) {
                    return next;
                }
            }
        }
        return null;
    }
}
