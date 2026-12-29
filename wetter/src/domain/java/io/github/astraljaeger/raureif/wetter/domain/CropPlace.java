package io.github.astraljaeger.raureif.wetter.domain;

import io.github.astraljaeger.raureif.wetter.domain.CropGrowth.Remedy;

/**
 * Everything that decides how fast a crop grows in its place, apart from rain and what protects it. Growth, bone meal and
 * the command all ask this, so they always agree.
 *
 * @param temperature by day under the open sky, right now
 * @param seasonFactor from {@link CropGrowth#seasonFactor}
 * @param roofKeepsOutCold as in {@link CropGrowth#sheltered(PlantClimate, float, float, boolean)}
 * @param harmlessHeat degrees of the temperature that come from a heatwave, if the crop stands on wet farmland. Otherwise
 *     0. Anything else that changes the temperature at the same time still counts.
 */
public record CropPlace(
        PlantClimate plant, float temperature, float seasonFactor, boolean roofKeepsOutCold, float harmlessHeat) {
    /** What protects a crop, from the least to the most. */
    public enum Protection {
        OPEN_SKY,
        ROOF,
        /** Together with a heat source nearby. */
        HEATED_ROOF
    }

    /** Speed in dry weather. More protection never makes it slower. */
    public float speed(Protection protection) {
        float now = speed(protection, temperature);
        return harmlessHeat > 0 ? CropGrowth.onWetSoil(now, speed(protection, temperature - harmlessHeat)) : now;
    }

    /** Speed under the open sky while rain falls on the crop. Both bonuses together would be too much. */
    public float speedInRain() {
        float dry = speed(Protection.OPEN_SKY);
        return harmlessHeat > 0 ? dry : CropGrowth.inRain(dry);
    }

    private float speed(Protection protection, float temperature) {
        float outdoor = CropGrowth.outdoor(plant, temperature, seasonFactor);
        if (protection == Protection.OPEN_SKY) {
            return outdoor;
        }
        float sheltered = CropGrowth.sheltered(plant, temperature, outdoor, roofKeepsOutCold);
        return protection == Protection.ROOF ? sheltered : CropGrowth.heated(plant, temperature, sheltered);
    }

    /** What lets the crop grow here if it does not. */
    public Remedy remedy() {
        Remedy now = Remedy.of(plant, temperature, roofKeepsOutCold);
        if (harmlessHeat == 0 || now == Remedy.NONE) {
            return now;
        }
        Remedy usual = Remedy.of(plant, temperature - harmlessHeat, roofKeepsOutCold);
        return usual == Remedy.NONE || now == Remedy.HOPELESS ? usual : now;
    }

    /** The same place with wet farmland, in a heatwave that adds this many degrees. */
    public CropPlace onWetSoil(float heat) {
        return new CropPlace(plant, temperature, seasonFactor, roofKeepsOutCold, heat);
    }
}
