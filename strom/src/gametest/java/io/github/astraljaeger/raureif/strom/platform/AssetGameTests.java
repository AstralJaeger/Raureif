package io.github.astraljaeger.raureif.strom.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.Verdict;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What a client would only notice as a missing picture or a strange text. */
@GameTestHolder(StromMod.ID)
@PrefixGameTestTemplate(false)
public final class AssetGameTests {
    private static final String TEMPLATE = "empty";

    private AssetGameTests() {}

    private static InputStream open(String path) {
        return StromMod.class.getResourceAsStream("/assets/raureif_strom/" + path);
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStreamReader reader = new InputStreamReader(open(path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    @GameTest(template = TEMPLATE)
    public static void everyStateHasAModel(GameTestHelper helper) throws IOException {
        for (ElectricBlock block : new ElectricBlock[] {StromMod.HEATER.get(), StromMod.AIR_CONDITIONER.get()}) {
            String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
            Set<String> states = new TreeSet<>();
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                states.add("facing=" + state.getValue(ElectricBlock.FACING) + ",lit=" + state.getValue(ElectricBlock.LIT));
            }
            JsonObject variants = json("blockstates/" + name + ".json").getAsJsonObject("variants");
            helper.assertValueEqual(new TreeSet<>(variants.keySet()), states, "states of " + name);
            Set<String> models = new TreeSet<>();
            variants.entrySet().forEach(each -> models.add(each.getValue().getAsJsonObject().get("model").getAsString()));
            for (String model : models) {
                JsonObject textures = json("models/" + ResourceLocation.parse(model).getPath() + ".json").getAsJsonObject("textures");
                for (var texture : textures.entrySet()) {
                    String path = ResourceLocation.parse(texture.getValue().getAsString()).getPath();
                    helper.assertTrue(open("textures/" + path + ".png") != null, model + " needs " + path);
                }
            }
            helper.assertValueEqual(json("models/item/" + name + ".json").get("parent").getAsString(), "raureif_strom:block/" + name, "item");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void textsAreComplete(GameTestHelper helper) throws IOException {
        Set<String> needed = new TreeSet<>(Set.of(
                "item.raureif_strom.uncovered",
                "screen.raureif_strom.target",
                "screen.raureif_strom.lower",
                "screen.raureif_strom.higher",
                "screen.raureif_strom.show_room",
                "screen.raureif_strom.draw",
                "screen.raureif_strom.temperature",
                "screen.raureif_strom.stored",
                "fml.menu.mods.info.description.raureif_strom"));
        for (Verdict verdict : Verdict.values()) {
            needed.add("screen.raureif_strom.verdict." + verdict.name().toLowerCase(Locale.ROOT));
        }
        for (RoomState room : RoomState.values()) {
            needed.add("screen.raureif_strom.room." + room.name().toLowerCase(Locale.ROOT));
        }
        for (String name : new String[] {"electric_heater", "air_conditioner"}) {
            needed.add("block.raureif_strom." + name);
            needed.add("block.raureif_strom." + name + ".hint");
            needed.add("advancements.raureif_strom." + name + ".title");
            needed.add("advancements.raureif_strom." + name + ".description");
        }
        for (String language : new String[] {"en_us", "de_de"}) {
            helper.assertValueEqual(new TreeSet<>(json("lang/" + language + ".json").keySet()), needed, "texts in " + language);
        }
        helper.succeed();
    }

    /** Recipes, drops and advancements that the game could not read would only be a line in the log. */
    @GameTest(template = TEMPLATE)
    public static void dataIsThere(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (ElectricBlock block : new ElectricBlock[] {StromMod.HEATER.get(), StromMod.AIR_CONDITIONER.get()}) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            helper.assertTrue(server.getRecipeManager().byKey(id).isPresent(), "recipe for " + id);
            for (String path : new String[] {"recipes/building_blocks/", "raureif/"}) {
                helper.assertTrue(server.getAdvancements().get(id.withPrefix(path)) != null, "advancement " + path + id);
            }
            var drops = Block.getDrops(block.defaultBlockState(), helper.getLevel(), BlockPos.ZERO, null);
            helper.assertTrue(drops.size() == 1 && drops.get(0).is(block.asItem()), "drops of " + id + ": " + drops);
            helper.assertTrue(block.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE), "a pickaxe for " + id);
        }
        helper.succeed();
    }
}
