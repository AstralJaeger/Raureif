package io.github.astraljaeger.raureif.pictures;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

/** Where the camera is and where it looks. */
record View(Vec3 eye, float yaw, float pitch) {
    /** In degrees, from the lower to the upper edge. The same as in the settings of the game. */
    private static final double FIELD_OF_VIEW = 70;

    private static final int FARTHEST = 160;

    /** Farther away, a leaf is smaller than a pixel, and fog changes its colour. */
    private static final int LEAF_DISTANCE = 64;

    // Looking for a good place

    private static final int REACH = 48;
    private static final int STEP = 16;
    private static final int[] HEIGHTS = {5, 9};
    private static final int DIRECTIONS = 8;
    private static final float SLIGHTLY_DOWN = 8;
    private static final int NEAREST = 5;
    private static final double BEST_SKY = 0.25;

    enum Seen {
        LEAVES,
        SNOW,
        SKY,
        OTHER
    }

    private record Hit(Seen seen, double distance) {}

    /** Between 0 and 1 in both directions, from the upper left corner. */
    private Hit look(ClientLevel level, double x, double y, double aspect) {
        double size = Math.tan(Math.toRadians(FIELD_OF_VIEW / 2));
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
        Vec3 up = Vec3.directionFromRotation(pitch - 90, yaw);
        Vec3 right = forward.cross(up);
        Vec3 direction = forward.add(right.scale((2 * x - 1) * size * aspect))
                .add(up.scale((1 - 2 * y) * size))
                .normalize();
        BlockHitResult hit = level.clip(new ClipContext(
                eye,
                eye.add(direction.scale(FARTHEST)),
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.ANY,
                CollisionContext.empty()));
        if (hit.getType() == HitResult.Type.MISS) {
            return new Hit(Seen.SKY, FARTHEST);
        }
        BlockState state = level.getBlockState(hit.getBlockPos());
        double distance = hit.getLocation().distanceTo(eye);
        Seen seen = state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK)
                ? Seen.SNOW
                : state.getBlock() instanceof LeavesBlock && distance <= LEAF_DISTANCE ? Seen.LEAVES : Seen.OTHER;
        return new Hit(seen, distance);
    }

    /** What is in the middle of a pixel, by the blocks of the world and not by its colour. */
    Seen at(ClientLevel level, int x, int y, int width, int height) {
        return look(level, (x + 0.5) / width, (y + 0.5) / height, (double) width / height).seen;
    }

    /** Much forest at a good distance, and some sky. */
    private double score(ClientLevel level) {
        int columns = 16;
        int rows = 9;
        int leaves = 0;
        int sky = 0;
        for (int x = 0; x < columns; x++) {
            for (int y = 0; y < rows; y++) {
                Hit hit = look(level, (x + 0.5) / columns, (y + 0.5) / rows, (double) columns / rows);
                if (hit.distance < NEAREST) {
                    return Double.NEGATIVE_INFINITY;
                }
                leaves += hit.seen == Seen.LEAVES ? 1 : 0;
                sky += hit.seen == Seen.SKY ? 1 : 0;
            }
        }
        double all = columns * rows;
        return leaves / all - 2 * Math.abs(sky / all - BEST_SKY);
    }

    /** The best one around a place. Always the same one in the same land. */
    @Nullable
    static View find(ClientLevel level, BlockPos middle) {
        View best = null;
        double most = Double.NEGATIVE_INFINITY;
        for (View view : candidates(level, middle)) {
            double score = view.score(level);
            if (score > most) {
                most = score;
                best = view;
            }
        }
        return best;
    }

    private static List<View> candidates(ClientLevel level, BlockPos middle) {
        List<View> views = new ArrayList<>();
        for (int x = middle.getX() - REACH; x <= middle.getX() + REACH; x += STEP) {
            for (int z = middle.getZ() - REACH; z <= middle.getZ() + REACH; z += STEP) {
                BlockPos ground = ground(level, x, z);
                for (int height : HEIGHTS) {
                    BlockPos eye = ground.above(height);
                    if (BlockPos.betweenClosedStream(eye.offset(-1, -1, -1), eye.offset(1, 1, 1))
                            .allMatch(level::isEmptyBlock)) {
                        for (int i = 0; i < DIRECTIONS; i++) {
                            views.add(new View(eye.getCenter(), i * 360f / DIRECTIONS - 180, SLIGHTLY_DOWN));
                        }
                    }
                }
            }
        }
        return views;
    }

    private static BlockPos ground(ClientLevel level, int x, int z) {
        BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
        while (pos.getY() > level.getMinBuildHeight() && isTreeOrAir(level.getBlockState(pos))) {
            pos = pos.below();
        }
        return pos;
    }

    private static boolean isTreeOrAir(BlockState state) {
        return state.isAir() || state.is(BlockTags.LOGS) || state.getBlock() instanceof LeavesBlock;
    }
}
