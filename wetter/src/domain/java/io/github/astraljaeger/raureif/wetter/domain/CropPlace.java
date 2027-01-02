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
    /** What protects a crop. Heated and cooled mean that something warm or cold is near. */
    public enum Protection {
        OPEN_SKY,
        ROOF,
        HEATED_ROOF,
        COOLED_ROOF,
        /** Below greenhouse glass. Without anything warm or cold near, that is an ordinary roof that also keeps out a frost. */
        HEATED_GREENHOUSE,
        COOLED_GREENHOUSE
    }

    /** With a roof and what this place needs besides it. */
    public Protection best(boolean greenhouse) {
        if (needsCooling()) {
            return greenhouse ? Protection.COOLED_GREENHOUSE : Protection.COOLED_ROOF;
        }
        return greenhouse ? Protection.HEATED_GREENHOUSE : Protection.HEATED_ROOF;
    }

    /** Whether the crop needs something cold below its roof, and not something warm. On wet farmland, a heatwave does no harm. */
    public boolean needsCooling() {
        return CropGrowth.needsCooling(plant, temperature - harmlessHeat);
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
        float sheltered = CropGrowth.sheltered(plant, temperature, outdoor, roofKeepsOutCold);
        return switch (protection) {
            case OPEN_SKY -> outdoor;
            case ROOF -> sheltered;
            case HEATED_ROOF -> CropGrowth.heated(plant, temperature, sheltered);
            case COOLED_ROOF -> CropGrowth.cooled(plant, temperature, sheltered);
            case HEATED_GREENHOUSE ->
                CropGrowth.needsCooling(plant, temperature) ? sheltered : CropGrowth.inGreenhouse(plant, sheltered);
            case COOLED_GREENHOUSE ->
                CropGrowth.isTooCold(plant, temperature) ? sheltered : CropGrowth.inGreenhouse(plant, sheltered);
        };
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
