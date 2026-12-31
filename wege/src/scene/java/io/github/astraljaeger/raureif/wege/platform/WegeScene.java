package io.github.astraljaeger.raureif.wege.platform;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import org.jetbrains.annotations.Nullable;

/** Finds something to take a picture of. For the project "pictures". */
public final class WegeScene {
    private static final int FARTHEST = 40;

    private WegeScene() {}

    /**
     * @param middle of its deck
     * @param width of the water in blocks
     * @param alongX whether one crosses the river in the direction of x, and not of z
     */
    public record Bridge(BlockPos sign, BlockPos middle, int width, boolean alongX) {}

    /**
     * Of the bridges with a sign that really is there, the first one by the rules of the game. Makes the chunks with the signs. Only
     * on the server thread.
     *
     * @param narrowest blocks from bank to bank
     * @param skip how many to leave out first
     */
    @Nullable
    public static Bridge bridgeWithSign(ServerLevel level, int narrowest, int widest, int skip) {
        StructureSet set = level.registryAccess()
                .registryOrThrow(Registries.STRUCTURE_SET)
                .get(ResourceLocation.fromNamespaceAndPath(WegeMod.ID, "remains"));
        RandomSpreadStructurePlacement placement = (RandomSpreadStructurePlacement) set.placement();
        int left = skip;
        for (int ring = 0; ring < FARTHEST; ring++) {
            for (int i = -ring; i <= ring; i++) {
                for (int j = -ring; j <= ring; j += Math.abs(i) == ring ? 1 : 2 * ring) {
                    ChunkPos chunk = placement.getPotentialStructureChunk(
                            level.getSeed(), i * placement.spacing(), j * placement.spacing());
                    if (piece(level, set, chunk).orElse(null) instanceof BridgePiece bridge
                            && !bridge.isSandy
                            && bridge.sign() != null
                            && bridge.width() >= narrowest
                            && bridge.width() <= widest) {
                        BlockPos sign = sign(level, bridge.sign());
                        if (sign != null && left-- == 0) {
                            boolean alongX = bridge.getBoundingBox().getXSpan() > bridge.getBoundingBox().getZSpan();
                            return new Bridge(sign, bridge.middle(), bridge.width(), alongX);
                        }
                    }
                }
            }
        }
        return null;
    }

    private static Optional<RemainPiece> piece(ServerLevel level, StructureSet set, ChunkPos chunk) {
        Structure structure = set.structures().getFirst().structure().value();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        return structure
                .findValidGenerationPoint(new Structure.GenerationContext(
                        level.registryAccess(),
                        generator,
                        generator.getBiomeSource(),
                        level.getChunkSource().randomState(),
                        level.getServer().getStructureManager(),
                        level.getSeed(),
                        chunk,
                        level,
                        structure.biomes()::contains))
                .map(start -> (RemainPiece) start.getPiecesBuilder().build().pieces().getFirst());
    }

    /** A tree can stand in its place. */
    @Nullable
    private static BlockPos sign(ServerLevel level, SignPost sign) {
        level.getChunk(sign.x() >> 4, sign.z() >> 4);
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, sign.x(), sign.z());
        for (int y = top; y > top - 8; y--) {
            BlockPos pos = new BlockPos(sign.x(), y, sign.z());
            if (level.getBlockEntity(pos) instanceof SignBlockEntity) {
                return pos;
            }
        }
        return null;
    }
}
