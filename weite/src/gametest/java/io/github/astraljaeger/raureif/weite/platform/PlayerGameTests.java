package io.github.astraljaeger.raureif.weite.platform;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.weite.domain.Factors;
import io.github.astraljaeger.raureif.weite.domain.Part;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.players.ServerOpList;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.level.Level;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** What operators and players see, also those without this mod. */
@GameTestHolder(WeiteMod.ID)
@PrefixGameTestTemplate(false)
public final class PlayerGameTests {
    private static final String TEMPLATE = "empty";
    private static final Factors B = new Factors(3, 2.5, 1);

    private PlayerGameTests() {}

    /** The texts that a command answers with, by key. */
    private static List<Component> answers(GameTestHelper helper, int permission) {
        List<Component> answers = new ArrayList<>();
        CommandSourceStack source = helper.getLevel()
                .getServer()
                .createCommandSourceStack()
                .withPermission(permission)
                .withSource(new CommandSource() {
                    @Override
                    public void sendSystemMessage(Component message) {
                        answers.add(message);
                    }

                    @Override
                    public boolean acceptsSuccess() {
                        return true;
                    }

                    @Override
                    public boolean acceptsFailure() {
                        return true;
                    }

                    @Override
                    public boolean shouldInformAdmins() {
                        return false;
                    }
                });
        helper.getLevel().getServer().getCommands().performPrefixedCommand(source, "raureif biomes");
        return answers;
    }

    private static List<String> keys(List<Component> answers) {
        return answers.stream()
                .map(answer -> answer.getContents() instanceof TranslatableContents text
                        ? text.getKey().replace("commands.raureif_weite.biomes.", "")
                        : answer.getString())
                .toList();
    }

    @GameTest(template = TEMPLATE)
    public static void theCommandShowsTheWorld(GameTestHelper helper) {
        ResourceKey<Level> other = TestLevels.dimension("zoo");
        try (TestLevels levels = new TestLevels(helper)) {
            WorldFactors world = levels.world(B, List.of(Level.OVERWORLD, other));
            helper.assertValueEqual(
                    keys(answers(helper, 2)), List.of("larger", "planned", "larger", "planned", "settings"), "before the dimensions are there");
            world.created(Level.OVERWORLD, EnumSet.allOf(Part.class), Set.of());
            world.created(other, Set.of(Part.CLIMATE), Set.of());
            List<Component> answers = answers(helper, 2);
            helper.assertValueEqual(keys(answers), List.of("larger", "larger", "failed", "settings"), "answers");
            helper.assertValueEqual(
                    answers.get(0).getString(),
                    "minecraft:overworld: climate zones are 3 times as large as usual, mountain areas 2.5 times, and continents and oceans 1 times.",
                    "the Overworld");
            helper.assertTrue(answers.get(1).getString().startsWith("raureif_weite:zoo: climate zones are 3 times as large as usual, mountain areas 1 times"), "what is left");
            helper.assertTrue(answers.get(2).getString().contains("The settings asked for 3, 2.5 and 1."), "what was asked for");
            world.created(Level.OVERWORLD, Set.of(Part.MOUNTAINS), Set.of());
            List<Component> broken = answers(helper, 2);
            helper.assertValueEqual(keys(broken), List.of("larger", "broken", "larger", "failed", "settings"), "a world that broke");
            helper.assertTrue(broken.get(1).getString().contains("does not work any more: climate zones."), "what broke");
            levels.world(Factors.USUAL, List.of(Level.OVERWORLD));
            helper.assertValueEqual(keys(answers(helper, 2)), List.of("all_usual", "settings"), "a usual world");
            WorldFactors.setCurrent(WorldFactors.open(levels.folder(), true, B, List.of(Level.OVERWORLD)));
            helper.assertValueEqual(keys(answers(helper, 2)), List.of("older", "settings"), "an older world");
            helper.assertFalse(keys(answers(helper, 0)).contains("settings"), "a player without rights");
        }
        helper.assertValueEqual(keys(answers(helper, 2)), List.of("usual", "no_noises", "settings"), "this flat world");
        helper.succeed();
    }

