package io.github.astraljaeger.raureif.bruecke.create.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/** The temperature that a test needs, on every date. Does nothing outside of the tests. */
@Mod(BrueckeCreateMod.ID)
public final class TestCold {
    /** Degrees Celsius under the open sky in the Overworld. Null for the real ones. */
    @Nullable
    static Float fixed;

    private static boolean asking;

    public TestCold() {
        ClimateApi.get()
                .registerModifier(ResourceLocation.fromNamespaceAndPath(BrueckeCreateMod.ID, "gametest"), TestCold::offset);
    }

    private static float offset(ServerLevel level, BlockPos pos) {
        if (fixed == null || asking || level.dimension() != Level.OVERWORLD) {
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
