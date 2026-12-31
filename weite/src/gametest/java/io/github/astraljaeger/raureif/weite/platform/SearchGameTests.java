package io.github.astraljaeger.raureif.weite.platform;

import com.mojang.datafixers.util.Pair;
import io.github.astraljaeger.raureif.weite.domain.Factors;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Searches for structures and biomes, with the search of the game itself. */
@GameTestHolder(WeiteMod.ID)
@PrefixGameTestTemplate(false)
public final class SearchGameTests {
    private static final String TEMPLATE = "empty";
    private static final Factors C = new Factors(3, 2, 2);
    private static final long SEED = 42;

    private SearchGameTests() {}

    private static Pair<BlockPos, Holder<Structure>> structure(ServerLevel level, ResourceKey<Structure> structure, int radius) {
        return level.getChunkSource()
                .getGenerator()
                .findNearestMapStructure(
                        level,
                        HolderSet.direct(level.registryAccess().holderOrThrow(structure)),
                        BlockPos.ZERO,
                        radius,
                        false);
    }

    private static Pair<BlockPos, ? extends Holder<?>> biome(ServerLevel level) {
        return level.findClosestBiome3d(biome -> biome.is(Biomes.MUSHROOM_FIELDS), BlockPos.ZERO.atY(64), 1_000, 32, 64);
    }

    /** With time enough, the limit changes nothing. */
    @GameTest(template = TEMPLATE)
    public static void findsTheSameAsTheGame(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(SEED)) {
            ResourceKey<Level> dimension = TestLevels.next();
            levels.world(C, List.of(dimension));
            levels.set(WeiteConfig.LIMIT, WeiteConfig.Limit.NEVER);
            levels.set(WeiteConfig.MAX_SECONDS, 600);
            ServerLevel level = levels.level(dimension, levels.overworld());
            Supplier<List<Object>> search = () -> List.of(
                    structure(level, BuiltinStructures.ANCIENT_CITY, 100),
                    level.findClosestBiome3d(biome -> biome.is(Biomes.RIVER), BlockPos.ZERO.atY(64), 6_400, 32, 64));
            List<Object> usual = search.get();
            levels.set(WeiteConfig.LIMIT, WeiteConfig.Limit.LARGER_WORLDS);
            helper.assertValueEqual(search.get(), usual, "results with a limit");
        }
        helper.succeed();
    }

    /** There are no mushroom fields close by with this seed. */
    @GameTest(template = TEMPLATE)
    public static void givesUpInTimeButOnlyWhereItShould(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper).seed(SEED)) {
            ResourceKey<Level> larger = TestLevels.next();
            ResourceKey<Level> usual = TestLevels.next();
            levels.world(C, List.of(larger));
            levels.set(WeiteConfig.MAX_SECONDS, 1);
            ServerLevel level = levels.level(larger, levels.overworld());
            ServerLevel other = levels.level(usual, levels.overworld());
            AtomicInteger places = levels.clock(1);
            helper.assertTrue(
                    structure(level, BuiltinStructures.WOODLAND_MANSION, 100) != null, "no mansion, so this proves nothing");
            // From now on, a second is just enough to find it.
            long look = 1_000_000_000L / places.get();
            levels.clock(look);
            helper.assertTrue(structure(level, BuiltinStructures.WOODLAND_MANSION, 100) != null, "gives up although there is time");
            AtomicInteger looks = levels.clock(look);
            helper.assertTrue(biome(level) == null, "found mushrooms in a second");
            helper.assertTrue(looks.get() <= places.get() + 3, "goes on when the time is over: " + looks);
            // All searches of a tick share the time, and this is still the same one.
            helper.assertTrue(
                    structure(level, BuiltinStructures.WOODLAND_MANSION, 100) == null, "found a mansion without enough time left");
            // Without larger biomes, all is as in the game, and so it is if somebody wants that.
            looks = levels.clock(look);
            biome(other);
            helper.assertValueEqual(looks.get(), 0, "looks at the clock in a usual dimension");
            levels.set(WeiteConfig.LIMIT, WeiteConfig.Limit.ALWAYS);
            looks = levels.clock(look);
            helper.assertTrue(biome(other) == null && looks.get() > 0, "has not given up, but should always");
            levels.set(WeiteConfig.LIMIT, WeiteConfig.Limit.NEVER);
            looks = levels.clock(look);
            biome(level);
            helper.assertValueEqual(looks.get(), 0, "looks at the clock, but should never");
        }
        helper.succeed();
    }
}
