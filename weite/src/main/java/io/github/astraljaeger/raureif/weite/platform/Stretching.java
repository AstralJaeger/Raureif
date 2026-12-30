package io.github.astraljaeger.raureif.weite.platform;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.weite.domain.Factors;
import io.github.astraljaeger.raureif.weite.domain.NoiseParts;
import io.github.astraljaeger.raureif.weite.domain.Part;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.jetbrains.annotations.Nullable;

/**
 * Makes parts of one dimension larger while the game creates its noises, before any other mod can copy or compile them. Biomes and
 * land use the same noises, so they still fit to each other. Which noises these are comes from the world itself, so it also works
 * with those of other mods.
 */
public final class Stretching {
    /** Places at which it is checked whether a noise has any effect. Far apart, so that they are not all alike. */
    private static final int CHECKS = 32;

    private static final int CHECK_DISTANCE = 1_237;

    /** Only while the noises of a dimension are created. */
    private static final ThreadLocal<Stretching> CURRENT = new ThreadLocal<>();

    private final boolean isNew;
    private Factors factors;

    /** Null until it is known what the dimension is made of. */
    @Nullable
    private Map<ResourceKey<NormalNoise.NoiseParameters>, Part> parts;

    private final Map<NormalNoise, Stretched> stretched = new IdentityHashMap<>();
    private final Set<Part> inEffect = EnumSet.noneOf(Part.class);

    /** Parts that this kind of world does not have, such as mountain areas in the Nether. */
    private final Set<Part> absent = EnumSet.noneOf(Part.class);

    private Stretching(Factors factors, boolean isNew) {
        this.factors = factors;
        this.isNew = isNew;
    }

    /** A noise, and how often its two halves usually repeat. */
    private record Stretched(NormalNoise noise, Part part, double first, double second) {
        void by(double factor) {
            noise.first.lowestFreqInputFactor = first / factor;
            noise.second.lowestFreqInputFactor = second / factor;
        }
    }

    // Called by the mixins

    /** Around the place where the game creates the noises of a dimension. */
    public static RandomState whileCreating(
            ResourceKey<Level> dimension, ChunkGenerator generator, Supplier<RandomState> create) {
        WorldFactors world = WorldFactors.current();
        if (world == null || !world.isLarger(dimension)) {
            return create.get();
        }
        if (world.hasOtherLand(dimension)) {
            world.keepUsual(dimension, WorldFactors.Note.OTHER_LAND);
            return create.get();
        }
        if (!(generator instanceof NoiseBasedChunkGenerator noises)
                || noises.generatorSettings().is(NoiseGeneratorSettings.END)) {
            world.keepUsual(dimension, WorldFactors.Note.NO_NOISES);
            return create.get();
        }
        if (noises.generatorSettings().is(NoiseGeneratorSettings.LARGE_BIOMES)) {
            world.keepUsual(dimension, WorldFactors.Note.LARGE_BIOMES);
            return create.get();
        }
        Stretching stretching = new Stretching(world.factors(dimension), world.isNew(dimension));
        RandomState state;
        CURRENT.set(stretching);
        try {
            state = create.get();
        } finally {
            CURRENT.remove();
        }
        world.created(dimension, stretching.inEffect, stretching.absent);
        return state;
    }

    /** Around the creation itself, with the settings that other mods may have changed by now. */
    public static RandomState create(NoiseGeneratorSettings settings, Supplier<RandomState> create) {
        Stretching stretching = CURRENT.get();
        if (stretching == null || stretching.parts != null) {
            return create.get();
        }
        stretching.parts = parts(settings.noiseRouter());
        RandomState state = create.get();
        stretching.check(state.sampler());
        Set<Part> missing = EnumSet.allOf(Part.class);
        missing.removeAll(stretching.inEffect);
        Factors possible = stretching.factors.without(missing);
        if (stretching.isNew && !possible.equals(stretching.factors)) {
            // Again, only with what works. Otherwise, a mod that has copied the noises would keep larger ones until the next start.
            stretching.factors = possible;
            stretching.stretched.clear();
            state = create.get();
        } // but a world that was larger keeps as much as possible
        return state;
    }

