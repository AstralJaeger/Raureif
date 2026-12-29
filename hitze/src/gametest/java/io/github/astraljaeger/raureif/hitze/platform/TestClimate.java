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

    /** Large enough that a float next to it has steps of about 0.0005, which every offset of an event is a multiple of. */
    private static final float ROUNDING = 4096f;

    private static boolean asking;

    public TestClimate() {
        // Kern adds one after the other to a float. The difference to the real temperature in one step would miss some
        // numbers by the last digit, on some dates only. So the first step leaves almost nothing except whole degrees, the
        // next two round that away. The result is the same on every date, and exact for whole degrees and without events.
        register("subtract", (level, pos) -> -real(level, pos));
        register("round_up", (level, pos) -> ROUNDING);
        register("round_down", (level, pos) -> -ROUNDING);
        register("fixed", (level, pos) -> fixed);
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

    private static void register(String name, ClimateModifier step) {
        ClimateApi.get()
                .registerModifier(
                        id("gametest_" + name),
                        (level, pos) -> fixed == null || asking || level.dimension() != Level.OVERWORLD ? 0f : step.offset(level, pos));
    }

    /** Without the steps above. */
    private static float real(ServerLevel level, BlockPos pos) {
        asking = true;
        try {
            return ClimateApi.get().temperature(level, pos);
        } finally {
            asking = false;
        }
    }

    static void fix(Float celsius) {
        fixed = celsius;
    }

    /** Kern notices it at the end of a tick. */
    static void setDanger(float celsius) {
        danger = celsius;
    }

    static String fixed() {
        return String.valueOf(fixed);
    }

    static float danger() {
        return danger;
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, name);
    }
}
