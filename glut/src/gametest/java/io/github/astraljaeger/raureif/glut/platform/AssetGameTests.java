package io.github.astraljaeger.raureif.glut.platform;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.glut.domain.Joining;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What a client would only notice as a missing picture or a strange text. */
@GameTestHolder(GlutMod.ID)
@PrefixGameTestTemplate(false)
public final class AssetGameTests {
    private static final String TEMPLATE = "empty";

    private AssetGameTests() {}

    private static InputStream open(String path) {
        return GlutMod.class.getResourceAsStream("/assets/raureif_glut/" + path);
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStreamReader reader = new InputStreamReader(open(path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static <T extends Comparable<T>> String value(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** Each state of a device needs its body, and the block with the thermostat shows what is set. */
    @GameTest(template = TEMPLATE)
    public static void everyStateHasAModel(GameTestHelper helper) throws IOException {
        for (DeviceBlock block : new DeviceBlock[] {GlutMod.HEATER.get(), GlutMod.COOLER.get()}) {
            String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
            Set<String> models = new TreeSet<>();
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                int fitting = 0;
                for (JsonElement part : json("blockstates/" + name + ".json").getAsJsonArray("multipart")) {
                    JsonObject when = part.getAsJsonObject().getAsJsonObject("when");
                    boolean fits = state.getProperties().stream()
                            .allMatch(property -> !when.has(property.getName())
                                    || when.get(property.getName()).getAsString().equals(value(state, property)));
                    fitting += fits ? 1 : 0;
                    models.add(part.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString());
                }
                boolean showsThermostat = state.getValue(DeviceBlock.PART) == block.placedFirst();
                helper.assertValueEqual(fitting, showsThermostat ? 2 : 1, "models of " + state);
            }
            models.add("raureif_glut:item/" + name);
            models.add("raureif_glut:item/fan");
            models.add("raureif_glut:block/greenhouse_glass");
            models.add("raureif_glut:item/greenhouse_glass");
            for (String model : models) {
                JsonObject content = json("models/" + ResourceLocation.parse(model).getPath() + ".json");
                if (!content.has("textures")) {
                    continue;
                }
                for (var texture : content.getAsJsonObject("textures").entrySet()) {
                    ResourceLocation id = ResourceLocation.parse(texture.getValue().getAsString());
                    helper.assertTrue(
                            !id.getNamespace().equals(GlutMod.ID) || open("textures/" + id.getPath() + ".png") != null,
                            model + " needs " + id);
                }
            }
        }
        helper.succeed();
    }

    private static boolean fits(BlockState state, JsonObject part) {
        return !part.has("when") || isTrue(state, part.getAsJsonObject("when"));
    }

    private static boolean isTrue(BlockState state, JsonObject when) {
        for (String word : new String[] {"OR", "AND"}) {
            if (when.has(word)) {
                var all = when.getAsJsonArray(word).asList().stream();
                return word.equals("OR")
                        ? all.anyMatch(each -> isTrue(state, each.getAsJsonObject()))
                        : all.allMatch(each -> isTrue(state, each.getAsJsonObject()));
            }
        }
        return when.entrySet().stream().allMatch(each -> {
            Property<?> property = state.getBlock().getStateDefinition().getProperty(each.getKey());
            return List.of(each.getValue().getAsString().split("\\|")).contains(value(state, property));
        });
    }

    /** Their parts are made of many files, and each of them has to be there. */
    @GameTest(template = TEMPLATE)
    public static void everythingForRainwaterHasAModel(GameTestHelper helper) throws IOException {
        for (Block block : new Block[] {
            GlutMod.RESERVOIR.get(),
            GlutMod.PIPE.get(),
            GlutMod.PIPE_IN_WALL.get(),
            GlutMod.PIPE_IN_GLASS.get(),
            GlutMod.PIPE_IN_GREENHOUSE_GLASS.get(),
            GlutMod.SPRINKLER.get()
        }) {
            String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
            Set<String> models = new TreeSet<>();
            if (block.asItem() != Items.AIR) {
                models.add("raureif_glut:item/" + name);
            }
            List<JsonObject> parts = json("blockstates/" + name + ".json").getAsJsonArray("multipart").asList().stream()
                    .map(JsonElement::getAsJsonObject)
                    .toList();
            for (JsonObject part : parts) {
                models.add(part.getAsJsonObject("apply").get("model").getAsString());
                helper.assertTrue(
                        block.getStateDefinition().getPossibleStates().stream().anyMatch(state -> fits(state, part)),
                        name + " never uses " + part);
            }
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                // The one in the middle of a reservoir has only water, and a floor if it is the lowest.
                boolean isMiddle = block == GlutMod.RESERVOIR.get()
                        && ReservoirBlock.place(state).equals(new Joining.Place(3, 1, 1, state.getValue(ReservoirBlock.LAYER)));
                helper.assertTrue(isMiddle || parts.stream().anyMatch(part -> fits(state, part)), "no model for " + state);
            }
            for (String model : models) {
                helper.assertTrue(open("models/" + ResourceLocation.parse(model).getPath() + ".json") != null, model);
            }
        }
        for (String texture : new String[] {"sprinkler", "bamboo_pipe", "rain_reservoir", "reservoir_window"}) {
            helper.assertTrue(open("textures/block/" + texture + ".png") != null, texture);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void theFlameHasItsPictures(GameTestHelper helper) {
        for (String sprite : new String[] {"flame", "flame_out"}) {
            helper.assertTrue(open("textures/gui/sprites/" + sprite + ".png") != null, sprite);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void textsAreComplete(GameTestHelper helper) throws IOException {
        Set<String> needed = new TreeSet<>(List.of(
                "block.raureif_glut.heater.hint",
                "block.raureif_glut.cooler.hint",
                "block.raureif_glut.rain_reservoir.hint",
                "block.raureif_glut.bamboo_pipe.hint",
                "block.raureif_glut.sprinkler.hint",
                "block.raureif_glut.bamboo_pipe_in_wall",
                "block.raureif_glut.bamboo_pipe_in_glass",
                "block.raureif_glut.bamboo_pipe_in_greenhouse_glass",
                "raureif_glut.configuration.rainwater",
                "fml.menu.mods.info.description.raureif_glut"));
        for (String setting : new String[] {"pipeFlow", "freezes"}) {
            needed.add("raureif_glut.configuration." + setting);
            needed.add("raureif_glut.configuration." + setting + ".tooltip");
        }
        for (String name : new String[] {"target.heat", "target.cool", "runs.heat", "runs.cool"}) {
            needed.add("screen.raureif_glut." + name);
        }
        for (var item : BuiltInRegistries.ITEM) {
            if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(GlutMod.ID)) {
                needed.add(item.getDescriptionId());
            }
        }
        for (var advancement : helper.getLevel().getServer().getAdvancements().getAllAdvancements()) {
            if (advancement.id().getNamespace().equals(GlutMod.ID) && advancement.value().display().isPresent()) {
                String key = "advancements.raureif_glut." + advancement.id().getPath().replace("raureif/", "");
                needed.add(key + ".title");
                needed.add(key + ".description");
            }
        }
        for (String language : new String[] {"en_us", "de_de"}) {
            helper.assertValueEqual(new TreeSet<>(json("lang/" + language + ".json").keySet()), needed, "texts in " + language);
        }
        helper.succeed();
    }

    /** It is meant to be expensive, and must not be made from itself. */
    @GameTest(template = TEMPLATE)
    public static void greenhouseGlassCostsGold(GameTestHelper helper) {
        for (Item glass : new Item[] {Items.GLASS, GlutMod.GREENHOUSE_GLASS_ITEM.get()}) {
            List<ItemStack> grid = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
            for (int slot : new int[] {1, 3, 5, 7}) {
                grid.set(slot, new ItemStack(glass));
            }
            grid.set(4, new ItemStack(Items.GOLD_INGOT));
            CraftingInput input = CraftingInput.of(3, 3, grid);
            ItemStack result = helper.getLevel()
                    .getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                    .map(recipe -> recipe.value().assemble(input, helper.getLevel().registryAccess()))
                    .orElse(ItemStack.EMPTY);
            int expected = glass == Items.GLASS ? 4 : 0;
            helper.assertValueEqual(result.getCount(), expected, "glass from " + glass);
            helper.assertTrue(expected == 0 || result.is(GlutMod.GREENHOUSE_GLASS_ITEM.get()), "greenhouse glass");
        }
        helper.succeed();
    }

    /** Recipes, drops and advancements that the game could not read would only be a line in the log. */
    @GameTest(template = TEMPLATE)
    public static void dataIsThere(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (String name : new String[] {
            "fan", "heater", "cooler", "greenhouse_glass", "rain_reservoir", "bamboo_pipe", "sprinkler"
        }) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(GlutMod.ID, name);
            helper.assertTrue(server.getRecipeManager().byKey(id).isPresent(), "recipe for " + name);
            helper.assertTrue(
                    server.getAdvancements().getAllAdvancements().stream()
                            .anyMatch(each -> each.id().getPath().endsWith("/" + name) && each.id().getPath().startsWith("recipes/")),
                    "advancement that shows the recipe for " + name);
        }
        for (String name : new String[] {"heater", "cooler", "greenhouse_glass", "rain_reservoir"}) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(GlutMod.ID, "raureif/" + name);
            helper.assertTrue(server.getAdvancements().get(id) != null, "advancement " + name);
        }
        helper.succeed();
    }

    /** A dedicated server crashes as soon as it loads a client class. */
    @GameTest(template = TEMPLATE)
    public static void onlyTheClientPartUsesClientClasses(GameTestHelper helper) throws IOException {
        Pattern client = Pattern.compile(
                "net/minecraft/client/|net/neoforged/neoforge/client/(?!model/data/)|raureif/kern/api/client/|platform/(FuelScreen|GlutClient|PipeInWallModel)(?![A-Za-z])");
        Set<String> found = new TreeSet<>();
        for (var data : ModList.get().getModFileById(GlutMod.ID).getFile().getScanResult().getClasses()) {
            String name = data.clazz().getInternalName();
            try (InputStream file = GlutMod.class.getResourceAsStream("/" + name + ".class")) {
                if (!name.contains("GameTest") && client.matcher(new String(file.readAllBytes(), StandardCharsets.ISO_8859_1)).find()) {
                    found.add(name.substring(name.lastIndexOf('/') + 1).replaceAll("\\$.*", ""));
                }
            }
        }
        helper.assertValueEqual(found, Set.of("FuelScreen", "GlutClient", "PipeInWallModel"), "classes that use the client");
        helper.succeed();
    }
}
