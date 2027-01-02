package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateCondition;
import io.github.astraljaeger.raureif.kern.api.ClimateModifier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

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

    /** Large enough that a float next to it has steps of about 0.0005, which every offset of an event is a multiple of. */
    private static final float ROUNDING = 4096f;

    private static boolean asking;

    /** Where something waters crops from above. */
    @Nullable
    static BlockPos sprinkled;

    public TestClimate() {
        // Kern adds one after the other to a float. The difference to the real temperature in one step would miss some
        // numbers by the last digit, on some dates only. So the first step leaves almost nothing except whole degrees, the
        // next two round that away. The result is the same on every date, and exact for whole degrees and without events.
        register("subtract", (level, pos) -> -real(level, pos));
        register("round_up", (level, pos) -> ROUNDING);
        register("round_down", (level, pos) -> -ROUNDING);
        register("fixed", (level, pos) -> fixed);
        ClimateApi.get().registerPlaceCondition(id("gametest_sprinkled"), (level, pos) -> pos.equals(sprinkled));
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

    private static void register(String name, ClimateModifier step) {
        ClimateApi.get()
                .registerModifier(
                        id("gametest_" + name),
                        (level, pos) -> fixed == null || asking ? 0f : step.offset(level, pos));
    }

    /** Without the steps above. */
    private static float real(ServerLevel level, BlockPos pos) {
        asking = true;
        try {
            return ClimateApi.get().dayTemperature(level, pos);
        } finally {
            asking = false;
        }
    }

    static void fix(Float celsius) {
        fixed = celsius;
        Snowfall.INSTANCE.forget();
    }

    static void startEvent(Float celsius) {
        event = celsius;
        Snowfall.INSTANCE.forget();
    }

    static String fixed() {
        return String.valueOf(fixed);
    }

    static String event() {
        return String.valueOf(event);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(WetterMod.ID, name);
    }
}
