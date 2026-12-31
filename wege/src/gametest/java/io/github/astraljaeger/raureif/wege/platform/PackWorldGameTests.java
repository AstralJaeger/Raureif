package io.github.astraljaeger.raureif.wege.platform;

import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Remains and signs in the land of Terralith and Tectonic. */
@GameTestHolder("raureif_packtest_world")
@PrefixGameTestTemplate(false)
public final class PackWorldGameTests {
    private PackWorldGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 6_000)
    public static void signsTellTheTruth(GameTestHelper helper) {
        RemainGameTests.assertTrue(helper, new TestLevels(helper).seed(5), 8);
        helper.succeed();
    }

    /** Terralith adds villages of its own to the set of the game. */
    @GameTest(template = "empty", timeoutTicks = 2_400)
    public static void theGamePutsVillagesThere(GameTestHelper helper) {
        VillageGameTests.assertSame(helper, 12, List.of(BuiltinStructureSets.VILLAGES));
        helper.succeed();
    }
}
