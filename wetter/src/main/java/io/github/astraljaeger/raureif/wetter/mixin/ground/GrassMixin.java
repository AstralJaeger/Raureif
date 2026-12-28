package io.github.astraljaeger.raureif.wetter.mixin.ground;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.astraljaeger.raureif.wetter.platform.SnowLayers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Grass and mycelium survive the winter below deep snow. */
@Mixin(SpreadingSnowyDirtBlock.class)
abstract class GrassMixin {
    @ModifyReturnValue(method = "canBeGrass", at = @At("RETURN"))
    private static boolean raureif_wetter$keepGrass(
            boolean vanilla, BlockState state, LevelReader level, BlockPos pos) {
        return vanilla || SnowLayers.keepsGrass(level, pos);
    }
}
