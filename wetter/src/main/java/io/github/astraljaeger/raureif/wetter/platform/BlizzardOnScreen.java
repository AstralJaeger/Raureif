package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.domain.BlizzardView;
import io.github.astraljaeger.raureif.wetter.domain.EventNotice;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import io.github.astraljaeger.raureif.wetter.domain.WindLoop;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;

/** The fog and the wind of a blizzard. The game draws the snow. Both only where it snows, not where it only rains. */
final class BlizzardOnScreen {
    /** Blocks below the surface where the wind cannot be heard any more. */
    private static final int DEEPEST_WIND = 16;

    private static final BlizzardView VIEW = new BlizzardView();
    private static final WindLoop WIND = new WindLoop();

    @Nullable
    private static Wind sound;

    private BlizzardOnScreen() {}

    /** Called once per tick while the game is not paused. */
    static void tick(
            Minecraft minecraft, ClientLevel level, LocalPlayer player, @Nullable EventNotice notice, long time) {
        Camera camera = minecraft.gameRenderer.getMainCamera();
        BlockPos pos = camera.getBlockPosition();
        boolean snows = notice != null
                && notice.type() == WeatherEvent.BLIZZARD
                && notice.isRunning(time)
                && camera.isInitialized()
                && player.isAlive()
                && isSnow(level, pos);
        int depth = snows ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - pos.getY() : 0;
        VIEW.tick(snows && depth <= 0 && !player.isSpectator() && !isInFluid(camera, level));
        tickWind(
                minecraft,
                player,
                !snows || depth > DEEPEST_WIND ? 0f : depth > 0 ? WindLoop.BELOW_A_ROOF : WindLoop.IN_THE_OPEN);
    }

    private static boolean isSnow(ClientLevel level, BlockPos pos) {
        Precipitation shown = level.getBiome(pos).value().getPrecipitationAt(pos);
        return ClientSnow.inRules(ClimateApi.get(), level, pos, shown) == Precipitation.SNOW;
    }

    // Fog

    /**
     * Only ever brings the fog closer, so blindness and darkness keep theirs. Must run after other mods: if one of them has
     * decided, the event is cancelled and does not get here.
     */
    static void onFog(ViewportEvent.RenderFog event) {
        Camera camera = event.getCamera();
        if (!VIEW.isVisible() || event.getType() != FogType.NONE || isInFluid(camera, camera.getEntity().level())) {
            return;
        }
        float amount =
                VIEW.amount(WetterClientConfig.BLIZZARD_FOG.getAsInt() / 100f, (float) event.getPartialTick());
        float end = event.getFarPlaneDistance();
        float shorter = BlizzardView.end(end, amount);
        if (shorter < end) {
            event.setNearPlaneDistance(BlizzardView.start(event.getNearPlaneDistance(), end, amount));
            event.setFarPlaneDistance(shorter);
            event.setCanceled(true); // or nothing would change
        }
    }

    /** Also in fluids of other mods. They set their fog before the event, and it must not be replaced. */
    private static boolean isInFluid(Camera camera, BlockGetter level) {
        BlockPos pos = camera.getBlockPosition();
        FluidState fluid = level.getFluidState(pos);
        return camera.getFluidInCamera() != FogType.NONE
                || !fluid.isEmpty() && camera.getPosition().y < pos.getY() + fluid.getHeight(level, pos);
    }

    // Wind

    private static void tickWind(Minecraft minecraft, LocalPlayer player, float wanted) {
        boolean audible = minecraft.options.getSoundSourceVolume(SoundSource.MASTER) > 0
                && minecraft.options.getSoundSourceVolume(SoundSource.WEATHER) > 0;
        boolean playing = sound != null && minecraft.getSoundManager().isActive(sound);
        WindLoop.Action action = WIND.tick(wanted, audible, playing);
        if (action == WindLoop.Action.START) {
            sound = new Wind(player);
            minecraft.getSoundManager().play(sound);
        } else if (action == WindLoop.Action.STOP) {
            stopWind(minecraft);
        }
    }

    private static void stopWind(Minecraft minecraft) {
        if (sound != null) {
            sound.end();
            minecraft.getSoundManager().stop(sound);
            sound = null;
        }
    }

    /** After respawning or travelling. The fog of the old place fades out in the new one, but the wind is gone. */
    static void onNewPlace() {
        WIND.reset();
        stopWind(Minecraft.getInstance());
    }

    /** For another world. */
    static void clear() {
        VIEW.reset();
        onNewPlace();
    }

    private static final class Wind extends CameraSound {
        Wind(LocalPlayer player) {
            super(player, "weather.blizzard");
            looping = true;
            volume = WIND.volume();
        }

        @Override
        public void tick() {
            super.tick();
            volume = WIND.volume();
        }

        void end() {
            stop();
        }
    }
}
