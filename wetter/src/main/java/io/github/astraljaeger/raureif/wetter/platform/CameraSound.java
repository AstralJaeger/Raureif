package io.github.astraljaeger.raureif.wetter.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * A sound of the weather that is equally loud everywhere. It stays with the camera and is not marked as relative to it,
 * because the subtitle would then point to the middle of the world.
 */
class CameraSound extends AbstractTickableSoundInstance {
    /** @param name in sounds.json */
    CameraSound(LocalPlayer player, String name) {
        // Not in the registry. The game only needs the name, and finds the sound in sounds.json.
        super(
                SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(WetterMod.ID, name)),
                SoundSource.WEATHER,
                SoundInstance.createUnseededRandom());
        attenuation = Attenuation.NONE;
        // Right after joining or travelling, the camera is not in its place yet.
        moveTo(player.getEyePosition());
    }

    @Override
    public void tick() {
        moveTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
    }

    private void moveTo(Vec3 position) {
        x = position.x;
        y = position.y;
        z = position.z;
    }
}
