package io.github.astraljaeger.raureif.wege.platform;

import io.github.astraljaeger.raureif.wege.domain.BridgeShape;
import io.github.astraljaeger.raureif.wege.domain.PathShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/** A broken bridge over a river, with a few blocks of path on both banks. */
final class BridgePiece extends RemainPiece {
    static final StructurePieceType TYPE = (StructurePieceType.ContextlessType) BridgePiece::new;

    private static final int SIGN_ALONG = 3;
    private static final int SIGN_ASIDE = 3;

    private final BridgeShape shape;
    private final Direction.Axis axis;

    /** The first place above the water. */
    private final int from;

    private final int middle;
    private final int deck;
    private final int near;
    private final int far;
    private final PathShape nearPath;
    private final PathShape farPath;

    /**
     * @param from the smallest coordinate along the axis that is above the water
     * @param middle the other coordinate
     * @param deck height of the blocks that one walks on
     * @param near how long the path is on the bank with the smaller coordinates
     */
    BridgePiece(
            BridgeShape shape,
            Direction.Axis axis,
            int from,
            int middle,
            int deck,
            int near,
            int far,
            int lowest,
            boolean isSandy) {
        super(TYPE, box(shape, axis, from, middle, deck, near, far, lowest), isSandy);
        this.shape = shape;
        this.axis = axis;
        this.from = from;
        this.middle = middle;
        this.deck = deck;
        this.near = near;
        this.far = far;
        nearPath = path(-1, near);
        farPath = path(1, far);
    }

    private BridgePiece(CompoundTag tag) {
        super(TYPE, tag);
        shape = new BridgeShape(tag.getLong("seed"), tag.getInt("width"));
        axis = tag.getBoolean("alongX") ? Direction.Axis.X : Direction.Axis.Z;
        from = tag.getInt("from");
        middle = tag.getInt("middle");
        deck = tag.getInt("deck");
        near = tag.getInt("near");
        far = tag.getInt("far");
        nearPath = path(-1, near);
        farPath = path(1, far);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putLong("seed", shape.seed());
        tag.putInt("width", shape.width());
        tag.putBoolean("alongX", axis == Direction.Axis.X);
        tag.putInt("from", from);
        tag.putInt("middle", middle);
        tag.putInt("deck", deck);
        tag.putInt("near", near);
        tag.putInt("far", far);
    }

    private static BoundingBox box(
            BridgeShape shape, Direction.Axis axis, int from, int middle, int deck, int near, int far, int lowest) {
        int first = from - near - 1;
        int last = from + shape.width() + far;
        int aside = SIGN_ASIDE + 1;
        return axis == Direction.Axis.X
                ? new BoundingBox(first, lowest, middle - aside, last, deck + 5, middle + aside)
                : new BoundingBox(middle - aside, lowest, first, middle + aside, deck + 5, last);
    }

    private PathShape path(int side, int length) {
        int start = side < 0 ? from - 2 : from + shape.width() + 1;
        return axis == Direction.Axis.X
                ? new PathShape(shape.seed() + side, start, middle, side, 0, length - 2)
                : new PathShape(shape.seed() + side, middle, start, 0, side, length - 2);
    }

    int width() {
        return shape.width();
    }

    private BlockPos at(int along, int across, int y) {
        return axis == Direction.Axis.X
                ? new BlockPos(from + along, y, middle + across)
                : new BlockPos(middle + across, y, from + along);
    }

    @Override
    BlockPos middle() {
        return at(shape.width() / 2, 0, deck);
    }

    @Override
    long seed() {
        return shape.seed();
    }

    @Override
    SignPost signTo(Villages.Village village) {
        // On the bank that is closer to it, so that the way there does not begin with a swim.
        BlockPos start = at(-1 - SIGN_ALONG, 0, deck);
        BlockPos end = at(shape.width() + SIGN_ALONG, 0, deck);
        BlockPos goal = new BlockPos(village.x(), deck, village.z());
        BlockPos pos = start.distSqr(goal) < end.distSqr(goal) ? start : end;
        return axis == Direction.Axis.X
                ? SignPost.to(village, pos.getX(), pos.getZ() + SIGN_ASIDE, 0, -1)
                : SignPost.to(village, pos.getX() + SIGN_ASIDE, pos.getZ(), -1, 0);
    }

