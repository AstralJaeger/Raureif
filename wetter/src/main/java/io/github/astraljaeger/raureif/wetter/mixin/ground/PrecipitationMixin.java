package io.github.astraljaeger.raureif.wetter.mixin.ground;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.astraljaeger.raureif.wetter.platform.CatchUp;
import io.github.astraljaeger.raureif.wetter.platform.SnowLayers;
import io.github.astraljaeger.raureif.wetter.platform.WaterIce;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game gives random columns near players a turn here. Wetter uses it for snow and ice, and the game no longer does.
 */
@Mixin(ServerLevel.class)
abstract class PrecipitationMixin {
    @Inject(method = "tickPrecipitation", at = @At("HEAD"))
    private void raureif_wetter$weatherGround(BlockPos column, CallbackInfo callback) {
        CatchUp.onTurn((ServerLevel) (Object) this, column);
        SnowLayers.onTurn((ServerLevel) (Object) this, column);
        WaterIce.onTurn((ServerLevel) (Object) this, column);
    }

    @ModifyExpressionValue(
            method = "tickPrecipitation",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean raureif_wetter$placeSnow(boolean vanilla) {
        return SnowLayers.placesSnowItself((ServerLevel) (Object) this, vanilla);
    }

    @ModifyExpressionValue(
            method = "tickPrecipitation",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/biome/Biome;shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean raureif_wetter$freezeWater(boolean vanilla) {
        return WaterIce.freezesItself((ServerLevel) (Object) this, vanilla);
    }
}
