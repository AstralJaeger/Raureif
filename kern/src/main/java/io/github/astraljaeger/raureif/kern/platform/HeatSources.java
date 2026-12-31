package io.github.astraljaeger.raureif.kern.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.kern.domain.HeatRange;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/** Finds heat sources around a position. Allocates nothing per block, because it may run every tick. */
final class HeatSources {
    /** Blocks that warm their surroundings, if they are not off by their state {@code lit}. */
    static final TagKey<Block> TAG =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(KernMod.ID, "heat_sources"));

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * What the data map says.
     *
     * @param hot states in which a block gives heat
     * @param blocks all blocks with an entry. For them, the tag does not count.
     */
    record Entries(Set<BlockState> hot, Set<Block> blocks) {
        static final Entries NONE = new Entries(Set.of(), Set.of());
    }

    /** Replaced as a whole. */
    static Entries entries = Entries.NONE;

    /**
     * Answers of {@link #givesHeat} by state, because a search asks for the same few states again and again, and tags are slow.
     * They count as long as neither the entries nor the setting are replaced. Each thread needs its own.
     */
    private record Answers(Entries entries, List<? extends String> ignoredMods, Reference2ByteOpenHashMap<BlockState> known)
            implements Predicate<BlockState> {
        /** What the map says about a state that is not in it. */
        private static final byte UNKNOWN = 0;

        private static final byte NOT_HOT = 1;
        private static final byte HOT = 2;

        @Override
        public boolean test(BlockState state) {
            byte answer = known.getByte(state);
            if (answer != UNKNOWN) {
                return answer == HOT;
            }
            boolean hot = givesHeat(state);
            known.put(state, hot ? HOT : NOT_HOT);
            return hot;
        }
    }

    @Nullable
    private static Answers answers;

    private HeatSources() {}

    /** Must be called when tags change. */
    static void forget() {
        answers = null;
    }

    private static Answers answers(ServerLevel level) {
        List<? extends String> ignoredMods = KernConfig.IGNORED_MODS.get();
        if (!level.getServer().isSameThread()) {
            return new Answers(entries, ignoredMods, new Reference2ByteOpenHashMap<>());
        }
        Answers now = answers;
        if (now == null || now.entries != entries || now.ignoredMods != ignoredMods) {
            now = new Answers(entries, ignoredMods, new Reference2ByteOpenHashMap<>());
            answers = now;
        }
        return now;
    }

    static void onDataMaps(DataMapsUpdatedEvent event) {
        if (event.getCause() == DataMapsUpdatedEvent.UpdateCause.SERVER_RELOAD) {
            event.ifRegistry(Registries.BLOCK, blocks -> {
                Map<Block, HeatSource> found = new HashMap<>();
                blocks.getDataMap(HeatSource.DATA_MAP).forEach((key, source) -> found.put(blocks.getOrThrow(key), source));
                entries = compile(found);
            });
        }
    }

    /** A block with a wrong state gives no heat, and the log says why. */
    static Entries compile(Map<Block, HeatSource> sources) {
        Set<BlockState> hot = new ReferenceOpenHashSet<>();
        sources.forEach((block, source) -> hot.addAll(source.state()
                .of(
                        block,
                        wrong -> LOGGER.error(
                                "The data map {} is wrong for {}: this block has no state {}. It gives no heat.",
                                HeatSource.DATA_MAP.id(),
                                BuiltInRegistries.BLOCK.getKey(block),
                                wrong))));
        return new Entries(hot, new ReferenceOpenHashSet<>(sources.keySet()));
    }

    static boolean isNearby(ServerLevel level, BlockPos pos, int radius) {
        Answers givesHeat = answers(level);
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
                    if (section.hasOnlyAir() || !section.maybeHas(givesHeat)) {
                        continue;
                    }
                    int originX = SectionPos.sectionToBlockCoord(chunkX);
                    int originY = SectionPos.sectionToBlockCoord(sectionY);
                    int originZ = SectionPos.sectionToBlockCoord(chunkZ);
                    if (scan(
                            givesHeat,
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
            Answers givesHeat,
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
                            && givesHeat.test(section.getBlockState(x & 15, y & 15, z & 15))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static boolean givesHeat(BlockState state) {
        return isHot(state) && !isIgnored(state.getBlock());
    }

    private static boolean isIgnored(Block block) {
        List<? extends String> mods = KernConfig.IGNORED_MODS.get();
        return !mods.isEmpty() && mods.contains(BuiltInRegistries.BLOCK.getKey(block).getNamespace());
    }

    private static boolean isHot(BlockState state) {
        if (entries.hot.contains(state)) {
            return true;
        }
        if (!state.is(TAG) || entries.blocks.contains(state.getBlock())) {
            return false;
        }
        // Looked up by name: a mod may define its own "lit" property, and states compare properties by identity.
        return !(state.getBlock().getStateDefinition().getProperty("lit") instanceof BooleanProperty lit)
                || state.getValue(lit);
    }
}
