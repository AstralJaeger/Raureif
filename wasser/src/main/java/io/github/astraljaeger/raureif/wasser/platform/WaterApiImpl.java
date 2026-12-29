package io.github.astraljaeger.raureif.wasser.platform;

import io.github.astraljaeger.raureif.wasser.api.WaterApi;
import io.github.astraljaeger.raureif.wasser.api.WaterProtection;
import io.github.astraljaeger.raureif.wasser.api.WaterReserve;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

/** Loaded by {@link WaterApi#get()} through the service file. */
public final class WaterApiImpl implements WaterApi {
    @Override
    public boolean isActive() {
        return WaterRules.INSTANCE.isOn();
    }

    @Override
    public boolean canSourceForm(ServerLevel level, BlockPos pos) {
        // The rule of the game would load them.
        if (!isLoaded(level, pos)) {
            return false;
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (!isLoaded(level, pos.relative(side))) {
                return false;
            }
        }
        BlockState state = level.getBlockState(pos);
        return canHoldSource(level, pos, state) && WaterRules.INSTANCE.canForm(level, pos, state, Fluids.WATER);
    }

    private static boolean isLoaded(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    private static boolean canHoldSource(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getFluidState().isSource()) {
            return state.getFluidState().is(Fluids.WATER);
        }
        return state.getBlock() instanceof LiquidBlockContainer block
                ? block.canPlaceLiquid(null, level, pos, state, Fluids.WATER)
                : state.getBlock() instanceof LiquidBlock || state.canBeReplaced(Fluids.WATER);
    }

    @Override
    @Nullable
    public WaterReserve reserve(ServerLevel level, BlockPos pos) {
        return WaterRules.INSTANCE.reserve(level, pos);
    }

    @Override
    public boolean isDrought(ServerLevel level) {
        return Droughts.INSTANCE.isDrought(level);
    }

    @Override
    public void registerProtection(ResourceLocation id, WaterProtection protection) {
        WaterRules.INSTANCE.protections.register(id, protection);
    }
}
