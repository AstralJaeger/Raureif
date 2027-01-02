package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.Verdict;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What a client would only notice as a missing picture or a strange text, and what the game would only write into its log. */
@GameTestHolder(BrueckeCreateMod.ID)
@PrefixGameTestTemplate(false)
public final class MachineAssetGameTests {
    private static final String TEMPLATE = "empty";

    private MachineAssetGameTests() {}

    private static List<Block> blocks() {
        return List.of(Machines.HEATER.get(), Machines.COOLER.get());
    }

    private static InputStream open(String path) {
        return BrueckeCreateMod.class.getResourceAsStream("/assets/" + BrueckeCreateMod.ID + "/" + path);
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStreamReader reader = new InputStreamReader(open(path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @GameTest(template = TEMPLATE)
    public static void everyStateHasAModel(GameTestHelper helper) throws IOException {
        for (Block block : blocks()) {
            String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
            Map<String, JsonElement> variants = json("blockstates/" + name + ".json").getAsJsonObject("variants").asMap();
            Set<String> models = new TreeSet<>(Set.of(BrueckeCreateMod.ID + ":item/" + name));
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                List<String> fitting = variants.keySet().stream().filter(variant -> fits(state, variant)).toList();
                helper.assertValueEqual(fitting.size(), 1, "models for " + state);
                models.add(variants.get(fitting.getFirst()).getAsJsonObject().get("model").getAsString());
            }
            for (String model : models) {
                JsonObject textures = json("models/" + ResourceLocation.parse(model).getPath() + ".json").getAsJsonObject("textures");
                for (var texture : textures.entrySet()) {
                    String path = ResourceLocation.parse(texture.getValue().getAsString()).getPath();
                    helper.assertTrue(open("textures/" + path + ".png") != null, model + " needs " + path);
                }
            }
        }
        helper.succeed();
    }

    private static boolean fits(BlockState state, String variant) {
        for (String part : variant.split(",")) {
            String[] pair = part.split("=");
            if (!state.getValue(state.getBlock().getStateDefinition().getProperty(pair[0])).toString().equals(pair[1])) {
                return false;
            }
        }
        return true;
    }

    /** The line that somebody needs who has just put it there. */
    @GameTest(template = TEMPLATE)
    public static void gogglesSayWhatIsWrong(GameTestHelper helper) {
        for (Verdict verdict : new Verdict[] {Verdict.NO_POWER, Verdict.TOO_LITTLE_POWER}) {
            List<Component> lines = Goggles.lines(Machine.values()[0], new Reading(verdict, RoomState.CLOSED, 0, -200, 0, 64));
            helper.assertValueEqual(key(lines.getLast()), "goggles.raureif_bruecke_create.speed", "last line for " + verdict);
        }
        for (Reading fine : new Reading[] {
            new Reading(Verdict.NO_POWER, RoomState.CLOSED, 200, 200, 0, 0), // in mild weather
            new Reading(Verdict.ENOUGH, RoomState.CLOSED, 100, -200, 3_000, 32)
        }) {
            helper.assertValueEqual(Goggles.lines(Machine.values()[0], fine).size(), 3, "lines if nothing is wrong: " + fine.verdict());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void textsAreComplete(GameTestHelper helper) throws IOException {
        String setting = BrueckeCreateMod.ID + ".configuration.";
        Set<String> needed = new TreeSet<>(Set.of(
                setting + "contraptions",
                setting + "shelter",
                setting + "shelter.tooltip",
                "target." + BrueckeCreateMod.ID,
                "fml.menu.mods.info.description." + BrueckeCreateMod.ID));
        for (Machine machine : Machine.values()) {
            for (Verdict verdict : Verdict.values()) {
                for (RoomState room : RoomState.values()) {
                    Reading reading = new Reading(verdict, room, 100, -200, 3_000, 64);
                    List<Component> lines = Goggles.lines(machine, reading);
                    helper.assertTrue(lines.size() <= 4, "one line more if something is wrong, and no second one: " + lines);
                    lines.forEach(line -> needed.add(key(line)));
                }
            }
        }
        for (Block block : blocks()) {
            String key = block.getDescriptionId();
            needed.add(key);
            needed.add(key + ".tooltip.summary");
            for (int i = 1; i <= 2; i++) {
                needed.add(key + ".tooltip.condition" + i);
                needed.add(key + ".tooltip.behaviour" + i);
            }
            String advancement = "advancements." + BrueckeCreateMod.ID + "." + BuiltInRegistries.BLOCK.getKey(block).getPath();
            needed.add(advancement + ".title");
            needed.add(advancement + ".description");
        }
        for (String language : new String[] {"en_us", "de_de"}) {
            helper.assertValueEqual(new TreeSet<>(json("lang/" + language + ".json").keySet()), needed, "texts in " + language);
        }
        helper.succeed();
    }

    private static String key(Component line) {
        return ((TranslatableContents) line.getContents()).getKey();
    }

    @GameTest(template = TEMPLATE)
    public static void dataIsThere(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (Block block : blocks()) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            for (String path : new String[] {"recipes/misc/", "raureif/"}) {
                helper.assertTrue(server.getAdvancements().get(id.withPrefix(path)) != null, "advancement " + path + id);
            }
            var drops = Block.getDrops(block.defaultBlockState(), helper.getLevel(), BlockPos.ZERO, null);
            helper.assertTrue(drops.size() == 1 && drops.get(0).is(block.asItem()), "drops of " + id + ": " + drops);
            helper.assertTrue(block.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE), "a pickaxe for " + id);
        }
        craft(helper, Machines.HEATER.get(), "create:iron_sheet", "create:iron_sheet");
        craft(helper, Machines.COOLER.get(), "create:propeller", "create:mechanical_pump");
        helper.succeed();
    }

    /** With the real items, so that it fails if Create renames one of them. */
    private static void craft(GameTestHelper helper, Block result, String above, String below) {
        ItemStack none = ItemStack.EMPTY;
        ItemStack shaft = new ItemStack(PackGameTests.item("create:shaft"));
        CraftingInput grid = CraftingInput.of(3, 3, List.of(
                none, new ItemStack(PackGameTests.item(above)), none,
                shaft, new ItemStack(PackGameTests.item("create:andesite_casing")), shaft,
                none, new ItemStack(PackGameTests.item(below)), none));
        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel());
        helper.assertTrue(recipe.isPresent(), "a recipe for " + result);
        helper.assertTrue(
                recipe.get().value().assemble(grid, helper.getLevel().registryAccess()).is(result.asItem()), "what comes out for " + result);
    }
}
