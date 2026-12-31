package io.github.astraljaeger.raureif.wege.platform;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.wege.domain.Compass;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** What players see, also those without this mod. */
@GameTestHolder(WegeMod.ID)
@PrefixGameTestTemplate(false)
public final class PlayerGameTests {
    private static final String TEMPLATE = "empty";

    private PlayerGameTests() {}

    /** Kinds of structures are registered, but the game never tells a client about them. */
    @GameTest(template = TEMPLATE)
    public static void nobodyElseNeedsTheMod(GameTestHelper helper) {
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
            if (registry.doesSync()) {
                registry.keySet().stream()
                        .filter(id -> id.getNamespace().equals(WegeMod.ID))
                        .forEach(id -> helper.fail("a client would need: " + id + " in " + registry.key().location()));
            }
        }
        Map<?, Map<?, ?>> payloads = ObfuscationReflectionHelper.getPrivateValue(NetworkRegistry.class, null, "PAYLOAD_REGISTRATIONS");
        helper.assertFalse(payloads.isEmpty(), "this looks at the wrong place");
        payloads.values().forEach(all -> all.keySet()
                .forEach(id -> helper.assertFalse(id.toString().startsWith(WegeMod.ID + ":"), "message " + id)));
        helper.assertTrue(
                ModConfigs.getConfigSet(ModConfig.Type.SERVER).stream()
                        .noneMatch(config -> config.getModId().equals(WegeMod.ID)),
                "a server would send its settings");
        helper.succeed();
    }

    private static JsonObject language(String name) {
        try (InputStream file = WegeMod.class.getResourceAsStream("/assets/raureif_wege/lang/" + name + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = TEMPLATE)
    public static void allTextsExist(GameTestHelper helper) {
        JsonObject english = language("en_us");
        JsonObject german = language("de_de");
        helper.assertValueEqual(german.keySet(), english.keySet(), "keys in German");
        for (Compass direction : Compass.values()) {
            helper.assertTrue(
                    english.has("sign.raureif_wege." + direction.name().toLowerCase(Locale.ROOT)), "no text for " + direction);
        }
        for (String key : english.keySet()) {
            for (JsonObject language : new JsonObject[] {english, german}) {
                String text = language.get(key).getAsString();
                // The game cuts off what is longer.
                helper.assertTrue(!key.startsWith("sign.") || width(text.replace("%s", "1500")) <= 90, "too long for a sign: " + text);
                helper.assertValueEqual(text.contains("%s"), english.get(key).getAsString().contains("%s"), "values in " + key);
            }
        }
        Set<String> settings = new TreeSet<>();
        addNames(WegeConfig.SPEC.getValues(), settings);
        for (String setting : settings) {
            helper.assertTrue(english.has("raureif_wege.configuration." + setting), "no text for the setting " + setting);
        }
        helper.succeed();
    }

    /** In pixels, with the font of the game. */
    private static int width(String text) {
        return text.chars()
                .map(letter -> switch (letter) {
                    case 'i' -> 2;
                    case 'l' -> 3;
                    case 't', 'I', ' ' -> 4;
                    case 'f', 'k' -> 5;
                    case '~' -> 7;
                    default -> 6;
                })
                .sum();
    }

    private static void addNames(UnmodifiableConfig section, Set<String> names) {
        section.entrySet().forEach(entry -> {
            names.add(entry.getKey());
            if (!(entry.getValue() instanceof ModConfigSpec.ConfigValue<?>)
                    && entry.getValue() instanceof UnmodifiableConfig inner) {
                addNames(inner, names);
            }
        });
    }
}
