package io.github.astraljaeger.raureif.wetter.mixin.snow;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.astraljaeger.raureif.wetter.platform.Snowfall;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Fills cauldrons with water or powder snow. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    /** @param column any position in the column. The game looks for the highest block itself, and so does this. */
    @ModifyExpressionValue(
            method = "tickPrecipitation",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Precipitation raureif_wetter$fillWithRainOrSnow(Precipitation vanilla, BlockPos column) {
        ServerLevel level = (ServerLevel) (Object) this;
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).below();
        return Snowfall.rainOrSnow(level, ground, vanilla);
    }
}
