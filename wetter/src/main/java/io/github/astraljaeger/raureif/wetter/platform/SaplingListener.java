package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.CropGrowth;
import io.github.astraljaeger.raureif.wetter.domain.PlantClimate;
import io.github.astraljaeger.raureif.wetter.domain.SaplingGrowth;
import java.util.Iterator;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;

/**
 * Rejects a share of the attempts of a sapling to turn into a tree, but none that come from bone meal. Shelter and heat
 * make no difference.
 *
 * <p>Remembers nothing between events. What it needs to know is asked again each time, so nothing can be out of date.
 */
final class SaplingListener {
    private static final StackWalker STACK = StackWalker.getInstance();

    private final ClimateApi climate;

    SaplingListener(ClimateApi climate) {
        this.climate = climate;
    }

    void onGrow(BlockGrowFeatureEvent event) {
        if (!climate.isActive()
                || !WetterConfig.GROWTH.getAsBoolean()
                || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = event.getPos();
        BlockState sapling = level.getBlockState(pos);
        // Rolls before the slow look at the call stack.
        if (isSapling(sapling)
                && !isFollowedByAnotherEvent(level, pos, sapling, event.getFeature())
                && level.getRandom().nextFloat() >= chance(level, pos, sapling)
                && !isFromBoneMeal(sapling.getBlock())) {
            event.setCanceled(true);
        }
    }

    private float chance(ServerLevel level, BlockPos pos, BlockState sapling) {
        PlantClimate plant = PlantEntry.climate(sapling);
        if (plant == null) {
            return 1f;
        }
        float speed = climate.hasSeasons(level)
                ? SaplingGrowth.speed(plant, OutdoorGrowth.speed(climate, level, plant, climate.dayTemperature(level, pos)))
                : CropGrowth.withoutSeasons(plant);
        float chance = CropGrowth.chance(speed, (float) WetterConfig.SLOWDOWN.getAsDouble());
        // The game fires no event for the first of two stages. Saplings from other mods can also grow in one step, and
        // are then still in the first stage or have none.
        boolean secondStage = sapling.hasProperty(SaplingBlock.STAGE) && sapling.getValue(SaplingBlock.STAGE) == 1;
        return secondStage ? SaplingGrowth.lastStageChance(chance) : chance;
    }

    static boolean isSapling(BlockState state) {
        return state.getBlock() instanceof SaplingBlock || state.is(BlockTags.SAPLINGS);
    }

    /**
     * For saplings such as jungle and spruce, the game first fires an event for the large tree, even if there are no
     * four saplings for it. Nothing can grow then, and a second event follows for the small tree. Rolling for both
     * would slow the sapling down twice.
     */
    private static boolean isFollowedByAnotherEvent(
            ServerLevel level, BlockPos pos, BlockState sapling, Holder<ConfiguredFeature<?, ?>> feature) {
        // Saplings from other mods may have no grower.
        if (feature == null || !(sapling.getBlock() instanceof SaplingBlock block) || block.treeGrower == null) {
            return false;
        }
        TreeGrower grower = block.treeGrower;
        if (!is(feature, grower.megaTree) && !is(feature, grower.secondaryMegaTree)) {
            return false;
        }
        for (int x = 0; x >= -1; x--) {
            for (int z = 0; z >= -1; z--) {
                if (TreeGrower.isTwoByTwoSapling(sapling, level, pos, x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean is(
            Holder<ConfiguredFeature<?, ?>> feature, Optional<ResourceKey<ConfiguredFeature<?, ?>>> tree) {
        return tree.isPresent() && feature.is(tree.get());
    }

    /**
     * Bone meal, and most machines that replace it, grow a plant through {@code BonemealableBlock.performBonemeal}. The
     * event fires within that call. Remembering the bone meal event instead would not be exact, because it does not
     * tell whether the bone meal then had an effect.
     *
     * <p>A sapling from another mod may use the same method for its natural growth. Its own random tick is then on the
     * call stack too. The random tick of another block, such as a machine, does not count.
     */
    private static boolean isFromBoneMeal(Block sapling) {
        return STACK.walk(frames -> {
            Iterator<StackWalker.StackFrame> callers = frames.dropWhile(
                            frame -> !frame.getMethodName().equals("performBonemeal"))
                    .iterator();
            if (!callers.hasNext()) {
                return false;
            }
            while (callers.hasNext()) {
                StackWalker.StackFrame caller = callers.next();
                if (caller.getMethodName().equals("randomTick") && isClassOf(sapling, caller.getClassName())) {
                    return false;
                }
            }
            return true;
        });
    }

    private static boolean isClassOf(Block block, String className) {
        for (Class<?> type = block.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().equals(className)) {
                return true;
            }
        }
        return false;
    }
}
