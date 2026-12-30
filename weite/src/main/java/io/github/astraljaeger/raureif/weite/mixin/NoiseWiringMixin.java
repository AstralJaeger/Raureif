package io.github.astraljaeger.raureif.weite.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.astraljaeger.raureif.weite.platform.Stretching;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sees each noise before the world, or a mod that compiles its functions, can use it. */
@Mixin(targets = "net.minecraft.world.level.levelgen.RandomState$1NoiseWiringHelper")
abstract class NoiseWiringMixin {
    @ModifyReturnValue(method = "visitNoise", at = @At("RETURN"))
    private DensityFunction.NoiseHolder raureif_weite$stretch(DensityFunction.NoiseHolder noise) {
        Stretching.given(noise);
        return noise;
    }
}
