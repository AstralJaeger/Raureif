package io.github.astraljaeger.raureif.kern.platform;

import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The same as with the stand-ins, but with the biomes of the real mod. */
@GameTestHolder("raureif_packtest_world")
@PrefixGameTestTemplate(false)
public final class PackWorldGameTests {
    private PackWorldGameTests() {}

    @GameTest(template = "empty", batch = "biome_climate")
    public static void biomesOfTerralithAreCorrected(GameTestHelper helper) {
        BiomeClimateGameTests.assertTemperatures(helper, BiomeClimateGameTests.TERRALITH);
        BiomeClimateGameTests.assertTemperatures(
                helper, Map.of("minecraft:windswept_savanna", 19f, "minecraft:savanna_plateau", 19f));
        helper.succeed();
    }
}
