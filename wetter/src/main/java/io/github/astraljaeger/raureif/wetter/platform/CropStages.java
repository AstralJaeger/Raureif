package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import org.jetbrains.annotations.Nullable;

/** Finds the growth stage before the current one, also for crops of other mods. If in doubt, there is none. */
final class CropStages {
    /** Crops that hail does not harm. */
    static final TagKey<Block> HAIL_PROOF =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "hail_proof"));

    private static final Method AGE_PROPERTY =
            ObfuscationReflectionHelper.findMethod(CropBlock.class, "getAgeProperty");

    /** Empty for blocks without an age. Only used on the server thread. */
    private static final Map<Block, Optional<Property<Integer>>> AGES = new Reference2ObjectOpenHashMap<>();

    private CropStages() {}

    /** The same crop one stage earlier, or null if it is in its first stage or not a crop that can lose one. */
    @Nullable
    static BlockState earlier(BlockState state) {
        if (!BoneMealListener.isCrop(state)
                || state.is(HAIL_PROOF)
                || state.hasBlockEntity()
                || isHalfOfAPlant(state)) {
            return null;
        }
        try {
            return stageBefore(state);
        } catch (RuntimeException | LinkageError e) {
            // Otherwise, the server would stop in each tick with hail.
            AGES.put(state.getBlock(), Optional.empty());
            LogUtils.getLogger().error("Could not find the growth stages of {}. Hail does not harm it.", state.getBlock(), e);
            return null;
        }
    }

    @Nullable
    private static BlockState stageBefore(BlockState state) {
        Property<Integer> age = AGES.computeIfAbsent(state.getBlock(), CropStages::findAge).orElse(null);
        if (age == null) {
            return null;
        }
        int now = state.getValue(age);
        if (state.getBlock() instanceof CropBlock crop && crop.getAge(state) != now) {
            return null; // counts in its own way
        }
        // The values may start at any number, have gaps and be in any order.
        int before = Integer.MIN_VALUE;
        for (int value : age.getPossibleValues()) {
            if (value < now && value > before && isStage(state.getBlock(), age, value)) {
                before = value;
            }
        }
        return before == Integer.MIN_VALUE ? null : state.setValue(age, before);
    }

    /**
     * From which stage on a plant of another mod has an upper half is not known, so both are left alone. Of the pitcher
     * crop, only the lower half counts.
     */
    private static boolean isHalfOfAPlant(BlockState state) {
        if (state.is(Blocks.PITCHER_CROP)) {
            return state.getValue(PitcherCropBlock.HALF) == DoubleBlockHalf.UPPER;
        }
        for (Property<?> property : state.getProperties()) {
            if (property.getValueClass() == DoubleBlockHalf.class) {
                return true;
            }
        }
        return false;
    }

    /** A crop can leave out ages, and then has another state for them. */
    private static boolean isStage(Block block, Property<Integer> age, int value) {
        if (!(block instanceof CropBlock crop)) {
            return true;
        }
        BlockState stage = crop.getStateForAge(value);
        return stage.is(block) && stage.getValue(age) == value;
    }

    @SuppressWarnings("unchecked")
    private static Optional<Property<Integer>> findAge(Block block) {
        Property<?> age;
        if (block instanceof CropBlock) {
            // Other mods can give it any name.
            try {
                age = (Property<?>) AGE_PROPERTY.invoke(block);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("No age of " + block, e);
            }
        } else {
            age = block.getStateDefinition().getProperty("age");
        }
        return age != null && age.getValueClass() == Integer.class
                ? Optional.of((Property<Integer>) age)
                : Optional.empty();
    }
}