    @Override
    void column(WorldGenLevel level, Others others, int x, int z) {
        int along = (axis == Direction.Axis.X ? x : z) - from;
        int across = (axis == Direction.Axis.X ? z : x) - middle;
        if (along < 0 || along >= shape.width()) {
            bank(level, others, along, across, x, z);
        } else if (Math.abs(across) <= BridgeShape.HALF) {
            span(level, others, along, across);
        }
    }

    /** One place above the water. If anything else is close to this span, all of it is left out, also by the next chunk. */
    private void span(WorldGenLevel level, Others others, int along, int across) {
        int span = shape.spanOf(along);
        boolean isPillar = shape.isPillar(along);
        // Without a pillar, both spans beside it are gone too, because it belongs to both.
        if (isPillar ? isTaken(others, along, along) : isTaken(others, shape.support(span), shape.support(span + 1))) {
            return;
        }
        if (!shape.hasDeck(along, across)) {
            return;
        }
        BlockPos pos = at(along, across, deck);
        build(level, pos, masonry(pos));
        if (shape.hasWall(along, across)) {
            build(level, pos.above(), (isSandy ? Blocks.SANDSTONE_WALL : Blocks.MOSSY_STONE_BRICK_WALL).defaultBlockState());
        }
        if (isPillar) {
            fill(level, pos.below());
        } else if (along == shape.support(span) + 1) {
            build(level, pos.below(), arch(-1));
        } else if (along == shape.support(span + 1) - 1) {
            build(level, pos.below(), arch(1));
        }
    }

    /** @param side where the pillar is */
    private BlockState arch(int side) {
        return stairs(side).setValue(StairBlock.HALF, Half.TOP);
    }

    /** Higher on the side that is given. */
    private BlockState stairs(int side) {
        Block block = isSandy ? Blocks.SANDSTONE_STAIRS : Blocks.MOSSY_STONE_BRICK_STAIRS;
        return block.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.fromAxisAndDirection(
                        axis, side > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE));
    }

    private boolean isTaken(Others others, int from, int to) {
        BlockPos start = at(from, -BridgeShape.HALF, boundingBox.minY());
        BlockPos end = at(to, BridgeShape.HALF, deck + 1);
        return others.isAt(BoundingBox.fromCorners(start, end));
    }

    /** The end of the bridge on the ground, steps if it is higher than that, and then the path. */
    private void bank(WorldGenLevel level, Others others, int along, int across, int x, int z) {
        boolean isNear = along < 0;
        int away = isNear ? -along : along - shape.width() + 1;
        int height = deck - (away - 1);
        int top = top(level, x, z);
        boolean isEnd = away == 1 && Math.abs(across) <= BridgeShape.HALF;
        if (isEnd || height > top && Math.abs(across) < BridgeShape.HALF) {
            BlockPos pos = new BlockPos(x, height, z);
            if (height > top && !others.isAt(new BoundingBox(x, top, z, x, height, z))) {
                build(level, pos, away == 1 ? masonry(pos) : stairs(isNear ? 1 : -1));
                fill(level, pos.below());
            }
        } else if ((isNear ? nearPath : farPath).has(x, z)) {
            pave(level, others, x, z);
        }
    }

    /** From here down to the ground. */
    private void fill(WorldGenLevel level, BlockPos from) {
        for (BlockPos pos = from; pos.getY() > level.getMinBuildHeight() && !isSolid(level, pos); pos = pos.below()) {
            level.setBlock(pos, masonry(pos), 2);
        }
    }

    /** Not into a tree, but into water, plants, and the ice of a winter that the noises know nothing about. */
    private static void build(WorldGenLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockState(pos).canBeReplaced()) {
            level.setBlock(pos, state, 2);
        }
    }
}
