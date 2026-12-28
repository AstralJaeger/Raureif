package io.github.astraljaeger.raureif.wetter.mixin.snow;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.astraljaeger.raureif.wetter.platform.Snowfall;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome.Precipitation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Rain does not reach a place where it falls as snow. Almost everything in the game asks this method. */
@Mixin(Level.class)
abstract class LevelMixin {
    @ModifyExpressionValue(
            method = "isRainingAt",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Precipitation raureif_wetter$rainOrSnow(Precipitation vanilla, BlockPos pos) {
        return Snowfall.rainOrSnow((Level) (Object) this, pos, vanilla);
    }
}
