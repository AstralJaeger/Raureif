package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.kern.api.ClimateModifier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.fml.common.Mod;

/**
 * Temperatures as a test needs them. Registered like those of any other mod, only exists in development, and does nothing
 * outside of the tests.
 */
@Mod(HitzeMod.ID)
public final class TestClimate {
    /** Degrees Celsius under the open sky in the Overworld, whatever else there is. Null for the real ones. */
    private static Float fixed;

    /** Part of the temperature that comes from a dangerous event, or 0 while there is none. */
    private static float danger;

    private static boolean asking;

    public TestClimate() {
        ClimateApi.get().registerModifier(id("gametest_fixed"), new ClimateModifier() {
            @Override
            public float offset(ServerLevel level, BlockPos pos) {
                if (fixed == null || asking || level.dimension() != Level.OVERWORLD) {
                    return 0f;
                }
                asking = true;
                try {
                    return fixed - ClimateApi.get().temperature(level, pos);
                } finally {
                    asking = false;
                }
            }
        });
        ClimateApi.get().registerCondition(id("gametest_danger"), new ClimateCondition() {
            @Override
            public boolean isActive(ServerLevel level) {
                return danger != 0;
            }

            @Override
            public float offset(ServerLevel level, BlockPos pos) {
                return danger;
            }

            @Override
            public boolean isDangerous() {
                return true;
            }
        });
    }

    static void fix(Float celsius) {
        fixed = celsius;
    }

    /** Kern notices it at the end of a tick. */
    static void setDanger(float celsius) {
        danger = celsius;
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, name);
    }
}
