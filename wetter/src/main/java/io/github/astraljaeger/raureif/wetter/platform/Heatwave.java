package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A heatwave as a condition of Kern. It is a danger for players, which only matters with Hitze. Crops on wet farmland gain
 * from it, and farmland without water dries sooner. Snow, ice and hives take no notice of it. Public only because the mixin
 * runs inside a class of the game.
 */
public final class Heatwave implements ClimateCondition {
    static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(WetterMod.ID, WeatherEvent.HEATWAVE.id());

    private Heatwave() {}

    static void register(ClimateApi climate) {
        climate.registerCondition(ID, new Heatwave());
    }

    @Override
    public boolean isActive(ServerLevel level) {
        return WeatherSchedules.INSTANCE.isRunning(level, WeatherEvent.HEATWAVE);
    }

    @Override
    public float offset(ServerLevel level, BlockPos pos) {
        return WeatherEvent.HEAT;
    }

    @Override
    public boolean isDangerous() {
        return true;
    }

    /**
     * Degrees of the current temperature that come from a heatwave, or 0 without one. Subtract it for everything that a few
     * warm hours must not change, such as the snow on high mountains and the winter rest of bees.
     */
    static float heat(ClimateApi climate, ServerLevel level) {
        return climate.conditions(level).contains(ID) ? WeatherEvent.HEAT : 0f;
    }

    /** Whether a crop stands on wet farmland. NeoForge asks the block, so farmland of other mods counts too. */
    static boolean isOnWetFarmland(ServerLevel level, BlockPos pos, BlockState crop) {
        BlockPos soil = pos.below();
        return needsFarmland(crop) && level.getBlockState(soil).isFertile(level, soil);
    }

    /** Berries can stand or hang right above farmland too, but gain nothing from it. The same goes for cocoa. */
    static boolean needsFarmland(BlockState crop) {
        Block block = crop.getBlock();
        return !(block instanceof SweetBerryBushBlock
                || block instanceof CocoaBlock
                || block instanceof GrowingPlantBlock);
    }

    /**
     * Called by the mixin when the game changes how wet farmland is. The last step, which turns it into dirt, stays as slow
     * as it is.
     *
     * @param after what the game wants to put there
     */
    public static BlockState dryFaster(ServerLevel level, BlockPos pos, BlockState after) {
        BlockState before = level.getBlockState(pos);
        if (!before.hasProperty(FarmBlock.MOISTURE) || !after.hasProperty(FarmBlock.MOISTURE)) {
            return after;
        }
        int moisture = after.getValue(FarmBlock.MOISTURE);
        return moisture > 0 && moisture < before.getValue(FarmBlock.MOISTURE) && heat(ClimateApi.get(), level) > 0
                ? after.setValue(FarmBlock.MOISTURE, moisture - 1)
                : after;
    }
}
