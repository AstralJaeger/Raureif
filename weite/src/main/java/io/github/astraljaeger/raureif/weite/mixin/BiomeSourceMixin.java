package io.github.astraljaeger.raureif.weite.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.util.Pair;
import io.github.astraljaeger.raureif.weite.platform.SearchLimit;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The same for a search for a biome. */
@Mixin(BiomeSource.class)
abstract class BiomeSourceMixin {
    @Nullable
    @WrapMethod(method = "findClosestBiome3d")
    private Pair<BlockPos, Holder<Biome>> raureif_weite$search(
            BlockPos from,
            int radius,
            int horizontalStep,
            int verticalStep,
            Predicate<Holder<Biome>> wanted,
            Climate.Sampler sampler,
            LevelReader level,
            Operation<Pair<BlockPos, Holder<Biome>>> original) {
        return level instanceof ServerLevel server
                ? SearchLimit.search(
                        server,
                        from,
                        () -> original.call(from, radius, horizontalStep, verticalStep, wanted, sampler, level))
                : original.call(from, radius, horizontalStep, verticalStep, wanted, sampler, level);
    }

    @WrapOperation(
            method = "findClosestBiome3d",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/biome/BiomeSource;getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;"))
    private Holder<Biome> raureif_weite$next(
            BiomeSource source, int x, int y, int z, Climate.Sampler sampler, Operation<Holder<Biome>> original) {
        return SearchLimit.next(() -> original.call(source, x, y, z, sampler));
    }
}
