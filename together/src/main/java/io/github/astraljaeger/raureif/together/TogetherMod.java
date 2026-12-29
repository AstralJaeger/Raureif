package io.github.astraljaeger.raureif.together;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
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

    /** The code in the wiki is that of the examples, which other tests run. */
    @GameTest(template = "empty")
    public static void wikiShowsTheExamples(GameTestHelper helper) throws IOException {
        Path repository = Path.of(System.getProperty("raureif.repository"));
        int found = 0;
        try (Stream<Path> files = Files.find(
                repository, 12, (path, file) -> path.toString().replace('\\', '/').matches(".*/src/gametest/.*/example/\\w+\\.java"))) {
            for (Path file : files.toList()) {
                String code = Files.readString(file);
                String example = code.substring(code.indexOf("// In the constructor of your mod")).strip();
                try (Stream<Path> pages = Files.list(repository.resolve("wiki/api"))) {
                    boolean isShown = false;
                    for (Path page : pages.toList()) {
                        isShown |= Files.readString(page).contains(example);
                    }
                    helper.assertTrue(isShown, "the wiki shows something else than " + file.getFileName());
                }
                found++;
            }
        }
        helper.assertValueEqual(found, 4, "examples");
        helper.succeed();
    }
}
