package io.github.astraljaeger.raureif.bruecke.create.platform;

import io.github.astraljaeger.raureif.hitze.api.SurroundingsEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * What moving structures do for somebody who is on one of them: the same as blocks of the world would. All structures around
 * count then, so the burner in the engine also warms the front of the next wagon. For somebody beside a structure, nothing
 * changes, or each train and each windmill that passes would.
 */
record Aboard(boolean roof, boolean heat) {
    private static final Aboard NOTHING = new Aboard(false, false);

    /** Blocks below the feet. Enough for a jump. */
    private static final double FLOOR = 2;

    /** Blocks by which feet may be inside of the floor, because places are never exact. */
    private static final double SUNK = 0.25;

    /** Blocks between two points that are looked at. Short enough to miss no block, also in a structure that is tilted. */
    private static final double STEP = 0.5;

    /** Blocks above the feet in which a roof counts. The size of a structure comes from a file, which can contain anything. */
    private static final double HIGHEST_ROOF = 384;

    /** Ticks that pass on a fast connection until the server knows a place: the client also shows everything a bit later. */
    private static final int LEAST_LAG = 5;

    private static final int MOST_LAG = 10;

    /** Blocks on the way since then. A train with fuel gets as far as 20, with the usual settings of Create. */
    private static final double MOST_WAY = 24;

    /** @param latency there and back, in milliseconds */
    static int lag(int latency) {
        return Mth.clamp(LEAST_LAG + latency / 50, LEAST_LAG, MOST_LAG);
    }

    /**
     * @param feet in the world
     * @param seated whether the server knows for sure that somebody is on one of the structures
     * @param lag ticks by which the place may be too old. Everything on the way since then counts, in favour of the player.
     * @param world whether the world has something firm at a place. Who stands on that is not on a structure below it.
     * @param now time of the game
     */
    static Aboard look(
            List<? extends MovingBlocks> all, Vec3 feet, boolean seated, int lag, Predicate<BlockPos> world, long now) {
        List<Seen> near = new ArrayList<>();
        boolean aboard = seated;
        for (MovingBlocks blocks : all) {
            double reach = SurroundingsEvent.HEAT_RADIUS + (seated ? 0 : MOST_WAY);
            if (!blocks.box().inflate(reach).contains(feet)) {
                continue;
            }
            Vec3 way = seated ? Vec3.ZERO : blocks.motionAt(feet).scale(lag);
            List<Vec3> points = points(feet, way.length() > MOST_WAY ? way.normalize().scale(MOST_WAY) : way);
            List<Vec3> standing = points.stream().filter(point -> canStand(blocks, point, world)).toList();
            // Below a lift that goes up, its own floor would look like a roof. So only places on it count, if there are any.
            near.add(new Seen(blocks, seated || standing.isEmpty() ? points : standing));
            aboard |= !standing.isEmpty();
        }
        if (!aboard) {
            return NOTHING;
        }
        return new Aboard(near.stream().anyMatch(Seen::hasRoof), near.stream().anyMatch(seen -> seen.isHeated(now)));
    }

    private static List<Vec3> points(Vec3 feet, Vec3 way) {
        int steps = Mth.ceil(way.length() / (2 * STEP));
        List<Vec3> points = new ArrayList<>(steps + 1);
        points.add(feet);
        for (int i = 1; i <= steps; i++) {
            points.add(feet.add(way.scale((double) i / steps)));
        }
        return points;
    }

    /** Whether the feet can be there: not deep inside of something firm, and with a floor of the structure below. */
    private static boolean canStand(MovingBlocks blocks, Vec3 feet, Predicate<BlockPos> world) {
        Vec3 inside = blocks.toLocal(feet.add(0, SUNK, 0));
        BlockPos pos = BlockPos.containing(inside);
        BlockState state = visible(blocks, pos);
        // The game knows all other shapes without asking the block, so no mod can fail here.
        if (state != null
                && !state.getBlock().hasDynamicShape()
                && state.getCollisionShape(EmptyBlockGetter.INSTANCE, pos).toAabbs().stream()
                        .anyMatch(box -> box.move(pos).contains(inside))) {
            return false;
        }
        // The feet can also be in a block without a shape, such as a ladder.
        for (double below = 0; below <= FLOOR; below += STEP) {
            Vec3 place = feet.subtract(0, below, 0);
            BlockState floor = visible(blocks, local(blocks, place));
            if (floor != null && !floor.isAir()) {
                return true;
            }
            if (world.test(BlockPos.containing(place))) {
                return false;
            }
        }
        return false;
    }

    private static BlockPos local(MovingBlocks blocks, Vec3 world) {
        return BlockPos.containing(blocks.toLocal(world));
    }

    @Nullable
    private static BlockState visible(MovingBlocks blocks, BlockPos local) {
        BlockState state = blocks.at(local);
        return state == null || blocks.isHidden(local) ? null : state;
    }

    /** One structure, and where somebody may be on it. */
    private record Seen(MovingBlocks blocks, List<Vec3> points) {
        /** The same blocks as for Kern, which asks the game what stops rain. The block at the feet does not count. */
        boolean hasRoof() {
            for (Vec3 point : points) {
                BlockPos feet = local(blocks, point);
                double top = Math.min(blocks.box().maxY + 1, point.y + HIGHEST_ROOF);
                for (double y = point.y + STEP; y <= top; y += STEP) {
                    BlockPos above = local(blocks, new Vec3(point.x, y, point.z));
                    BlockState state = above.equals(feet) ? null : visible(blocks, above);
                    if (state != null && Heightmap.Types.MOTION_BLOCKING.isOpaque().test(state)) {
                        return true;
                    }
                }
            }
            return false;
        }

        boolean isHeated(long now) {
            for (Vec3 point : points) {
                if (blocks.hot().isNear(blocks, local(blocks, point), SurroundingsEvent.HEAT_RADIUS, now)) {
                    return true;
                }
            }
            return false;
        }
    }
}
