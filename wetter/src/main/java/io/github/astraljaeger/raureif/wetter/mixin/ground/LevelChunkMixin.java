package io.github.astraljaeger.raureif.wetter.mixin.ground;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.astraljaeger.raureif.wetter.platform.FrozenWater;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Everything that changes a block ends up here, so Wetter notices when its ice is replaced. */
@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
    @ModifyReturnValue(method = "setBlockState", at = @At("RETURN"))
    @Nullable
    private BlockState raureif_wetter$trackIce(
            @Nullable BlockState before, BlockPos pos, BlockState after, boolean moving) {
        FrozenWater.onBlockSet((LevelChunk) (Object) this, pos, before, after);
        return before;
    }
}
