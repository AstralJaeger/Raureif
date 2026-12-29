package io.github.astraljaeger.raureif.dunst.platform;


import io.github.astraljaeger.raureif.dunst.domain.HazeView;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Smoke at the horizon: a dirty colour, and in smog a shorter view. Close to the horizon, the sky gets the same colour. */
final class HazeOnScreen {
    private static final HazeView VIEW = new HazeView();

    /** Whether the fog of the current event is ours and has to be used. */
    private static boolean changed;

    private HazeOnScreen() {}

    /** Called once per tick while the game is not paused. */
    static void tick(Minecraft minecraft, ClientLevel level) {
        Camera camera = minecraft.gameRenderer.getMainCamera();
        int depth = 0;
        if (camera.isInitialized()) {
            BlockPos pos = camera.getBlockPosition();
            depth = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - pos.getY();
        }
        AirPayload air = ClientAir.air(level.dimension());
        VIEW.tick(air == null ? 0 : air.thickness() / 100f, depth);
    }

    /** For another world, or after travelling or respawning. The smoke of the new place then fades in. */
    static void clear() {
        VIEW.reset();
    }

    private static float amount(ViewportEvent event) {
        return VIEW.amount(DunstClientConfig.HAZE.getAsInt() / 100f, (float) event.getPartialTick());
    }

    /**
     * Only ever brings the fog closer, so blindness and darkness keep theirs. If another mod has decided, the event is cancelled
     * and does not get here. This does not cancel it yet, because Wetter would then not hear of it: the fog of a blizzard starts
     * from this one and comes even closer.
     */
    static void onFog(ViewportEvent.RenderFog event) {
        changed = false;
        Camera camera = event.getCamera();
        if (!VIEW.isVisible() || event.getType() != FogType.NONE || isInFluid(camera, camera.getEntity().level())) {
            return;
        }
        float amount = amount(event);
        float start = event.getNearPlaneDistance();
        float end = event.getFarPlaneDistance();
        float closerStart = HazeView.start(start, end, amount);
        float closerEnd = HazeView.end(end, amount);
        if (closerStart < start || closerEnd < end) {
            event.setNearPlaneDistance(closerStart);
            event.setFarPlaneDistance(closerEnd);
            changed = true;
        }
    }

    /** After Wetter, which is loaded before this mod. If there is no blizzard, nobody has used the fog from above yet. */
    static void afterFog(ViewportEvent.RenderFog event) {
        if (changed) {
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

    /**
     * As bright as it was. So the black of blindness stays black, and nothing has to be left out, which would let the colour jump
     * when an effect begins or ends.
     */
    static void onFogColour(ViewportEvent.ComputeFogColor event) {
        Camera camera = event.getCamera();
        if (!VIEW.isVisible() || isInFluid(camera, camera.getEntity().level())) {
            return;
        }
        float[] colour = HazeView.colour(event.getRed(), event.getGreen(), event.getBlue(), amount(event));
        event.setRed(colour[0]);
        event.setGreen(colour[1]);
        event.setBlue(colour[2]);
    }
}
