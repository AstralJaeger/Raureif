package io.github.astraljaeger.raureif.wege.platform;

import io.github.astraljaeger.raureif.wege.domain.PathShape;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/** A short piece of path, which begins nowhere and ends nowhere. */
final class PathPiece extends RemainPiece {
    static final StructurePieceType TYPE = (StructurePieceType.ContextlessType) PathPiece::new;

    private static final int SIGN_ASIDE = 3;

    private final PathShape shape;

    PathPiece(PathShape shape, int lowest, int highest, boolean isSandy) {
        super(TYPE, box(shape, lowest, highest), isSandy);
        this.shape = shape;
    }

    private PathPiece(CompoundTag tag) {
        super(TYPE, tag);
        shape = new PathShape(
                tag.getLong("seed"),
                tag.getInt("x"),
                tag.getInt("z"),
                tag.getDouble("dx"),
                tag.getDouble("dz"),
                tag.getInt("length"));
    }

    private static BoundingBox box(PathShape shape, int lowest, int highest) {
        int reach = PathShape.REACH + 1;
        return new BoundingBox(
                Math.min(shape.x(), shape.endX()) - reach,
                lowest,
                Math.min(shape.z(), shape.endZ()) - reach,
                Math.max(shape.x(), shape.endX()) + reach,
                highest,
                Math.max(shape.z(), shape.endZ()) + reach);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putLong("seed", shape.seed());
        tag.putInt("x", shape.x());
        tag.putInt("z", shape.z());
        tag.putDouble("dx", shape.dx());
        tag.putDouble("dz", shape.dz());
        tag.putInt("length", shape.length());
    }

    @Override
    BlockPos middle() {
        return new BlockPos(shape.x(), boundingBox.maxY() - 6, shape.z());
    }

    @Override
    long seed() {
        return shape.seed();
    }

    @Override
    SignPost signTo(Villages.Village village) {
        int x = shape.x() + (int) Math.round(shape.dx() * 2 - shape.dz() * SIGN_ASIDE);
        int z = shape.z() + (int) Math.round(shape.dz() * 2 + shape.dx() * SIGN_ASIDE);
        return SignPost.to(village, x, z, shape.dz(), -shape.dx());
    }

    @Override
    void column(WorldGenLevel level, Others others, int x, int z) {
        if (shape.has(x, z)) {
            pave(level, others, x, z);
        }
    }
}
