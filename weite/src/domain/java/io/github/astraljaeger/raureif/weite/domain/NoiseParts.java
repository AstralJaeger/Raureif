package io.github.astraljaeger.raureif.weite.domain;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Which noise belongs to which part, for a world whose noises nobody knows in advance. */
public final class NoiseParts {
    private NoiseParts() {}

    /**
     * Mods can use one noise for several things. It then belongs to the shape of the land, because a coast or a valley that
     * moves would be more surprising than a climate zone that stays small.
     *
     * <p>Noises that only decide about single peaks, valleys and rivers are not here, so they keep their size. In Tectonic, those
     * also follow the noises of mountains and continents, which must grow all the same.
     *
     * @param continents all noises that decide about land and sea
     * @param erosion the same for mountains and plains
     * @param climate the same for temperature and humidity
     */
    public static <N> Map<N, Part> divide(Set<N> continents, Set<N> erosion, Set<N> climate) {
        Map<N, Part> parts = new HashMap<>();
        climate.forEach(noise -> parts.put(noise, Part.CLIMATE));
        erosion.forEach(noise -> parts.put(noise, Part.MOUNTAINS));
        continents.forEach(noise -> parts.put(noise, Part.CONTINENTS));
        return parts;
    }
}
