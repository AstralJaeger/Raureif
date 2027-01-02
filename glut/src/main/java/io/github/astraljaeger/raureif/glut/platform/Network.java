package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.glut.domain.Water;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.jetbrains.annotations.Nullable;

/**
 * Connected pipes and sprinklers, and everything that gives or takes water there. It never changes: after a change, there is a new
 * one. Where the game does not tick blocks, nothing grows and no rain is collected, so no water is used there either.
 */
final class Network {
    /** Ticks from one look at the sprinklers to the next. A sprinkler takes a thousandth of a bucket per second. */
    static final int ROUND = 200;

    /** Ticks until a place that took nothing is asked again. */
    private static final int PAUSE = 40;

    /** Ticks between two drops. Only one end has one, because each is a packet. */
    private static final int DROP = 20;

    /** Where water comes in. */
    record Source(BlockPos piece, BlockPos reservoir) {}

    /** Something of somebody else that takes water. */
    record Outlet(BlockPos pos, Direction side) {}

    /** An open end. Nothing flows out of it, but a drop shows that there is water. */
    record End(BlockPos pos, Vec3 drop) {}

    final LongSet pieces = new LongOpenHashSet();

    /** Also those beside it, because it can go on there when they are loaded. */
    final LongSet chunks = new LongOpenHashSet();

    final List<BlockPos> sprinklers = new ArrayList<>();
    final List<Source> sources = new ArrayList<>();
    final List<Outlet> outlets = new ArrayList<>();
    final List<End> ends = new ArrayList<>();

    private long nextRound;
    private long nextBucket;
    private long nextDrop;

    /** What may still flow, in thousandths of a bucket. Below 0 after sprinklers have taken more at once. */
    private long allowed;

    private long counted;
    private int turn;

    Network(long now) {
        nextRound = now;
        nextBucket = now + PAUSE;
        counted = now;
    }

    void tick(ServerLevel level, long now) {
        if (now >= nextRound) {
            nextRound = now + ROUND;
            for (BlockPos pos : sprinklers) {
                serve(level, pos, now);
            }
        }
        if (now >= nextBucket && !outlets.isEmpty()) {
            pour(level, now);
        }
        if (now >= nextDrop && !ends.isEmpty()) {
            nextDrop = now + DROP;
            drip(level, ends.get(level.getRandom().nextInt(ends.size())));
        }
    }

    private void drip(ServerLevel level, End end) {
        if (level.shouldTickBlocksAt(end.pos) && source(level, end.pos.getY(), 1) != null) {
            level.sendParticles(ParticleTypes.FALLING_WATER, end.drop.x, end.drop.y, end.drop.z, 1, 0, 0, 0, 0);
        }
    }

    void serve(ServerLevel level, BlockPos pos, long now) {
        if (level.shouldTickBlocksAt(pos) && level.getBlockEntity(pos) instanceof SprinklerBlockEntity sprinkler) {
            sprinkler.serve(level, this, now);
        }
    }

    /** All pieces together are as fast as one. */
    private long allowed(long now) {
        int flow = GlutConfig.FLOW.getAsInt();
        allowed = Math.min(Water.BUCKET, allowed + (now - counted) * flow);
        counted = now;
        return allowed;
    }

    /**
     * Takes water for something at this height.
     *
     * @return false if there is not enough that is high enough
     */
    boolean pay(ServerLevel level, int y, int amount, long now) {
        Reservoir source = source(level, y, amount);
        if (source == null || allowed(now) <= (long) -ROUND * GlutConfig.FLOW.getAsInt()) {
            return false;
        }
        allowed -= amount;
        source.add(-amount);
        return true;
    }

    /** One bucket for the next place that has room for it, because a cauldron takes nothing less. */
    private void pour(ServerLevel level, long now) {
        int flow = GlutConfig.FLOW.getAsInt();
        long missing = Water.BUCKET - allowed(now);
        if (missing > 0) {
            nextBucket = now + Math.ceilDiv(missing, flow);
            return;
        }
        FluidStack bucket = new FluidStack(Fluids.WATER, Water.BUCKET);
        for (int i = 0; i < outlets.size(); i++) {
            Outlet outlet = outlets.get((turn + i) % outlets.size());
            Reservoir source =
                    level.shouldTickBlocksAt(outlet.pos) ? source(level, outlet.pos.getY(), Water.BUCKET) : null;
            IFluidHandler tank = source == null
                    ? null
                    : level.getCapability(Capabilities.FluidHandler.BLOCK, outlet.pos, outlet.side);
            if (tank != null && tank.fill(bucket, FluidAction.SIMULATE) == Water.BUCKET) {
                source.add(-tank.fill(bucket, FluidAction.EXECUTE));
                allowed -= Water.BUCKET;
                turn = (turn + i + 1) % outlets.size();
                nextBucket = now + Math.ceilDiv(Water.BUCKET, flow);
                return;
            }
        }
        nextBucket = now + PAUSE;
    }

    /** The fullest one that is higher. It does not matter how the pipes go in between. */
    @Nullable
    private Reservoir source(ServerLevel level, int y, int least) {
        Reservoir best = null;
        for (Source source : sources) {
            if (source.reservoir.getY() > y
                    && level.isLoaded(source.reservoir)
                    && level.getBlockEntity(source.reservoir) instanceof ReservoirBlockEntity block) {
                Reservoir reservoir = block.whole();
                if (reservoir.liquid() >= least
                        && (best == null || reservoir.fullness() > best.fullness())) {
                    best = reservoir;
                }
            }
        }
        return best;
    }
}
