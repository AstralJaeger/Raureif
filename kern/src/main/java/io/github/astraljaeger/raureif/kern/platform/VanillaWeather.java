package io.github.astraljaeger.raureif.kern.platform;

import net.minecraft.server.level.ServerLevel;

/** The weather of the game as conditions. Uses the same values as the rest of the game, which fade in and out. */
final class VanillaWeather {
    private VanillaWeather() {}

    static boolean isRaining(ServerLevel level) {
        return hasWeather(level) && level.isRaining();
    }

    static boolean isThundering(ServerLevel level) {
        return hasWeather(level) && level.isThundering();
    }

    /**
     * If a world is loaded while it rains, the game also sets the rain in dimensions such as the Nether, and never
     * takes it back there.
     */
    private static boolean hasWeather(ServerLevel level) {
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
    }
}
