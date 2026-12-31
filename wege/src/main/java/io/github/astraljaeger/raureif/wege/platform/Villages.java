package io.github.astraljaeger.raureif.wege.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.wege.domain.Distance;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.heightproviders.ConstantHeight;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Where villages are, or will be, in one dimension. It asks the same rules as the game, in the same order, but never a chunk: no
 * chunk is loaded or made for it, and nothing waits for another thread. So a chunk can ask for a village far away while it is made
 * itself.
 *
 * <p>What it finds out only depends on the seed. So it does not matter if two threads find out the same at once.
 */
final class Villages {
    /** What a sign may point to. */
    static final TagKey<Structure> SIGNPOSTED =
            TagKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(WegeMod.ID, "signposted"));

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Dimensions at the same time. More only means that some of them are looked at twice. */
    private static final int MOST_WORLDS = 8;

    private static final int MOST_KNOWN = 20_000;

    /** How far the middle of a village can be from that of its chunk. */
    private static final int OFF_MIDDLE = 48;

    /** The same for the middle of its first piece and the corner of the chunk. */
    private static final int FARTHEST_MIDDLE = 24;

    private static final int BESIDE = 12;

    /** Replaced as a whole, so nobody ever waits for it. */
    private static volatile List<Villages> worlds = List.of();

    /** Any structure, but a sign only gets one with the tag. */
    record Village(Holder<Structure> structure, int x, int z) {
        /** Such as minecraft:village_desert. */
        ResourceLocation kind() {
            return structure.unwrapKey().orElseThrow().location();
        }
    }

    private record Candidate(StructureSet set, int index, ChunkPos chunk, double distance) {}

    private final RandomState world;
    private final ChunkGeneratorStructureState state;
    private final List<StructureSet> sets;
    private final List<Map<Long, Optional<Village>>> known = new ArrayList<>();

    private Villages(Structure.GenerationContext context) {
        world = context.randomState();
        // Its own, because that of the dimension is out of reach here. Both only depend on the seed and the datapacks.
        state = context.chunkGenerator()
                .createState(
                        context.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET), context.randomState(), context.seed());
        sets = state.possibleStructureSets().stream()
                .map(Holder::value)
                .filter(set -> set.structures().stream().anyMatch(entry -> entry.structure().is(SIGNPOSTED)))
                .filter(set -> isPredictable(set.placement()))
                .toList();
        sets.forEach(set -> known.add(new ConcurrentHashMap<>()));
    }

    static Villages of(Structure.GenerationContext context) {
        for (Villages villages : worlds) {
            if (villages.world == context.randomState()) {
                return villages;
            }
        }
        Villages added = new Villages(context);
        List<Villages> next = new ArrayList<>();
        next.add(added);
        worlds.stream().limit(MOST_WORLDS - 1).forEach(next::add);
        worlds = List.copyOf(next);
        return added;
    }

    /** After a server has stopped, or read its datapacks again. */
    static void forget() {
        worlds = List.of();
    }

    static int knownWorlds() {
        return worlds.size();
    }

    /**
     * Whether it is sure where such structures are. Other kinds of placement can depend on anything, and to ask for the rings of
     * strongholds means to wait for other threads.
     */
    @SuppressWarnings("deprecation") // exclusion zones, which the game itself still uses
    static boolean isPredictable(StructurePlacement placement) {
        return placement.getClass() == RandomSpreadStructurePlacement.class
                && placement
                        .exclusionZone()
                        .map(zone -> isPredictable(zone.otherSet().value().placement()))
                        .orElse(true);
    }

    /** Whether a village may be that close. Never wrong if there is one, and sometimes if there is none. */
    boolean couldBeWithin(Structure.GenerationContext context, int x, int z, int range) {
        return candidates(context, x, z, range).stream()
                .anyMatch(candidate -> couldBeThere(candidate.set, biomes(context, candidate.chunk)));
    }

    /** All places where the game will try to put one, the nearest first. */
    private List<Candidate> candidates(Structure.GenerationContext context, int x, int z, int range) {
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < sets.size(); i++) {
            RandomSpreadStructurePlacement placement =
                    (RandomSpreadStructurePlacement) sets.get(i).placement();
            int size = placement.spacing() * 16;
            int reach = range + OFF_MIDDLE;
            for (int cellX = Math.floorDiv(x - reach, size); cellX <= Math.floorDiv(x + reach, size); cellX++) {
                for (int cellZ = Math.floorDiv(z - reach, size); cellZ <= Math.floorDiv(z + reach, size); cellZ++) {
                    ChunkPos chunk = placement.getPotentialStructureChunk(
                            context.seed(), cellX * placement.spacing(), cellZ * placement.spacing());
                    double distance = Distance.between(x, z, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
                    if (distance <= reach && placement.isStructureChunk(state, chunk.x, chunk.z)) {
                        candidates.add(new Candidate(sets.get(i), i, chunk, distance));
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(Candidate::distance));
        return candidates;
    }

    /** @param range in blocks */
    @Nullable
    Village nearest(Structure.GenerationContext context, int x, int z, int range) {
        for (Candidate candidate : candidates(context, x, z, range)) {
            // One look is enough here. If it is wrong at the border of a biome, the sign points to the next village.
            if (couldBeThere(candidate.set, List.of(middle(context, candidate.chunk)))) {
                // To ask the game takes several milliseconds, so only once. Almost all that get this far are really there.
                Village village = at(context, candidate);
                return village != null && Distance.between(x, z, village.x, village.z) <= range ? village : null;
            }
        }
        return null;
    }

    /** Only by the biomes around the place, which is fast. */
    private static boolean couldBeThere(StructureSet set, List<Holder<Biome>> biomes) {
        return set.structures().stream()
                .anyMatch(entry -> entry.structure().is(SIGNPOSTED) && couldBeThere(entry.structure().value(), biomes));
    }

    private static boolean couldBeThere(Structure structure, List<Holder<Biome>> biomes) {
        // Nobody knows where other kinds look, or those below the ground or in the sky.
        return !(structure instanceof JigsawStructure jigsaw)
                || !beginsOnTheGround(jigsaw)
                || biomes.stream().anyMatch(structure.biomes()::contains);
    }

    private static boolean beginsOnTheGround(JigsawStructure structure) {
        return structure.projectStartToHeightmap.isPresent()
                && structure.startHeight instanceof ConstantHeight height
                && height.getValue() instanceof VerticalAnchor.Absolute above
                && above.y() == 0;
    }

    private static Holder<Biome> middle(Structure.GenerationContext context, ChunkPos chunk) {
        int x = chunk.getMinBlockX();
        int z = chunk.getMinBlockZ();
        return Ground.biome(context, x, Ground.surface(context, x, z), z);
    }

    /**
     * The game looks at the middle of the first piece. That is at most 24 blocks from the corner of the chunk, because no piece is
     * larger than 48.
     */
    private static List<Holder<Biome>> biomes(Structure.GenerationContext context, ChunkPos chunk) {
        int y = Ground.surface(context, chunk.getMinBlockX(), chunk.getMinBlockZ());
        List<Holder<Biome>> biomes = new ArrayList<>();
        for (int x = -FARTHEST_MIDDLE; x <= FARTHEST_MIDDLE; x += BESIDE) {
            for (int z = -FARTHEST_MIDDLE; z <= FARTHEST_MIDDLE; z += BESIDE) {
                biomes.add(Ground.biome(context, chunk.getMinBlockX() + x, y, chunk.getMinBlockZ() + z));
            }
        }
        return biomes;
    }

    @Nullable
    private Village at(Structure.GenerationContext context, Candidate candidate) {
        Map<Long, Optional<Village>> villages = known.get(candidate.index);
        long key = candidate.chunk.toLong();
        Optional<Village> village = villages.get(key);
        if (village == null) {
            village = Optional.ofNullable(find(context, state, candidate.set, candidate.chunk))
                    .filter(found -> found.structure.is(SIGNPOSTED));
            if (villages.size() >= MOST_KNOWN) {
                villages.clear();
            }
            villages.put(key, village);
        }
        return village.orElse(null);
    }

    /** As {@code ChunkGenerator.createStructures}, but only for the first piece, which decides whether there is a structure. */
    @Nullable
    static Village find(
            Structure.GenerationContext context, ChunkGeneratorStructureState state, StructureSet set, ChunkPos chunk) {
        if (!set.placement().isStructureChunk(state, chunk.x, chunk.z)) {
            return null;
        }
        List<StructureSet.StructureSelectionEntry> left = new ArrayList<>(set.structures());
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(context.seed(), chunk.x, chunk.z);
        List<Holder<Biome>> biomes = biomes(context, chunk);
        int weights = left.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
        while (!left.isEmpty()) {
            int index = 0;
            if (set.structures().size() > 1) {
                int choice = random.nextInt(weights) - left.get(0).weight();
                while (choice >= 0) {
                    choice -= left.get(++index).weight();
                }
            }
            StructureSet.StructureSelectionEntry entry = left.remove(index);
            weights -= entry.weight();
            if (!couldBeThere(entry.structure().value(), biomes)) {
                continue;
            }
            Optional<Structure.GenerationStub> start;
            try {
                start = start(context, entry.structure().value(), chunk);
            } catch (RuntimeException e) {
                // The game will have the same problem when somebody goes there, and can say more about it.
                LOGGER.warn("Nobody can say whether there is a {} at {}", entry.structure().getRegisteredName(), chunk, e);
                return null;
            }
            if (start.isPresent()) {
                return new Village(
                        entry.structure(), start.get().position().getX(), start.get().position().getZ());
            }
        }
        return null;
    }

    private static Optional<Structure.GenerationStub> start(
            Structure.GenerationContext context, Structure structure, ChunkPos chunk) {
        Structure.GenerationContext there = new Structure.GenerationContext(
                context.registryAccess(),
                context.chunkGenerator(),
                context.biomeSource(),
                context.randomState(),
                context.structureTemplateManager(),
                context.seed(),
                chunk,
                context.heightAccessor(),
                structure.biomes()::contains);
        // One made of jigsaws has at least its first piece, unless a pack has set its size to 0. Others may turn out to be empty.
        return structure.findValidGenerationPoint(there)
                .filter(start -> structure instanceof JigsawStructure jigsaw
                        ? jigsaw.maxDepth > 0
                        : !start.getPiecesBuilder().isEmpty());
    }
}
