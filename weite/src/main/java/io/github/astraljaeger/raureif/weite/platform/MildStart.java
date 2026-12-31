package io.github.astraljaeger.raureif.weite.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.weite.domain.Land;
import io.github.astraljaeger.raureif.weite.domain.Rings;
import io.github.astraljaeger.raureif.weite.domain.StartRule;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.MiscOverworldFeatures;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.PlayerRespawnLogic;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Where players begin in a new, larger world. The game takes the first good place without looking at the climate, which can now
 * be the middle of a very large desert. If it finds no land, it even begins in the ocean, far away from any coast.
 */
final class MildStart {
    static final TagKey<Biome> NO_START =
            TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(WeiteMod.ID, "no_start"));

    /** With enough mild land this close, on the same side of the sea, players begin where the game wants, in blocks. */
    static final int NEAR = 500;

    private static final int NEAR_STEP = 50;

    /** The game looks for dry ground in 5 chunks around its start. */
    private static final int REACH_OF_THE_GAME = 80;

    /** Farther away, nobody looks. */
    private static final int FARTHEST = 6_000;

    private static final int STEP = 125;

    /** High enough above the sea to be out of most hills, where there could be the biome of a cave. */
    private static final int ABOVE_SEA = 16;

    /** Players begin at a random place within 10 blocks, and that is around a column up to 7 blocks from the middle of a chunk. */
    private static final int AROUND = 17;

    /** So that a world is never created slowly: each needs some heights, and for the last ones whole chunks. */
    private static final int MOST_GROUNDS = 64;

    private static final int MOST_CHUNKS = 3;

    private final ServerLevel level;
    private final ChunkGenerator generator;
    private final RandomState state;
    private int grounds;
    private int chunks;

    @Nullable
    private BlockPos found;

    private MildStart(ServerLevel level) {
        this.level = level;
        generator = level.getChunkSource().getGenerator();
        state = level.getChunkSource().randomState();
    }

    /** Last of all mods, and not at all if one of them has already chosen a place. */
    static void onCreateSpawn(LevelEvent.CreateSpawnPosition event) {
        WorldFactors world = WorldFactors.current();
        ServerLevelData data = event.getSettings();
        if (!WeiteConfig.MILD_START.getAsBoolean()
                || !(event.getLevel() instanceof ServerLevel level)
                || !level.dimension().equals(Level.OVERWORLD)
                || world == null
                || world.isOlder()
                || !world.isLarger(level.dimension())
                || !data.getSpawnPos().equals(BlockPos.ZERO)) {
            return;
        }
        BlockPos start = find(level);
        if (start != null) {
            data.setSpawn(start, 0f);
            event.setCanceled(true);
            // The game does not do that any more.
            if (level.getServer().getWorldData().worldGenOptions().generateBonusChest()) {
                placeBonusChest(level, start);
            }
        }
    }

    /** @return null if the choice of the game is fine, or nothing better is in reach */
    @Nullable
    static BlockPos find(ServerLevel level) {
        BlockPos usual = level.getChunkSource().randomState().sampler().findSpawnPosition();
        MildStart search = new MildStart(level);
        if (search.isRoomy(usual) && search.isDry(usual)) {
            return null;
        }
        Optional<Rings.Place> place = Rings.find(
                0,
                FARTHEST,
                STEP,
                next -> search.land(usual, next) == Land.MILD
                        && search.isRoomy(usual.offset(next.x(), 0, next.z()))
                        && search.isGood(usual, next));
        if (place.isEmpty() || search.found == null) {
            LogUtils.getLogger().info("Found no mild and even place to begin, so the start is as usual. Looked at {} places and {} chunks, at most {} blocks away.",
                            search.grounds,
                            search.chunks,
                            FARTHEST);
            return null;
        }
        LogUtils.getLogger()
                .info(
                        "Players begin at {}, {} blocks away from the usual start, because there is too little mild land around that.",
                        search.found.toShortString(),
                        Math.round(Math.sqrt(search.found.distSqr(usual.atY(search.found.getY())))));
        return search.found;
    }

    private boolean isRoomy(BlockPos from) {
        return Land.isRoomy(NEAR, NEAR_STEP, place -> land(from, place));
    }

    /** Whether the game finds a place that is not below water. */
    private boolean isDry(BlockPos start) {
        return Rings.find(
                        0,
                        REACH_OF_THE_GAME,
                        16,
                        place -> height(start.getX() + place.x(), start.getZ() + place.z()) >= generator.getSeaLevel())
                .isPresent();
    }

    /** Only asks the noises, which is fast. */
    private Land land(BlockPos from, Rings.Place place) {
        Holder<Biome> biome = generator
                .getBiomeSource()
                .getNoiseBiome(
                        QuartPos.fromBlock(from.getX() + place.x()),
                        QuartPos.fromBlock(generator.getSeaLevel() + ABOVE_SEA),
                        QuartPos.fromBlock(from.getZ() + place.z()),
                        state.sampler());
        if (biome.is(BiomeTags.IS_OCEAN) || biome.is(Tags.Biomes.IS_OCEAN)) {
            return Land.SEA;
        }
        return isMild(biome) ? Land.MILD : Land.HARSH;
    }

    private static boolean isMild(Holder<Biome> biome) {
        return !biome.is(NO_START)
                && StartRule.isMild(
                        biome.value().getBaseTemperature(), biome.value().hasPrecipitation());
    }

    /** Dry and gentle ground, first as the noises say, and then in the chunk itself. */
    private boolean isGood(BlockPos from, Rings.Place place) {
        if (grounds >= MOST_GROUNDS || chunks >= MOST_CHUNKS) {
            return true; // ends the search, with nothing found
        }
        grounds++;
        ChunkPos chunk = new ChunkPos(from.offset(place.x(), 0, place.z()));
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        int[] heights = {
            height(x, z),
            height(x - AROUND, z - AROUND),
            height(x + AROUND, z - AROUND),
            height(x - AROUND, z + AROUND),
            height(x + AROUND, z + AROUND)
        };
        if (!StartRule.isGentle(heights, generator.getSeaLevel())) {
            return false;
        }
        chunks++;
        // The noises know nothing about caves that are open at the top, or trees.
        return Rings.find(0, 7, 1, column -> {
                    BlockPos pos = PlayerRespawnLogic.getOverworldRespawnPos(level, x + column.x(), z + column.z());
                    if (pos == null
                            || Math.abs(pos.getY() - heights[0]) > StartRule.GENTLE / 2
                            || level.getBlockState(pos.below()).is(BlockTags.LEAVES) // for the game, that is ground
                            || !isMild(level.getBiome(pos))) { // it can be on the other side of a border
                        return false;
                    }
                    found = pos;
                    return true;
                })
                .isPresent();
    }

    private int height(int x, int z) {
        return generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, state);
    }

    private static void placeBonusChest(ServerLevel level, BlockPos start) {
        level.registryAccess()
                .registry(Registries.CONFIGURED_FEATURE)
                .flatMap(features -> features.getHolder(MiscOverworldFeatures.BONUS_CHEST))
                .ifPresent(chest -> chest.value()
                        .place(level, level.getChunkSource().getGenerator(), level.random, start));
    }
}
