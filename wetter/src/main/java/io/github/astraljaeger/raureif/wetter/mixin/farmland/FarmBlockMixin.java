package io.github.astraljaeger.raureif.wetter.mixin.farmland;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.astraljaeger.raureif.wetter.platform.Heatwave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets farmland without water dry faster in a heatwave. There is no event for this. */
@Mixin(FarmBlock.class)
abstract class FarmBlockMixin {
    @WrapOperation(
            method = "randomTick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean raureif_wetter$dryFaster(
            ServerLevel level, BlockPos pos, BlockState after, int flags, Operation<Boolean> original) {
        return original.call(level, pos, Heatwave.dryFaster(level, pos, after), flags);
    }
}
