package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.level.Level;

/**
 * Puts a lining into armour at a smithing table, without a template. Everything else about the armour stays. A lining that is
 * already there is replaced and lost, because the table has no place to give it back.
 *
 * <p>It extends the recipe of the game for upgrades, because JEI, EMI and REI then show it without knowing Hitze.
 */
final class LiningRecipe extends SmithingTransformRecipe {
    static final RecipeSerializer<LiningRecipe> SERIALIZER = new Serializer();

    private final Ingredient base;
    private final Ingredient addition;

    LiningRecipe(Ingredient base, Ingredient addition) {
        super(Ingredient.EMPTY, base, addition, ItemStack.EMPTY);
        this.base = base;
        this.addition = addition;
    }

    /**
     * Not if the lining would be used up for nothing: while linings are switched off or nobody feels heat and cold, or if the
     * armour already has it.
     */
    @Override
    public boolean matches(SmithingRecipeInput input, Level level) {
        if (!isOn(level.isClientSide) || !super.matches(input, level)) {
            return false;
        }
        ResourceLocation old = input.base().get(Linings.COMPONENT);
        // By item, because an ID can also be an old name of the same one.
        return old == null || BuiltInRegistries.ITEM.get(old) != input.addition().getItem();
    }

    /** A client only shows the result in advance. Its own mods and settings can be different ones. */
    static boolean isOn(boolean isClient) {
        return HitzeConfig.hasLinings() && (isClient ? !ClientComfort.current().isOff() : Exposures.INSTANCE.isOn());
    }

    /** One piece, because the table also takes only one of each from its slots. */
    @Override
    public ItemStack assemble(SmithingRecipeInput input, HolderLookup.Provider registries) {
        return lined(input.base(), input.addition());
    }

    /** An example, for mods that show recipes and for the message about a new recipe. */
    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return isIncomplete() ? ItemStack.EMPTY : lined(base.getItems()[0], addition.getItems()[0]);
    }

    private static ItemStack lined(ItemStack armour, ItemStack lining) {
        // The empty stack is the same one everywhere, and must never be changed.
        if (armour.isEmpty() || lining.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = armour.copyWithCount(1);
        result.set(Linings.COMPONENT, BuiltInRegistries.ITEM.getKey(lining.getItem()));
        return result;
    }

    /** The missing template is no mistake. */
    @Override
    public boolean isIncomplete() {
        return base.hasNoItems() || addition.hasNoItems();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }

    private static final class Serializer implements RecipeSerializer<LiningRecipe> {
        private static final MapCodec<LiningRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Ingredient.CODEC_NONEMPTY.fieldOf("base").forGetter(recipe -> recipe.base),
                        Ingredient.CODEC_NONEMPTY.fieldOf("addition").forGetter(recipe -> recipe.addition))
                .apply(instance, LiningRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, LiningRecipe> STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC,
                recipe -> recipe.base,
                Ingredient.CONTENTS_STREAM_CODEC,
                recipe -> recipe.addition,
                LiningRecipe::new);

        @Override
        public MapCodec<LiningRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, LiningRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
