package io.github.astraljaeger.raureif.wasser.platform;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The same as with the stand-ins, but with the biomes and tags of the real mod. */
@GameTestHolder("raureif_packtest_world")
@PrefixGameTestTemplate(false)
public final class PackWorldGameTests {
    private PackWorldGameTests() {}

    @GameTest(template = "empty")
    public static void biomesOfTerralithAreCorrected(GameTestHelper helper) {
        WaterDataGameTests.assertTerralith(helper);
        helper.succeed();
    }
}
