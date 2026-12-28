package io.github.astraljaeger.raureif.wetter.mixin.snow.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.astraljaeger.raureif.wetter.platform.SnowOnScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biome.Precipitation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Changes what clients draw and play, in one place for the game, shaders and other mods. World generation, snow layers
 * and ice use other methods of the biome.
 */
@Mixin(Biome.class)
abstract class BiomeMixin {
    @ModifyReturnValue(method = "getPrecipitationAt", at = @At("RETURN"))
    private Precipitation raureif_wetter$showRainOrSnow(Precipitation vanilla, BlockPos pos) {
        return SnowOnScreen.rainOrSnow(pos, vanilla);
    }
}