    /**
     * Servers and players can have the mod or not. NeoForge compares the messages of mods, everything that is registered, and sends
     * the settings of a server. So there must be nothing of all that.
     */
    @GameTest(template = TEMPLATE)
    public static void nobodyElseNeedsTheMod(GameTestHelper helper) {
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
            registry.keySet().stream()
                    .filter(id -> id.getNamespace().equals(WeiteMod.ID))
                    .forEach(id -> helper.fail("registered: " + id + " in " + registry.key().location()));
        }
        Map<?, Map<?, ?>> payloads = ObfuscationReflectionHelper.getPrivateValue(NetworkRegistry.class, null, "PAYLOAD_REGISTRATIONS");
        helper.assertFalse(payloads.isEmpty(), "this looks at the wrong place");
        payloads.values().forEach(all -> all.keySet()
                .forEach(id -> helper.assertFalse(id.toString().startsWith(WeiteMod.ID + ":"), "message " + id)));
        helper.assertTrue(
                ModConfigs.getConfigSet(ModConfig.Type.SERVER).stream()
                        .noneMatch(config -> config.getModId().equals(WeiteMod.ID)),
                "a server would send its settings");
        helper.succeed();
    }

    private static JsonObject language(String name) {
        try (InputStream file = WeiteMod.class.getResourceAsStream("/assets/raureif_weite/lang/" + name + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Also for players who only see what the server sends. */
    @GameTest(template = TEMPLATE)
    public static void allTextsExist(GameTestHelper helper) {
        JsonObject english = language("en_us");
        JsonObject german = language("de_de");
        helper.assertValueEqual(german.keySet(), english.keySet(), "keys in German");
        for (String key : english.keySet()) {
            helper.assertValueEqual(
                    german.get(key).getAsString().replaceAll("[^%$0-9s]", "").chars().filter(c -> c == '%').count(),
                    english.get(key).getAsString().chars().filter(c -> c == '%').count(),
                    "values in " + key);
        }
        Component text = Texts.of("message.raureif_weite.search_given_up");
        helper.assertTrue(
                text.getContents() instanceof TranslatableContents contents
                        && english.get(contents.getKey()).getAsString().equals(contents.getFallback()),
                "players without the mod would see a key");
        // The language of the server does not matter: it can be that of a player who has opened a world for others.
        helper.assertTrue(text.toString().contains("The search for a place"), "not in English: " + text);
        Set<String> settings = new TreeSet<>();
        addNames(WeiteConfig.SPEC.getValues(), settings);
        for (String setting : settings) {
            helper.assertTrue(english.has("raureif_weite.configuration." + setting), "no text for the setting " + setting);
        }
        helper.succeed();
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

    @GameTest(template = TEMPLATE)
    public static void theDefaultsAreWhatTheMaintainerChose(GameTestHelper helper) {
        helper.assertValueEqual(
                new Factors(WeiteConfig.CLIMATE.getDefault(), WeiteConfig.MOUNTAINS.getDefault(), WeiteConfig.CONTINENTS.getDefault()),
                new Factors(3, 2, 2),
                "factors");
        helper.assertValueEqual(WeiteConfig.dimensions(), List.of(Level.OVERWORLD), "dimensions");
        helper.succeed();
    }

    /** A file can contain {@code nan}, which is not in any range, but NeoForge does not correct it. */
    @GameTest(template = TEMPLATE)
    public static void aSettingThatIsNoNumberStopsNoWorld(GameTestHelper helper) {
        try (TestLevels levels = new TestLevels(helper)) {
            levels.set(WeiteConfig.CLIMATE, Double.NaN);
            helper.assertValueEqual(WeiteConfig.factors().climate(), WeiteConfig.CLIMATE.getDefault(), "climate");
        }
        helper.succeed();
    }

    /** At a villager or a command. Nobody else has to know. Who joins a world with a problem is told if he can do something. */
    @GameTest(template = TEMPLATE)
    public static void playersAreTold(GameTestHelper helper) {
        BlockPos here = helper.absolutePos(new BlockPos(0, 2, 0));
        try (TestLevels levels = new TestLevels(helper)) {
            levels.set(WeiteConfig.LIMIT, WeiteConfig.Limit.ALWAYS);
            levels.set(WeiteConfig.MAX_SECONDS, 1);
            TestPlayer near = new TestPlayer(levels, helper.getLevel(), "weite-near", here.offset(5, 0, 5));
            TestPlayer far = new TestPlayer(levels, helper.getLevel(), "weite-far", here.offset(40, 0, 0));
            near.messages();
            far.messages();
            levels.clock(1_000_000);
            helper.assertTrue(
                    SearchLimit.search(helper.getLevel(), here, () -> SearchLimit.isOver() ? "found" : null) == null, "found something");
            helper.assertValueEqual(near.messages(), List.of(), "a search that ended in time");
            Object nothing = SearchLimit.search(helper.getLevel(), here, () -> {
                while (!SearchLimit.isOver()) {
                    Thread.onSpinWait();
                }
                return null;
            });
            helper.assertTrue(nothing == null, "found something");
            helper.assertValueEqual(near.messages(), List.of("message.raureif_weite.search_given_up"), "close by");
            helper.assertValueEqual(far.messages(), List.of(), "far away");

            WorldFactors world = levels.world(B, List.of(Level.OVERWORLD));
            world.created(Level.OVERWORLD, EnumSet.allOf(Part.class), Set.of());
            ServerOpList operators = levels.server.getPlayerList().getOps();
            operators.add(new ServerOpListEntry(TestPlayer.profile("weite-operator"), 2, false));
            levels.later(() -> operators.remove(TestPlayer.profile("weite-operator")));
            TestPlayer operator = new TestPlayer(levels, helper.getLevel(), "weite-operator", here);
            helper.assertValueEqual(operator.messages(), List.of(), "without a problem");
            world.created(Level.OVERWORLD, Set.of(), Set.of());
            levels.server.getPlayerList().remove(operator.player);
            operator = new TestPlayer(levels, helper.getLevel(), "weite-operator", here);
            helper.assertValueEqual(operator.messages(), List.of("message.raureif_weite.problem"), "an operator who joins");
            TestPlayer guest = new TestPlayer(levels, helper.getLevel(), "weite-guest", here);
            helper.assertValueEqual(guest.messages(), List.of(), "a player without rights");
        }
        helper.succeed();
    }
}
