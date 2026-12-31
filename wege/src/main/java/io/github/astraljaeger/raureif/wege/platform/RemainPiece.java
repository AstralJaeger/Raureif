package io.github.astraljaeger.raureif.wege.platform;

import io.github.astraljaeger.raureif.wege.domain.Chance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.jetbrains.annotations.Nullable;

/**
 * What a remain consists of. The game asks each chunk that it touches to build its own columns. They do that alone, in any order
 * and on several threads, so everything only depends on the plan, the place, and the land before trees and buildings.
 */
abstract class RemainPiece extends StructurePiece {
    /** What a path can take the place of. */
    private static final TagKey<Block> GROUND =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(WegeMod.ID, "ground"));

    final boolean isSandy;

    @Nullable
    private SignPost sign;

    RemainPiece(StructurePieceType type, BoundingBox box, boolean isSandy) {
        super(type, 0, box);
        this.isSandy = isSandy;
    }

    RemainPiece(StructurePieceType type, CompoundTag tag) {
        super(type, tag);
        isSandy = tag.getBoolean("sandy");
        sign = SignPost.load(tag);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putBoolean("sandy", isSandy);
        if (sign != null) {
            sign.save(tag);
        }
    }

    abstract BlockPos middle();

    abstract long seed();

    /** Beside the path, and turned towards it. */
    abstract SignPost signTo(Villages.Village village);

    /** Builds one column of blocks. */
    abstract void column(WorldGenLevel level, Others others, int x, int z);

    void addSign(Villages.Village village) {
        sign = signTo(village);
    }

    @Nullable
    SignPost sign() {
        return sign;
    }

    @Override
    public void postProcess(
            WorldGenLevel level,
            StructureManager structures,
            ChunkGenerator generator,
            RandomSource random,
            BoundingBox box,
            ChunkPos chunk,
            BlockPos pos) {
        Others others = new Others(level, structures, chunk, boundingBox);
        int lastX = Math.min(boundingBox.maxX(), chunk.getMaxBlockX());
        int lastZ = Math.min(boundingBox.maxZ(), chunk.getMaxBlockZ());
        for (int x = Math.max(boundingBox.minX(), chunk.getMinBlockX()); x <= lastX; x++) {
            for (int z = Math.max(boundingBox.minZ(), chunk.getMinBlockZ()); z <= lastZ; z++) {
                if (sign != null && sign.x() == x && sign.z() == z) {
                    placeSign(level, others, sign);
                } else {
                    column(level, others, x, z);
                }
            }
        }
    }

    private void placeSign(WorldGenLevel level, Others others, SignPost sign) {
        int top = top(level, sign.x(), sign.z());
        BlockPos ground = new BlockPos(sign.x(), top, sign.z());
        if (isIn(top)
                && level.getBlockState(ground).is(GROUND)
                && isFree(level, ground.above())
                && isFree(level, ground.above(2))
                && !others.isAt(new BoundingBox(sign.x(), top, sign.z(), sign.x(), top + 2, sign.z()))) {
            level.setBlock(ground.above(), milestone(), 2);
            sign.place(level, ground.above(2));
        }
    }

    /** The highest block of the land itself. The game keeps this height from before trees and buildings. */
    static int top(WorldGenLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
    }

    /** Whether something can be built there without a building or a tree in the way. */
    static boolean isFree(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    private boolean isIn(int y) {
        return y >= boundingBox.minY() && y + 3 <= boundingBox.maxY();
    }

    /** What holds a block. The game has no other word for it. */
    @SuppressWarnings("deprecation")
    static boolean isSolid(WorldGenLevel level, BlockPos pos) {
        return level.getBlockState(pos).blocksMotion();
    }

    /** Puts a block of the path into the ground, if it is even and nothing is in the way. */
    void pave(WorldGenLevel level, Others others, int x, int z) {
        int top = top(level, x, z);
        BlockPos pos = new BlockPos(x, top, z);
        BlockPos above = pos.above();
        if (!isIn(top)
                || !level.getBlockState(pos).is(GROUND)
                || !isFree(level, above)
                || !isSolid(level, pos.below()) // or gravel would fall into a cave
                || isSteep(level, x, z, top)
                || others.isAt(new BoundingBox(x, top, z, x, top + 1, z))) {
            return;
        }
        BlockState plant = level.getBlockState(above);
        if (!plant.isAir()) {
            level.setBlock(above, Blocks.AIR.defaultBlockState(), 2);
            if (level.getBlockState(above.above()).is(plant.getBlock())) {
                level.setBlock(above.above(), Blocks.AIR.defaultBlockState(), 2);
            }
        }
        level.setBlock(pos, paving(x, z), 2);
    }

    /** Only looks at the own chunk. A neighbour that is already finished no longer knows its height without trees. */
    private static boolean isSteep(WorldGenLevel level, int x, int z, int top) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int besideX = x + side.getStepX();
            int besideZ = z + side.getStepZ();
            if (besideX >> 4 == x >> 4 && besideZ >> 4 == z >> 4 && Math.abs(top(level, besideX, besideZ) - top) > 1) {
                return true;
            }
        }
        return false;
    }

    private BlockState paving(int x, int z) {
        float chance = Chance.at(seed(), x, z * 31 + 9);
        Block block;
        if (isSandy) {
            block = chance < 0.4f ? Blocks.SANDSTONE : chance < 0.65f ? Blocks.SMOOTH_SANDSTONE : chance < 0.8f ? Blocks.CUT_SANDSTONE : Blocks.GRAVEL;
        } else {
            // No kind of dirt, because giant spruces turn that into podzol.
            block = chance < 0.42f
                    ? Blocks.GRAVEL
                    : chance < 0.62f ? Blocks.COBBLESTONE : chance < 0.88f ? Blocks.MOSSY_COBBLESTONE : Blocks.MOSSY_STONE_BRICKS;
        }
        return block.defaultBlockState();
    }

    BlockState masonry(BlockPos pos) {
        float chance = Chance.at(seed(), pos.getX() * 31 + pos.getY(), pos.getZ() * 31 + 11);
        Block block;
        if (isSandy) {
            block = chance < 0.5f ? Blocks.CUT_SANDSTONE : chance < 0.8f ? Blocks.SANDSTONE : Blocks.SMOOTH_SANDSTONE;
        } else {
            block = chance < 0.35f
                    ? Blocks.STONE_BRICKS
                    : chance < 0.7f ? Blocks.MOSSY_STONE_BRICKS : chance < 0.88f ? Blocks.CRACKED_STONE_BRICKS : Blocks.MOSSY_COBBLESTONE;
        }
        return block.defaultBlockState();
    }

    private BlockState milestone() {
        return (isSandy ? Blocks.CHISELED_SANDSTONE : Blocks.CHISELED_STONE_BRICKS).defaultBlockState();
    }
}
