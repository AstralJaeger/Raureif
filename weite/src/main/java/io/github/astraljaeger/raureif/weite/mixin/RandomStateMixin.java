package io.github.astraljaeger.raureif.weite.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.astraljaeger.raureif.weite.platform.Stretching;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Mixin;

/** Here the settings are as other mods, such as Lithostitched, have changed them. */
@Mixin(RandomState.class)
abstract class RandomStateMixin {
    @WrapMethod(
            method =
                    "create(Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;Lnet/minecraft/core/HolderGetter;J)Lnet/minecraft/world/level/levelgen/RandomState;")
    private static RandomState raureif_weite$create(
            NoiseGeneratorSettings settings,
            HolderGetter<NormalNoise.NoiseParameters> noises,
            long seed,
            Operation<RandomState> original) {
        return Stretching.create(settings, () -> original.call(settings, noises, seed));
    }
}
