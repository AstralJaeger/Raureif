package io.github.astraljaeger.raureif.bruecke.coldsweat.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/** The temperature that a test needs, on every date. Does nothing outside of the tests. */
@Mod(BrueckeColdSweatMod.ID)
public final class TestClimate {
    /** Degrees Celsius wherever there are seasons. Null for the real ones. */
    @Nullable
    static Float fixed;

    private static boolean asking;

    public TestClimate() {
        ClimateApi.get()
                .registerModifier(ResourceLocation.fromNamespaceAndPath(BrueckeColdSweatMod.ID, "gametest"), TestClimate::offset);
    }

    private static float offset(ServerLevel level, BlockPos pos) {
        if (fixed == null || asking || !ClimateApi.get().hasSeasons(level)) {
            return 0;
        }
        asking = true;
        try {
            return fixed - ClimateApi.get().temperature(level, pos);
        } finally {
            asking = false;
        }
    }
}
