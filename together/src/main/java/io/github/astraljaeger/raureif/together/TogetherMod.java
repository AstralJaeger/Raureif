package io.github.astraljaeger.raureif.together;

import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A mod that only exists for the run with all Raureif mods. Tests that need the inside of a mod are in the tests of that mod,
 * with the ID of this one, so that they only run here.
 */
@Mod(TogetherMod.ID)
@GameTestHolder(TogetherMod.ID)
@PrefixGameTestTemplate(false)
public final class TogetherMod {
    public static final String ID = "raureif_together";

    /** Otherwise this run would prove nothing. */
    @GameTest(template = "empty")
    public static void allModsAreThere(GameTestHelper helper) {
        List<String> mods = List.of(System.getProperty("raureif.mods").split(","));
        helper.assertTrue(mods.size() >= 3, "too few mods: " + mods);
        mods.forEach(mod -> helper.assertTrue(ModList.get().isLoaded(mod), mod + " is missing"));
        helper.succeed();
    }
}
