package io.github.astraljaeger.raureif.wetter.mixin.sending;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.astraljaeger.raureif.wetter.platform.CatchUp;
import java.util.List;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets a chunk wait for a moment until its snow and ice are up to date, so that nobody sees them change. */
@Mixin(PlayerChunkSender.class)
abstract class PlayerChunkSenderMixin {
    @ModifyReturnValue(method = "collectChunksToSend", at = @At("RETURN"))
    private List<LevelChunk> raureif_wetter$waitForGround(List<LevelChunk> chunks) {
        return CatchUp.readyToSend((PlayerChunkSender) (Object) this, chunks);
    }
}
