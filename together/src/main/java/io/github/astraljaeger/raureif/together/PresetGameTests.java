package io.github.astraljaeger.raureif.together;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The settings files for packs in the folder {@code presets}. NeoForge replaces what it does not know with defaults, so
 * nobody would notice that one is out of date.
 */
@GameTestHolder(TogetherMod.ID)
@PrefixGameTestTemplate(false)
public final class PresetGameTests {
    private static final String TEMPLATE = "empty";

    /** Set by the build. */
    private static final Path REPOSITORY = Path.of(System.getProperty("raureif.repository"));

    /** The name of a file, and what is in it. */
    private static final Pattern IN_WIKI = Pattern.compile("`(presets/[^`]+)`[^\n]*\n\n```toml\n(.*?)```", Pattern.DOTALL);

    private PresetGameTests() {}

    /** By their path in the repository. */
    private static Map<String, String> files() throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> all = Files.walk(REPOSITORY.resolve("presets"))) {
            for (Path file : all.filter(Files::isRegularFile)
                    .filter(file -> !file.getFileName().toString().startsWith(".")) // of the operating system
                    .toList()) {
                files.put(REPOSITORY.relativize(file).toString().replace('\\', '/'), Files.readString(file));
            }
        }
        return files;
    }

    /** All settings of a file or of a mod, with their path. */
    private static Map<String, Object> flat(UnmodifiableConfig config) {
        Map<String, Object> flat = new TreeMap<>();
        for (UnmodifiableConfig.Entry entry : config.entrySet()) {
            if (entry.getValue() instanceof UnmodifiableConfig section) {
                flat(section).forEach((path, inner) -> flat.put(entry.getKey() + "." + path, inner));
            } else {
                flat.put(entry.getKey(), entry.getValue());
            }
        }
        return flat;
    }

    private static Map<String, Object> settings(String fileName) {
        ModConfig config = ModConfigs.getFileMap().get(fileName);
        return config != null && config.getType() != ModConfig.Type.CLIENT
                ? flat(((ModConfigSpec) config.getSpec()).getSpec())
                : Map.of();
    }

    @GameTest(template = TEMPLATE)
    public static void presetsHoldOnlyWhatDiffers(GameTestHelper helper) throws IOException {
        Map<String, String> files = files();
        helper.assertFalse(files.isEmpty(), "no presets");
        files.forEach((path, content) -> {
            helper.assertTrue(path.matches("presets/[a-z]+/[a-z_]+-(server|common)\\.toml"), "place of " + path);
            Map<String, Object> known = settings(path.substring(path.lastIndexOf('/') + 1));
            helper.assertFalse(known.isEmpty(), "no mod has a file with the name of " + path);
            Map<String, Object> preset = flat(new TomlParser().parse(content));
            helper.assertFalse(preset.isEmpty(), "nothing in " + path);
            preset.forEach((name, value) -> {
                helper.assertTrue(
                        known.get(name) instanceof ModConfigSpec.ValueSpec, "unknown setting " + name + " in " + path);
                ModConfigSpec.ValueSpec setting = (ModConfigSpec.ValueSpec) known.get(name);
                helper.assertTrue(setting.test(value), name + " cannot be " + value + " in " + path);
                helper.assertFalse(
                        isSame(setting.getDefault(), value), name + " is " + value + " by default, so not for " + path);
            });
        });
        helper.assertTrue(isSame(TimeUnit.DAYS, "DAYS") && isSame(1.0, 1), "how files write some values");
        helper.assertFalse(isSame(TimeUnit.DAYS, "HOURS") || isSame(1.5, 1), "other values");
        helper.succeed();
    }

    /** Files write the values of an enum as text, and can leave out the decimals of a number. */
    private static boolean isSame(Object setting, Object value) {
        return setting instanceof Number a && value instanceof Number b
                ? a.doubleValue() == b.doubleValue()
                : setting instanceof Enum<?> choice ? choice.name().equalsIgnoreCase(value.toString()) : setting.equals(value);
    }

    /** The wiki is the way for packs that have settings files already. */
    @GameTest(template = TEMPLATE)
    public static void wikiShowsThePresets(GameTestHelper helper) throws IOException {
        Map<String, String> shown = new TreeMap<>();
        Matcher matcher = IN_WIKI.matcher(Files.readString(REPOSITORY.resolve("wiki/packs/presets.md")));
        while (matcher.find()) {
            helper.assertTrue(shown.put(matcher.group(1), matcher.group(2)) == null, "twice: " + matcher.group(1));
        }
        helper.assertValueEqual(shown, files(), "presets in the wiki");
        helper.succeed();
    }

    /** What the presets are for, also when there are more events, or another number of days in a season. */
    @GameTest(template = TEMPLATE)
    public static void presetsFitTheirWorlds(GameTestHelper helper) throws IOException {
        Map<String, String> files = files();
        Map<String, Object> underground =
                flat(new TomlParser().parse(files.get("presets/underground/raureif_wetter-server.toml")));
        List<String> limits = settings("raureif_wetter-server.toml").keySet().stream()
                .filter(name -> name.startsWith("events.max"))
                .toList();
        helper.assertTrue(limits.size() >= 6, "limits of events: " + limits);
        for (String limit : limits) {
            helper.assertValueEqual(underground.get(limit), 0, limit + " underground");
        }
        Object usual = ((ModConfigSpec.ValueSpec) settings("raureif_kern-server.toml").get("calendar.seasonLengthDays"))
                .getDefault();
        helper.assertValueEqual(
                flat(new TomlParser().parse(files.get("presets/skyblock/raureif_kern-server.toml")))
                        .get("calendar.startDay"),
                (int) usual / 2 + 1,
                "the middle of spring for skyblock");
        helper.succeed();
    }
}
