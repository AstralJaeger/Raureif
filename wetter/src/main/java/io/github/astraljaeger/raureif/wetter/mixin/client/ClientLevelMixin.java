package io.github.astraljaeger.raureif.wetter.mixin.client;

import io.github.astraljaeger.raureif.wetter.platform.EventSky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Colours the sky during weather events. NeoForge only has an event for the colour of the fog. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void raureif_wetter$colourSky(Vec3 pos, float partialTick, CallbackInfoReturnable<Vec3> result) {
        Vec3 colour = result.getReturnValue();
        Vec3 changed = EventSky.skyColour((ClientLevel) (Object) this, colour, partialTick);
        if (changed != colour) {
            result.setReturnValue(changed);
        }
    }
}
