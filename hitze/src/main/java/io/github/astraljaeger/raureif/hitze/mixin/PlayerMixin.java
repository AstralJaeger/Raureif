package io.github.astraljaeger.raureif.hitze.mixin;

import io.github.astraljaeger.raureif.hitze.platform.ExposureEffects;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Makes players hungry faster in the heat. There is no event or attribute for this. It multiplies the value on its way in, so
 * it adds up with other mods that do the same.
 */
@Mixin(Player.class)
abstract class PlayerMixin {
    @ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
    private float raureif_hitze$hungerInTheHeat(float exhaustion) {
        return ExposureEffects.exhaustion((Player) (Object) this, exhaustion);
    }
}
