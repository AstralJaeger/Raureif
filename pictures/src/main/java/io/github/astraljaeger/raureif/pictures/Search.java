package io.github.astraljaeger.raureif.pictures;

import io.github.astraljaeger.raureif.pictures.Taste.Kind;
import io.github.astraljaeger.raureif.pictures.Taste.Sample;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

/** Tries many views and keeps the best ones. In the same land, those are always the same. */
final class Search {
    private static final double EYE_HEIGHT = 1.62;

    /** Of the first look, which is rough. Those are looked at more closely. */
    private static final int KEPT = 60;

    private record Rated(View view, double score) {}

    private Search() {}

    /** @return the best first, each of them in another place or direction. At most {@code count}. */
    static List<View> best(ClientLevel level, List<View> views, Taste taste, int count) {
        List<Rated> rough = rate(level, views, taste, 8, 5).stream().limit(KEPT).toList();
        List<Rated> all = rate(level, rough.stream().map(Rated::view).toList(), taste, 32, 18);
        List<View> best = new ArrayList<>();
        for (Rated next : all) {
            if (best.size() < count && best.stream().noneMatch(view -> isAlike(view, next.view))) {
                best.add(next.view);
            }
        }
        return best;
    }

    private static List<Rated> rate(ClientLevel level, List<View> views, Taste taste, int columns, int rows) {
        return views.stream()
                .filter(view -> isFree(level, view.eye()))
                .map(view -> new Rated(view, taste.score(sample(level, view, columns, rows))))
                .filter(rated -> rated.score > Double.NEGATIVE_INFINITY)
                .sorted(Comparator.comparingDouble(rated -> -rated.score))
                .toList();
    }

    private static boolean isAlike(View a, View b) {
        double turn = Math.abs((a.yaw() - b.yaw() + 540) % 360 - 180);
        return a.eye().distanceTo(b.eye()) < 20 && turn < 40;
    }

    /** Whether a player can be there. */
    private static boolean isFree(ClientLevel level, Vec3 eye) {
        AABB body = new AABB(eye.x - 0.4, eye.y - EYE_HEIGHT - 0.1, eye.z - 0.4, eye.x + 0.4, eye.y + 0.4, eye.z + 0.4);
        return level.noCollision(body) && !level.containsAnyLiquid(body);
    }

    static Sample sample(ClientLevel level, View view, int columns, int rows) {
        Lens lens = view.lens();
        Kind[] kinds = new Kind[columns * rows];
        double[] distances = new double[columns * rows];
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                Vec3 direction = View.vector(lens.at((column + 0.5) / columns, (row + 0.5) / rows));
                Rays.Hit hit = Rays.look(level, view.eye(), direction);
                int i = row * columns + column;
                kinds[i] = hit == null ? Kind.SKY : kind(level, hit);
                distances[i] = hit == null ? Rays.FARTHEST : hit.distance();
            }
        }
        return new Sample(columns, kinds, distances);
    }

    /** Snow counts as what is below it. */
    private static Kind kind(ClientLevel level, Rays.Hit hit) {
        BlockState state = hit.state().getBlock() instanceof SnowLayerBlock ? level.getBlockState(hit.pos().below()) : hit.state();
        if (state.getBlock() instanceof LeavesBlock) {
            return state.is(Blocks.SPRUCE_LEAVES)
                    ? Kind.SPRUCE
                    : state.is(Blocks.BIRCH_LEAVES)
                            ? Kind.BIRCH
                            : state.is(Blocks.DARK_OAK_LEAVES) ? Kind.DARK_OAK : Kind.LEAVES;
        }
        if (state.is(Blocks.LAVA)) {
            return Kind.LAVA;
        }
        if (!state.getFluidState().isEmpty() || state.is(BlockTags.ICE)) {
            return Kind.WATER;
        }
        if (state.is(BlockTags.LOGS)) {
            return Kind.LOG;
        }
        return isNatural(state) ? Kind.LAND : Kind.BUILDING;
    }

    private static boolean isNatural(BlockState state) {
        return state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND)
                || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.SNOW)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(Tags.Blocks.GRAVELS)
                || state.is(Tags.Blocks.ORES)
                || state.canBeReplaced()
                || state.is(BlockTags.FLOWERS)
                || state.is(Blocks.CLAY)
                || state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    // Where to look

    /** In all directions, from many points around a place. */
    static List<View> around(ClientLevel level, BlockPos middle, int reach, int step, int[] heights, float[] pitches) {
        List<View> views = new ArrayList<>();
        for (int x = middle.getX() - reach; x <= middle.getX() + reach; x += step) {
            for (int z = middle.getZ() - reach; z <= middle.getZ() + reach; z += step) {
                int ground = ground(level, x, z);
                for (int height : heights) {
                    for (float pitch : pitches) {
                        for (int yaw = -180; yaw < 180; yaw += 30) {
                            views.add(new View(new Vec3(x + 0.5, ground + height + 0.5, z + 0.5), yaw, pitch, View.USUAL_FIELD));
                        }
                    }
                }
            }
        }
        return views;
    }

    /** Towards a place, from all sides. */
    static List<View> towards(ClientLevel level, BlockPos middle, int[] distances, int[] heights) {
        List<View> views = new ArrayList<>();
        Vec3 target = new Vec3(middle.getX() + 0.5, ground(level, middle.getX(), middle.getZ()) + 3, middle.getZ() + 0.5);
        for (int distance : distances) {
            for (int angle = 0; angle < 360; angle += 15) {
                double x = target.x + distance * Math.cos(Math.toRadians(angle));
                double z = target.z + distance * Math.sin(Math.toRadians(angle));
                int ground = ground(level, (int) Math.floor(x), (int) Math.floor(z));
                for (int height : heights) {
                    View straight = View.at(new Vec3(x, ground + height + 0.5, z), target, View.USUAL_FIELD);
                    for (int turn = -20; turn <= 20; turn += 20) {
                        views.add(new View(straight.eye(), straight.yaw() + turn, straight.pitch(), View.USUAL_FIELD));
                    }
                }
            }
        }
        return views;
    }

    /** The highest block of the land itself, below trees. */
    static int ground(ClientLevel level, int x, int z) {
        BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
        while (pos.getY() > level.getMinBuildHeight() && isTreeOrAir(level.getBlockState(pos))) {
            pos = pos.below();
        }
        return pos.getY();
    }

    private static boolean isTreeOrAir(BlockState state) {
        return state.isAir() || state.is(BlockTags.LOGS) || state.getBlock() instanceof LeavesBlock;
    }
}
