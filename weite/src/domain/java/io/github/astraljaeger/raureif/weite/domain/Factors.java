package io.github.astraljaeger.raureif.weite.domain;

import java.util.Collection;

/** How many times as long and wide as usual each part of a world is. */
public record Factors(double climate, double mountains, double continents) {
    public static final double LEAST = 1;
    public static final double MOST = 4;

    /** As without this mod. */
    public static final Factors USUAL = new Factors(1, 1, 1);

    public Factors {
        for (double factor : new double[] {climate, mountains, continents}) {
            if (!(factor >= LEAST && factor <= MOST)) { // also if it is not a number
                throw new IllegalArgumentException("Not from " + LEAST + " to " + MOST + ": " + factor);
            }
        }
    }

    public double of(Part part) {
        return switch (part) {
            case CLIMATE -> climate;
            case MOUNTAINS -> mountains;
            case CONTINENTS -> continents;
        };
    }

    public boolean isUsual() {
        return equals(USUAL);
    }

    /** The same with the usual size for some parts. */
    public Factors without(Collection<Part> parts) {
        return new Factors(
                parts.contains(Part.CLIMATE) ? 1 : climate,
                parts.contains(Part.MOUNTAINS) ? 1 : mountains,
                parts.contains(Part.CONTINENTS) ? 1 : continents);
    }
}
