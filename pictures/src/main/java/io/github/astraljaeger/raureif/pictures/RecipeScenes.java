package io.github.astraljaeger.raureif.pictures;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Every recipe of our mods, in an open table, for the guide. It finds them by itself, so nobody can forget a new one. */
final class RecipeScenes {
    private static final BlockPos TABLES = new BlockPos(600, 0, 2_400);
    private static final String OURS = "raureif_";
    private static final String CREATE = "raureif_bruecke_create";

    /** Columns and rows of a crafting table. Its first slot is the result. */
    private static final int GRID = 3;

    private RecipeScenes() {}

    static void usual(Stage stage) {
        recipes(stage, mod -> mod.startsWith(OURS));
    }

    /** All others are in the game without Create too. */
    static void withCreate(Stage stage) {
        recipes(stage, CREATE::equals);
    }

    private static void recipes(Stage stage, Predicate<String> isWanted) {
        List<RecipeHolder<?>> found = new ArrayList<>();
        stage.world(World.MEADOW);
        stage.place("the tables", level -> TABLES);
        stage.server("build them", 60, level -> {
            Site site = new Site(level, TABLES);
            site.set(0, 0, 0, Blocks.CRAFTING_TABLE);
            site.set(1, 0, 0, Blocks.SMITHING_TABLE);
            level.getServer().getRecipeManager().getRecipes().stream()
                    .filter(recipe -> isWanted.test(recipe.id().getNamespace()))
                    .sorted(Comparator.comparing(RecipeHolder::id))
                    .forEach(found::add);
        });
        stage.date("summer", 18, MeadowScenes.FORENOON);
        Vec3 eye = MeadowScenes.point(TABLES, 0.5, 2, 2.5);
        stage.camera(() -> View.at(eye, MeadowScenes.point(TABLES, 0.5, 0.9, 0), View.USUAL_FIELD));
        stage.menuScale();
        stage.step("plan a picture of each recipe", 30, () -> {
            stage.say("Recipes: " + found.size());
            if (found.isEmpty()) {
                throw new IllegalStateException("There is none");
            }
            found.forEach(recipe -> take(stage, recipe));
        }, () -> true);
        stage.guiScale(0);
    }

    /** As in {@code GamePictures.kt}, which looks for them in the guide. */
    private static String name(ResourceLocation recipe) {
        return ("recipe-" + recipe.getNamespace().substring(OURS.length()) + "-" + recipe.getPath()).replace('_', '-');
    }

    private static void take(Stage stage, RecipeHolder<?> recipe) {
        boolean isForge = recipe.value() instanceof SmithingRecipe;
        stage.open("the table for " + recipe.id(), level -> new Site(level, TABLES).at(isForge ? 1 : 0, 0, 0));
        stage.server("put everything in", 30, level -> {
            AbstractContainerMenu menu = menu(level);
            put(menu, recipe.value());
            ItemStack result = menu.getSlot(isForge ? SmithingMenu.RESULT_SLOT : 0).getItem();
            if (!ItemStack.isSameItemSameComponents(result, expected(menu, recipe.value(), level))) {
                throw new IllegalStateException(recipe.id() + " makes " + result);
            }
        });
        stage.waitForItem(isForge ? SmithingMenu.RESULT_SLOT : 0);
        stage.takeUpperPart(name(recipe.id()));
        // Or the player would get it back, one thing after the other.
        stage.server("take it out again", 30, level -> menu(level).slots.forEach(slot -> slot.set(ItemStack.EMPTY)));
        stage.closeScreen();
    }

    private static AbstractContainerMenu menu(ServerLevel level) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayers().getFirst();
        return player.containerMenu;
    }

    private static void put(AbstractContainerMenu menu, Recipe<?> recipe) {
        if (recipe instanceof SmithingRecipe smithing) {
            menu.getSlot(SmithingMenu.BASE_SLOT).set(first(smithing::isBaseIngredient));
            menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).set(first(smithing::isAdditionIngredient));
        } else if (recipe instanceof CraftingRecipe crafting) {
            putIntoGrid(menu, crafting);
        } else {
            throw new IllegalStateException("There is no table for " + recipe);
        }
    }

    /** If another recipe has the same ingredients, the table could take that one. */
    private static ItemStack expected(AbstractContainerMenu menu, Recipe<?> recipe, ServerLevel level) {
        if (recipe instanceof SmithingRecipe smithing) {
            SmithingRecipeInput input = new SmithingRecipeInput(
                    menu.getSlot(SmithingMenu.TEMPLATE_SLOT).getItem(),
                    menu.getSlot(SmithingMenu.BASE_SLOT).getItem(),
                    menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).getItem());
            return smithing.assemble(input, level.registryAccess());
        }
        return recipe.getResultItem(level.registryAccess());
    }

    /** Most pieces of armour fit, and a turtle helmet would be the first one. */
    private static ItemStack first(Predicate<ItemStack> fits) {
        return Stream.concat(Stream.of(Items.IRON_CHESTPLATE), BuiltInRegistries.ITEM.stream())
                .map(ItemStack::new)
                .filter(fits)
                .findFirst()
                .orElseThrow();
    }

    /** What needs only one row lies in the middle. */
    private static void putIntoGrid(AbstractContainerMenu menu, CraftingRecipe recipe) {
        List<Ingredient> ingredients = recipe.getIngredients();
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : GRID;
        int rows = (ingredients.size() + width - 1) / width;
        int start = 1 + (rows == 1 ? GRID : 0) + (ingredients.size() == 1 ? 1 : 0);
        for (int i = 0; i < ingredients.size(); i++) {
            ItemStack[] items = ingredients.get(i).getItems();
            if (items.length > 0) {
                menu.getSlot(start + i / width * GRID + i % width).set(items[0].copy());
            }
        }
    }
}
