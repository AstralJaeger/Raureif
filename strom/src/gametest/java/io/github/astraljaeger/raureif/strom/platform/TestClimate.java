package io.github.astraljaeger.raureif.strom.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/** Temperatures as a test needs them. Only exists in development, and does nothing outside of the tests. */
@Mod(StromMod.ID)
public final class TestClimate {
    /** Degrees Celsius in the Overworld, or null for the real ones. */
    @Nullable
    private static Float fixed;

    private static boolean asking;

    public TestClimate() {
        ClimateApi.get()
                .registerModifier(ResourceLocation.fromNamespaceAndPath(StromMod.ID, "gametest"), TestClimate::offset);
    }

    private static float offset(ServerLevel level, BlockPos pos) {
        if (fixed == null || asking || level.dimension() != Level.OVERWORLD) {
            return 0;
        }
        asking = true;
        try {
            return fixed - ClimateApi.get().dayTemperature(level, pos);
        } finally {
            asking = false;
        }
    }

    static void fix(@Nullable Float celsius) {
        fixed = celsius;
    }

    static String fixed() {
        return String.valueOf(fixed);
    }
}
