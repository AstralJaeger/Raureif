package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.domain.HeatRange;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Finds heat sources around a position. Allocates nothing per block, because it may run every tick. */
final class HeatSources {
    /** Blocks that warm their surroundings. */
    static final TagKey<Block> TAG =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(KernMod.ID, "heat_sources"));

    private static final Predicate<BlockState> GIVES_HEAT = HeatSources::givesHeat;

    private HeatSources() {}

    static boolean isNearby(ServerLevel level, BlockPos pos, int radius) {
        int minX = pos.getX() - radius;
        int maxX = pos.getX() + radius;
        int minY = Math.max(pos.getY() - radius, level.getMinBuildHeight());
        int maxY = Math.min(pos.getY() + radius, level.getMaxBuildHeight() - 1);
        int minZ = pos.getZ() - radius;
        int maxZ = pos.getZ() + radius;
        for (int chunkX = SectionPos.blockToSectionCoord(minX); chunkX <= SectionPos.blockToSectionCoord(maxX); chunkX++) {
            for (int chunkZ = SectionPos.blockToSectionCoord(minZ);
                    chunkZ <= SectionPos.blockToSectionCoord(maxZ);
                    chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (int sectionY = SectionPos.blockToSectionCoord(minY);
                        sectionY <= SectionPos.blockToSectionCoord(maxY);
                        sectionY++) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sectionY));
                    // The palette may still list blocks that are gone, so a match only means that a scan is needed.
                    if (section.hasOnlyAir() || !section.maybeHas(GIVES_HEAT)) {
                        continue;
                    }
                    int originX = SectionPos.sectionToBlockCoord(chunkX);
                    int originY = SectionPos.sectionToBlockCoord(sectionY);
                    int originZ = SectionPos.sectionToBlockCoord(chunkZ);
                    if (scan(
                            section,
                            Math.max(minX, originX),
                            Math.min(maxX, originX + 15),
                            Math.max(minY, originY),
                            Math.min(maxY, originY + 15),
                            Math.max(minZ, originZ),
                            Math.min(maxZ, originZ + 15),
                            pos,
                            radius)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Checks the blocks of one section between the given world coordinates, all inclusive. */
    private static boolean scan(
            LevelChunkSection section,
            int minX,
            int maxX,
            int minY,
            int maxY,
            int minZ,
            int maxZ,
            BlockPos center,
            int radius) {
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    if (HeatRange.contains(x - center.getX(), y - center.getY(), z - center.getZ(), radius)
                            && givesHeat(section.getBlockState(x & 15, y & 15, z & 15))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean givesHeat(BlockState state) {
        if (!state.is(TAG)) {
            return false;
        }
        // Looked up by name: a mod may define its own "lit" property, and states compare properties by identity.
        return !(state.getBlock().getStateDefinition().getProperty("lit") instanceof BooleanProperty lit)
                || state.getValue(lit);
    }
}
