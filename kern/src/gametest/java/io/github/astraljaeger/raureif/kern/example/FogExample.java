package io.github.astraljaeger.raureif.kern.example;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;

/** The example in the wiki, and nothing else, so that the build proves that it compiles. */
// In the constructor of your mod, if Kern is loaded: FogExample.register();
public final class FogExample {
    private static final ResourceLocation FOG = ResourceLocation.fromNamespaceAndPath("yourmod", "fog");

    /** In the mod that knows it. */
    public static void register() {
        ClimateApi.get().registerPlaceCondition(FOG, FogExample::isFoggy);
    }

    /** The chunk may be missing, and must not be loaded for this. */
    private static boolean isFoggy(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBiome(pos).is(Biomes.SWAMP) && !level.isDay();
    }

    /** In any other mod, also if the first one is not installed. The answer is false then. */
    public static boolean isLampUseful(ServerLevel level, BlockPos pos) {
        return ClimateApi.get().isActiveAt(level, pos, ResourceLocation.parse("yourmod:fog"));
    }
}
