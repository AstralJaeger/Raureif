package io.github.astraljaeger.raureif.bruecke.create.platform;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Blocks that move as one entity. Does not name Create, so that tests of the rules need no contraption. */
interface MovingBlocks {
    /** @param local in the coordinates of the structure. The object can change later. */
    @Nullable
    BlockState at(BlockPos local);

    /** Also the hidden ones. */
    Set<BlockPos> positions();

    /** Whether a block is not there right now, such as in the part of a train that is still behind a portal. */
    boolean isHidden(BlockPos local);

    /** From the world into the coordinates of the structure, with its rotation. */
    Vec3 toLocal(Vec3 world);

    /** How far a point of it moves in one tick. */
    Vec3 motionAt(Vec3 world);

    /** Large enough for all of it in the world, whatever its rotation is. */
    AABB box();

    /**
     * Create itself does not count that a train on a slope is higher than one on flat land.
     *
     * @param centre of the rotation, in the world
     * @param local all blocks, in the coordinates of the structure
     */
    static AABB boxAround(Vec3 centre, AABB local) {
        double x = Math.max(Math.abs(local.minX - 0.5), Math.abs(local.maxX - 0.5));
        double y = Math.max(Math.abs(local.minY - 0.5), Math.abs(local.maxY - 0.5));
        double z = Math.max(Math.abs(local.minZ - 0.5), Math.abs(local.maxZ - 0.5));
        return new AABB(centre, centre).inflate(Math.sqrt(x * x + y * y + z * z));
    }

    /** Always the same object for the same structure. */
    HotBlocks hot();
}
