package io.github.astraljaeger.raureif.packtest;

import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A mod that only exists for the runs next to real mods of others. The tests are beside those of the Raureif mod that they are
 * about, in classes called {@code PackGameTests} and {@code PackWorldGameTests}, and only run here.
 */
@Mod(PacktestMod.ID)
public final class PacktestMod {
    public static final String ID = "raureif_packtest";

    /** Otherwise the runs would prove nothing. */
    private static void assertLoaded(GameTestHelper helper, List<String> mods) {
        mods.forEach(mod -> helper.assertTrue(ModList.get().isLoaded(mod), mod + " is missing"));
        helper.succeed();
    }

    @GameTestHolder("raureif_packtest_machines")
    @PrefixGameTestTemplate(false)
    public static final class Machines {
        @GameTest(template = "empty")
        public static void allModsAreThere(GameTestHelper helper) {
            assertLoaded(helper, List.of(System.getProperty("raureif.mods").split(",")));
            assertLoaded(helper, List.of(
                    "create", "mekanism", "mekanismgenerators", "immersiveengineering", "powah", "ironfurnaces", "enderio",
                    "kubejs"));
        }
    }

    /** Cold Sweat switches the heat and cold of Hitze off, so it is not with the machines. */
    @GameTestHolder("raureif_packtest_coldsweat")
    @PrefixGameTestTemplate(false)
    public static final class ColdSweat {
        @GameTest(template = "empty")
        public static void allModsAreThere(GameTestHelper helper) {
            assertLoaded(helper, List.of(System.getProperty("raureif.mods").split(",")));
            assertLoaded(helper, List.of("cold_sweat", "raureif_bruecke_cold_sweat"));
        }
    }

    @GameTestHolder("raureif_packtest_world")
    @PrefixGameTestTemplate(false)
    public static final class World {
        @GameTest(template = "empty")
        public static void allModsAreThere(GameTestHelper helper) {
            assertLoaded(helper, List.of("terralith", "tectonic", "lithostitched"));
        }
    }
}
