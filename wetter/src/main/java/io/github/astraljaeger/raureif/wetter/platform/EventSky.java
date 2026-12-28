package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.wetter.domain.SkyTint;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;

/** Changes the colour of the sky and the fog during an event and its warning. */
public final class EventSky {
    private static final SkyTint TINT = new SkyTint();

    /** Whether the mixin has ever been called. */
    private static boolean mixinInPlace;

    private static boolean missingMixinLogged;

    private EventSky() {}

    static void tick(@Nullable WeatherEvent event) {
        TINT.tick(WetterClientConfig.SKY.getAsBoolean() ? event : null);
    }

    /** In a new dimension, the colour of the old one must not fade out. */
    static void reset() {
        TINT.reset();
    }

    /** Called by the mixin whenever the game asks for the colour of the sky. */
    public static Vec3 skyColour(ClientLevel level, Vec3 colour, float partialTick) {
        mixinInPlace = true;
        Minecraft minecraft = Minecraft.getInstance();
        if (!TINT.isVisible()
                || level != minecraft.level
                || !isClear(minecraft, minecraft.gameRenderer.getMainCamera())) {
            return colour;
        }
        float[] tinted = TINT.apply((float) colour.x, (float) colour.y, (float) colour.z, partialTick);
        return new Vec3(tinted[0], tinted[1], tinted[2]);
    }

    static void onFogColour(ViewportEvent.ComputeFogColor event) {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = event.getCamera();
        // Outside of water, lava and powder snow, the game has just asked for the colour of the sky to mix the fog.
        if (!mixinInPlace && !missingMixinLogged && camera.getFluidInCamera() == FogType.NONE) {
            missingMixinLogged = true;
            LogUtils.getLogger()
                    .warn("Weather events will only change the colour of the horizon, because another mod has changed"
                            + " ClientLevel.getSkyColor.");
        }
        if (!TINT.isVisible() || !isClear(minecraft, camera)) {
            return;
        }
        float[] tinted =
                TINT.apply(event.getRed(), event.getGreen(), event.getBlue(), (float) event.getPartialTick());
        event.setRed(tinted[0]);
        event.setGreen(tinted[1]);
        event.setBlue(tinted[2]);
    }

    /** Leaves all special fog as it is, so the player never sees less because of an event. */
    private static boolean isClear(Minecraft minecraft, Camera camera) {
        if (camera.getFluidInCamera() != FogType.NONE) {
            return false;
        }
        if (camera.getEntity() instanceof LivingEntity entity
                && (entity.hasEffect(MobEffects.NIGHT_VISION)
                        || entity.hasEffect(MobEffects.BLINDNESS)
                        || entity.hasEffect(MobEffects.DARKNESS))) {
            return false;
        }
        BossHealthOverlay bosses = minecraft.gui.getBossOverlay();
        return !bosses.shouldCreateWorldFog() && !bosses.shouldDarkenScreen();
    }
}
