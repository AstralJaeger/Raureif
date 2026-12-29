package io.github.astraljaeger.raureif.dunst.example;

import io.github.astraljaeger.raureif.dunst.api.AcidRainStartingEvent;
import io.github.astraljaeger.raureif.dunst.api.AirApi;
import io.github.astraljaeger.raureif.dunst.api.AirQuality;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;

/** The example in the wiki, and nothing else, so that a test proves that it works. */
// In the constructor of your mod, if Dunst is loaded: AirExample.register();
public final class AirExample {
    public static void register() {
        AirApi.get().registerFilter(ResourceLocation.fromNamespaceAndPath("yourmod", "chimney"), AirExample::filter);
    }

    /** Wool right above a fire holds back three quarters of its smoke. */
    public static float filter(ServerLevel level, BlockPos source, float smoke) {
        return level.getBlockState(source.above()).is(Blocks.WHITE_WOOL) ? smoke / 4 : smoke;
    }

    /** For a generator that does not show in its block state that it burns something. Call it from its ticker. */
    public static void tickGenerator(ServerLevel level, BlockPos pos, boolean isBurning) {
        if (isBurning && level.getGameTime() % 1_200 == 0) {
            AirApi.get().emit(level, pos, 2); // twice as much as a furnace in a minute
        }
    }

    /** For an alarm: whether players should stay below a roof. */
    public static boolean isSmoggy(ServerLevel level, BlockPos pos) {
        AirQuality air = AirApi.get().quality(level, new ChunkPos(pos));
        return air != null && air.compareTo(AirQuality.SMOG) >= 0;
    }

    /** No acid rain in the first year of a world. Register it with NeoForge.EVENT_BUS.register(AirExample.class). */
    @SubscribeEvent
    public static void onAcidRain(AcidRainStartingEvent event) {
        if (event.getLevel().getGameTime() < 144L * 24_000) {
            event.setCanceled(true);
        }
    }
}
