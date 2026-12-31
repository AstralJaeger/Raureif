package io.github.astraljaeger.raureif.wetter.platform;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * Changes snow and ice without updates for the blocks around.
 *
 * <p>For each block that gets another shape, the game asks every creature in the dimension whether its way leads past it.
 * With many creatures and many blocks, that takes longer than everything else. So here they are asked once, at the end of the
 * tick. Only used on the server thread.
 */
final class GroundBlocks {
    /**
     * So snow and ice trigger no observer or piston, let no sand fall, and break nothing that only stays because nobody has
     * touched it.
     */
    static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Where blocks have got another shape in this tick, by chunk. */
    private static final PerLevel<Long2ObjectMap<List<BlockPos>>> RESHAPED =
            new PerLevel<>(level -> new Long2ObjectOpenHashMap<>());

    private GroundBlocks() {}

    static void set(ServerLevel level, BlockPos pos, BlockState after) {
        BlockState before = level.getBlockState(pos);
        if (!level.setBlock(pos, after, Block.UPDATE_KNOWN_SHAPE)
                || !level.getChunkAt(pos).getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING)) {
            return;
        }
        // Tells players. With the same block twice, its shape has not changed for the game, and it asks no creature.
        level.sendBlockUpdated(pos, after, after, QUIETLY);
        if (Shapes.joinIsNotEmpty(
                before.getCollisionShape(level, pos), after.getCollisionShape(level, pos), BooleanOp.NOT_SAME)) {
            RESHAPED.of(level)
                    .computeIfAbsent(ChunkPos.asLong(pos), key -> new ArrayList<>())
                    .add(pos.immutable());
        }
    }

    /** Must be called at the end of each tick. */
    static void tellCreatures(ServerLevel level) {
        Long2ObjectMap<List<BlockPos>> places = RESHAPED.known(level);
        if (places == null || places.isEmpty()) {
            return;
        }
        // First all of them, because looking for a way can load or change something in other mods.
        List<PathNavigation> lost = new ArrayList<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof Mob mob && isOnTheWay(mob.getNavigation(), mob, places)) {
                lost.add(mob.getNavigation());
            }
        }
        places.clear();
        lost.forEach(PathNavigation::recomputePath);
    }

    private static boolean isOnTheWay(PathNavigation navigation, Mob mob, Long2ObjectMap<List<BlockPos>> places) {
        Path path = navigation.getPath();
        if (path == null || path.isDone() || path.getEndNode() == null) {
            return false;
        }
        // The same distance as in shouldRecomputePath, to find the few chunks that matter.
        Vec3 middle = path.getEndNode().asVec3().add(mob.position()).scale(0.5);
        int reach = path.getNodeCount() - path.getNextNodeIndex() + 1;
        for (int x = SectionPos.blockToSectionCoord(middle.x - reach); x <= SectionPos.blockToSectionCoord(middle.x + reach); x++) {
            for (int z = SectionPos.blockToSectionCoord(middle.z - reach);
                    z <= SectionPos.blockToSectionCoord(middle.z + reach);
                    z++) {
                List<BlockPos> inChunk = places.get(ChunkPos.asLong(x, z));
                for (int i = 0; inChunk != null && i < inChunk.size(); i++) {
                    if (navigation.shouldRecomputePath(inChunk.get(i))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
