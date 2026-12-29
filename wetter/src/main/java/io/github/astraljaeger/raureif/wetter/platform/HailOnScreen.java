package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.EventNotice;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/**
 * Grains of ice that fall around the camera, and the sound of their impact. The game draws the rain that comes with it.
 * They fall in the same area as its splashes, and like those only above the highest block of each column. So there are
 * none below a roof or underground.
 */
final class HailOnScreen {
    /** Per tick. At most about 14 times as many exist at once. */
    private static final int GRAINS = 40;

    /** Blocks from the camera, also up and down. */
    private static final int RANGE = 10;

    /** Ticks until a grain is gone, shortly after it has reached the ground. */
    private static final int LIFETIME = 14;

    private static final int LOWEST_START = 5;

    private static final double SPEED = -0.8;

    /** Like the game does for rain. */
    private static final int LONGEST_SILENCE = 4;

    private static final ItemParticleOption GRAIN = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.ICE));
    private static final SoundEvent IMPACT = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "weather.hail"));

    private static int silence;

    private HailOnScreen() {}

    /** Called once per tick while the game is not paused. If it is frozen by a command, no particle would ever go away. */
    static void tick(Minecraft minecraft, ClientLevel level, @Nullable EventNotice notice, long time) {
        if (notice == null
                || notice.type() != WeatherEvent.HAIL
                || !notice.isRunning(time)
                || !level.tickRateManager().runsNormally()) {
            return;
        }
        // With fewer particles, one is enough to know where the sound comes from. It is not drawn.
        boolean drawn = minecraft.options.particles().get() == ParticleStatus.ALL;
        RandomSource random = level.random;
        BlockPos camera = minecraft.gameRenderer.getMainCamera().getBlockPosition();
        BlockPos impact = null;
        for (int i = 0; i < (drawn ? GRAINS : 1); i++) {
            BlockPos ground = level.getHeightmapPos(
                    Heightmap.Types.MOTION_BLOCKING,
                    camera.offset(random.nextInt(2 * RANGE + 1) - RANGE, 0, random.nextInt(2 * RANGE + 1) - RANGE));
            if (ground.getY() <= level.getMinBuildHeight()
                    || Math.abs(ground.getY() - camera.getY()) > RANGE
                    || level.getBiome(ground).value().getPrecipitationAt(ground) != Precipitation.RAIN) {
                continue;
            }
            impact = ground;
            if (drawn) {
                Particle grain = minecraft.particleEngine.createParticle(
                        GRAIN,
                        ground.getX() + random.nextDouble(),
                        ground.getY() + LOWEST_START + random.nextDouble() * LOWEST_START,
                        ground.getZ() + random.nextDouble(),
                        0,
                        SPEED,
                        0);
                if (grain != null) {
                    grain.setLifetime(LIFETIME);
                }
            }
        }
        if (impact != null && random.nextInt(LONGEST_SILENCE) < silence++) {
            silence = 0;
            boolean above = impact.getY() > camera.getY() + 1
                    && level.getHeight(Heightmap.Types.MOTION_BLOCKING, camera.getX(), camera.getZ()) > camera.getY();
            level.playLocalSound(
                    impact, IMPACT, SoundSource.WEATHER, above ? 0.1f : 0.25f, 0.9f + random.nextFloat() * 0.3f, false);
        }
    }
}