    /** For each noise that the game gives to a function. It can be the same one several times. */
    public static void given(DensityFunction.NoiseHolder holder) {
        Stretching stretching = CURRENT.get();
        if (stretching != null && stretching.parts != null && holder.noise() != null) {
            holder.noiseData().unwrapKey().map(stretching.parts::get).ifPresent(part -> stretching.stretch(holder.noise(), part));
        }
    }

    private void stretch(NormalNoise noise, Part part) {
        if (factors.of(part) != 1 && !stretched.containsKey(noise)) {
            Stretched entry = new Stretched(
                    noise, part, noise.first.lowestFreqInputFactor, noise.second.lowestFreqInputFactor);
            stretched.put(noise, entry);
            entry.by(factors.of(part));
        }
    }

    // Which noises

    static Map<ResourceKey<NormalNoise.NoiseParameters>, Part> parts(NoiseRouter router) {
        return NoiseParts.divide(
                noises(router.continents()),
                noises(router.erosion()),
                noises(router.temperature(), router.vegetation()));
    }

    /** All noises behind some functions, except those that only shift the borders a little. */
    private static Set<ResourceKey<NormalNoise.NoiseParameters>> noises(DensityFunction... functions) {
        Set<ResourceKey<NormalNoise.NoiseParameters>> all = new HashSet<>();
        Set<ResourceKey<NormalNoise.NoiseParameters>> shifts = new HashSet<>();
        for (DensityFunction function : functions) {
            function.mapAll(new DensityFunction.Visitor() {
                @Override
                public DensityFunction apply(DensityFunction part) {
                    if (part instanceof DensityFunctions.ShiftNoise shift) {
                        shift.offsetNoise().noiseData().unwrapKey().ifPresent(shifts::add);
                    }
                    return part;
                }

                @Override
                public DensityFunction.NoiseHolder visitNoise(DensityFunction.NoiseHolder noise) {
                    noise.noiseData().unwrapKey().ifPresent(all::add);
                    return noise;
                }
            });
        }
        all.removeAll(shifts);
        return all;
    }

    // Whether it works

    /**
     * Another mod can replace the functions or keep copies of the noises, and nobody would notice. So each part is put back for a
     * moment: if the world answers the same as before, it does not listen to these noises.
     */
    private void check(Climate.Sampler sampler) {
        for (Part part : Part.values()) {
            if (factors.of(part) == 1) {
                continue;
            }
            List<Stretched> noises =
                    stretched.values().stream().filter(noise -> noise.part == part).toList();
            List<DensityFunction> functions =
                    switch (part) {
                        case CLIMATE -> List.of(sampler.temperature(), sampler.humidity());
                        case MOUNTAINS -> List.of(sampler.erosion());
                        case CONTINENTS -> List.of(sampler.continentalness());
                    };
            List<double[]> larger = functions.stream().map(Stretching::values).toList();
            noises.forEach(noise -> noise.by(1));
            List<double[]> usual = functions.stream().map(Stretching::values).toList();
            boolean hasEffect = false;
            boolean isMissing = false;
            for (int i = 0; i < functions.size(); i++) {
                if (!Arrays.equals(larger.get(i), usual.get(i))) {
                    hasEffect = true;
                } else if (Arrays.stream(usual.get(i)).distinct().count() > 1) {
                    isMissing = true; // for example, the humidity grows, but the temperature does not
                }
            }
            hasEffect &= !isMissing;
            noises.forEach(noise -> noise.by(factors.of(part)));
            if (hasEffect) {
                inEffect.add(part);
            } else if (!parts.containsValue(part)
                    && usual.stream().allMatch(values -> Arrays.stream(values).distinct().count() == 1)) {
                absent.add(part);
            }
            LogUtils.getLogger()
                    .debug(
                            "{}: {} noises, in effect: {}",
                            part.id(),
                            noises.size(),
                            hasEffect);
        }
    }

    private static double[] values(DensityFunction function) {
        double[] values = new double[CHECKS];
        for (int i = 0; i < CHECKS; i++) {
            values[i] = function.compute(new DensityFunction.SinglePointContext(
                    (i - CHECKS / 2) * CHECK_DISTANCE, 0, (i * 7 % CHECKS - CHECKS / 2) * CHECK_DISTANCE));
        }
        return values;
    }
}
