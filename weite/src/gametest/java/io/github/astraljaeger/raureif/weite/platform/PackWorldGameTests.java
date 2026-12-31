package io.github.astraljaeger.raureif.weite.platform;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.weite.domain.Factors;
import io.github.astraljaeger.raureif.weite.domain.Part;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Weite with the noises and biomes of Terralith and Tectonic, which Lithostitched puts into the world. */
@GameTestHolder("raureif_packtest_world")
@PrefixGameTestTemplate(false)
public final class PackWorldGameTests {
    private static final Factors C = new Factors(3, 2, 2);

    private PackWorldGameTests() {}

    /** Terralith replaces this file of the game. A new world reads it, but not the one for tests, which is always flat. */
    private static LevelStem overworld(TestLevels levels) {
        ResourceLocation file = ResourceLocation.withDefaultNamespace("dimension/overworld.json");
        try (Reader reader = levels.server.getResourceManager().openAsReader(file)) {
            return LevelStem.CODEC
                    .parse(levels.server.registryAccess().createSerializationContext(JsonOps.INSTANCE), JsonParser.parseReader(reader))
                    .getOrThrow();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void theRealLandIsLarger(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(42)) {
            ResourceKey<Level> name = TestLevels.next();
            ResourceKey<Level> other = TestLevels.next();
            WorldFactors world = levels.world(C, List.of(name));
            LevelStem stem = overworld(levels);
            ServerLevel larger = levels.level(name, stem);
            ServerLevel usual = levels.level(other, stem);
            helper.assertValueEqual(
                    world.sizes().get(name), new WorldFactors.Size(C, C, WorldFactors.Note.LARGER), "what is written down");
            helper.assertFalse(world.hasProblem(), "a problem");

            RandomState large = larger.getChunkSource().randomState();
            RandomState normal = usual.getChunkSource().randomState();
            Map<ResourceKey<NormalNoise.NoiseParameters>, Part> parts =
                    Stretching.parts(NoiseGameTests.settings(stem).noiseRouter());
            helper.assertTrue(parts.values().containsAll(List.of(Part.values())), "parts: " + parts);
            parts.forEach((noise, part) -> NoiseGameTests.assertLarger(helper, large, normal, noise, C.of(part)));

            long own = biomes(stem).filter(biome -> biome.startsWith("terralith:")).count();
            helper.assertTrue(own > 80, "biomes of Terralith: " + own);
            // The climate itself has a third of the borders. Biomes have more, as coasts, rivers and single peaks keep their size.
            int zonesBefore = borders(at -> band(normal, at));
            int zonesAfter = borders(at -> band(large, at));
            int before = borders(at -> biome(usual, normal, at));
            int after = borders(at -> biome(larger, large, at));
            LogUtils.getLogger()
                    .info("Weite: {} borders of climate zones and now {}, {} of biomes and now {}", zonesBefore, zonesAfter, before, after);
            helper.assertTrue(
                    zonesBefore > 50 && zonesAfter < zonesBefore * 0.5,
                    "borders of climate zones: " + zonesBefore + ", and now " + zonesAfter);
            helper.assertTrue(after < before, "borders of biomes: " + before + ", and now " + after);
        }
        helper.succeed();
    }

    private static Stream<String> biomes(LevelStem stem) {
        return stem.generator().getBiomeSource().possibleBiomes().stream().map(Holder::getRegisteredName);
    }

    /** One of the five that biomes are chosen by, from frozen to hot. */
    private static Object band(RandomState state, BlockPos pos) {
        double value = state.sampler()
                .temperature()
                .compute(new DensityFunction.SinglePointContext(pos.getX(), pos.getY(), pos.getZ()));
        return value < -0.45 ? 0 : value < -0.15 ? 1 : value < 0.2 ? 2 : value < 0.55 ? 3 : 4;
    }

    private static Object biome(ServerLevel level, RandomState state, BlockPos pos) {
        return level.getChunkSource()
                .getGenerator()
                .getBiomeSource()
                .getNoiseBiome(
                        QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ()), state.sampler());
    }

    /** How often something changes on a few straight ways of 40,000 blocks. */
    private static int borders(Function<BlockPos, Object> what) {
        int borders = 0;
        for (int z = -30_000; z <= 30_000; z += 10_000) {
            Object last = null;
            for (int x = -20_000; x <= 20_000; x += 32) {
                Object next = what.apply(new BlockPos(x, 80, z));
                if (last != null && !next.equals(last)) {
                    borders++;
                }
                last = next;
            }
        }
        return borders;
    }

    /** Whole chunks, with all that these mods put into them. */
    @GameTest(template = "empty", timeoutTicks = 1_200)
    public static void chunksOfTheLargerLandAreMade(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(42)) {
            ResourceKey<Level> name = TestLevels.next();
            levels.world(C, List.of(name));
            ServerLevel level = levels.level(name, overworld(levels));
            for (int i = 0; i < 3; i++) {
                ChunkAccess chunk = level.getChunk(i * 700, i * -900, ChunkStatus.FULL);
                BlockPos middle = chunk.getPos().getMiddleBlockPosition(0);
                int height = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, middle.getX(), middle.getZ());
                helper.assertTrue(height > level.getMinBuildHeight() + 10, "no land at " + chunk.getPos());
            }
            BlockPos start = MildStart.find(level);
            helper.assertTrue(
                    start == null || !level.getBiome(start).is(MildStart.NO_START), "players would begin in " + start);
        }
        helper.succeed();
    }
}
