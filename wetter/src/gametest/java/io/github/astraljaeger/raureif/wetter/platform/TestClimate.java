package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.kern.api.ClimateModifier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.common.Mod;

/**
 * Temperatures as a test needs them. Registered like those of any other mod, only exists in development, and does nothing
 * outside of the tests.
 */
@Mod(WetterMod.ID)
public final class TestClimate {
    /** Degrees Celsius everywhere by day, whatever the biome, height, date and conditions are. Null for the real ones. */
    private static Float fixed;

    /** Temperature of an event, or null while there is none. Kern notices it at the end of a tick. */
    private static Float event;

    private static boolean asking;

    public TestClimate() {
        ClimateApi.get().registerModifier(id("gametest_fixed"), new ClimateModifier() {
            @Override
            public float offset(ServerLevel level, BlockPos pos) {
                if (fixed == null || asking) {
                    return 0f;
                }
                asking = true;
                try {
                    return fixed - ClimateApi.get().dayTemperature(level, pos);
                } finally {
                    asking = false;
                }
            }
        });
        ClimateApi.get().registerCondition(id("gametest_event"), new ClimateCondition() {
            @Override
            public boolean isActive(ServerLevel level) {
                return event != null;
            }

            @Override
            public float offset(ServerLevel level, BlockPos pos) {
                return event == null ? 0f : event;
            }
        });
    }

    static void fix(Float celsius) {
        fixed = celsius;
        Snowfall.INSTANCE.forget();
    }

    static void startEvent(Float celsius) {
        event = celsius;
        Snowfall.INSTANCE.forget();
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(WetterMod.ID, name);
    }
}
