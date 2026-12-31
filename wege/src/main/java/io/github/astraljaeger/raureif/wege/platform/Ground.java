package io.github.astraljaeger.raureif.wege.platform;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jetbrains.annotations.Nullable;

/**
 * The land as the noises say it will be, without any chunk. The game has a method for heights, but that takes several milliseconds
 * for each. This one only asks the noise that decides between stone and air where it matters, and is mostly right to the block. That
 * is enough to choose a place. What is built follows the real ground.
 *
 * <p>There is a limit for each remain, so nothing takes long, whatever a world looks like.
 */
final class Ground {
    static final int MOST_LOOKS = 80;

    /** The game itself only asks in steps of this many blocks, and takes an even slope between them. */
    private static final int STEP = 8;

    /** How far the first guess can be off. */
    private static final int MARGIN = 2 * STEP;

    private static final int GENTLE = 4;

    private final Structure.GenerationContext context;
    private final DensityFunction density;
    private final DensityFunction depth;
    private final int sea;
    private int looks;

    Ground(Structure.GenerationContext context) {
        this.context = context;
        density = context.randomState().router().finalDensity();
        depth = context.randomState().sampler().depth();
        sea = context.chunkGenerator().getSeaLevel();
    }

    int sea() {
        return sea;
    }

    int looks() {
        return looks;
    }

    boolean isTired() {
        return looks >= MOST_LOOKS;
    }

    /** More than 0 is stone. */
    private double density(int x, int y, int z) {
        looks++;
        return density.compute(new DensityFunction.SinglePointContext(x, y, z));
    }

    /** Whether the ground is at least as high as water. */
    boolean isDry(int x, int z) {
        return density(x, sea - 1, z) > 0;
    }

    boolean isStone(int x, int y, int z) {
        return density(x, y, z) > 0;
    }

    /** Costs almost nothing, but misses very shallow water, and sometimes finds some where there is none. */
    boolean couldBeWater(int x, int z) {
        return depth.compute(new DensityFunction.SinglePointContext(x, sea, z)) < -0.01;
    }

    /** The highest solid block, also below water. */
    int top(int x, int z) {
        int y = surface(context, x, z) + MARGIN;
        double above = density(x, y, z);
        while (above > 0 && !isTired()) {
            y += STEP;
            above = density(x, y, z);
        }
        while (!isTired()) {
            double here = density(x, y - STEP, z);
            if (here > 0) {
                return between(y - STEP, here, y, above);
            }
            y -= STEP;
            above = here;
        }
        return Integer.MIN_VALUE;
    }

    /** @return null if the ground is much higher or lower than that */
    @Nullable
    Integer topNear(int x, int z, int height) {
        double above = density(x, height + GENTLE + 1, z);
        if (above > 0) {
            return null;
        }
        double below = density(x, height - GENTLE, z);
        return below > 0 ? between(height - GENTLE, below, height + GENTLE + 1, above) : null;
    }

    private static int between(int low, double stone, int high, double air) {
        return low + (int) ((high - low) * stone / (stone - air));
    }

    Holder<Biome> biome(int x, int z) {
        return biome(context, x, sea, z);
    }

    static Holder<Biome> biome(Structure.GenerationContext context, int x, int y, int z) {
        return context.biomeSource()
                .getNoiseBiome(
                        QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), context.randomState().sampler());
    }

    /** Rough, for {@link #biome}, which hardly depends on it. */
    static int surface(Structure.GenerationContext context, int x, int z) {
        DensityFunction depth = context.randomState().sampler().depth();
        double low = depth.compute(new DensityFunction.SinglePointContext(x, 0, z));
        double high = depth.compute(new DensityFunction.SinglePointContext(x, 128, z));
        return low == high ? context.chunkGenerator().getSeaLevel() : (int) Math.clamp(128 * low / (low - high), -64, 320);
    }
}
