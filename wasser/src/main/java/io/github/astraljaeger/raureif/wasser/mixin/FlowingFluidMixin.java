package io.github.astraljaeger.raureif.wasser.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.astraljaeger.raureif.wasser.platform.SourceCount;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Notices each source that really forms, and water that waits for one. The event of NeoForge only says that somebody asks, and
 * that can be several times for the same source, or a machine that never sets it.
 */
@Mixin(FlowingFluid.class)
abstract class FlowingFluidMixin {
    @WrapMethod(method = "tick")
    private void raureif_wasser$tick(Level level, BlockPos pos, FluidState state, Operation<Void> original) {
        SourceCount.whileTicking(level, pos, () -> original.call(level, pos, state));
    }

    @WrapOperation(
            method = "tick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean raureif_wasser$becomeSource(
            Level level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        return SourceCount.whileSetting(level, pos, () -> original.call(level, pos, state, flags));
    }

    @WrapOperation(
            method = "spreadTo",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/LevelAccessor;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean raureif_wasser$spreadSource(
            LevelAccessor level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        return SourceCount.whileSetting(level, pos, () -> original.call(level, pos, state, flags));
    }

    @WrapOperation(
            method = "spreadTo",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/LiquidBlockContainer;placeLiquid(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)Z"))
    private boolean raureif_wasser$fillBlock(
            LiquidBlockContainer block,
            LevelAccessor level,
            BlockPos pos,
            BlockState state,
            FluidState fluid,
            Operation<Boolean> original) {
        return SourceCount.whileSetting(level, pos, () -> original.call(block, level, pos, state, fluid));
    }
}
