package io.github.astraljaeger.raureif.wasser.example;

import io.github.astraljaeger.raureif.wasser.api.DroughtStartingEvent;
import io.github.astraljaeger.raureif.wasser.api.WaterApi;
import io.github.astraljaeger.raureif.wasser.api.WaterReserve;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;

/** The example in the wiki, and nothing else, so that a test proves that it works. */
// In the constructor of your mod, if Wasser is loaded: WaterExample.register();
public final class WaterExample {
    public static void register() {
        WaterApi.get().registerProtection(ResourceLocation.fromNamespaceAndPath("yourmod", "well"), WaterExample::isWell);
    }

    /** Water above a lodestone is a well, which never runs dry. */
    public static boolean isWell(ServerLevel level, BlockPos source) {
        return level.getBlockState(source.below()).is(Blocks.LODESTONE);
    }

    /** For a gauge: the redstone signal for the water that is left in a chunk. */
    public static int signal(ServerLevel level, BlockPos pos) {
        WaterReserve reserve = WaterApi.get().reserve(level, pos);
        return reserve == null ? 15 : Math.round(15 * reserve.left() / reserve.most());
    }

    /** For a pump: take a source only if it comes back, so that the pond never gets empty. */
    public static boolean mayPump(ServerLevel level, BlockPos source) {
        return WaterApi.get().canSourceForm(level, source);
    }

    /** No drought in the first year of a world. Register it with NeoForge.EVENT_BUS.register(WaterExample.class). */
    @SubscribeEvent
    public static void onDrought(DroughtStartingEvent event) {
        if (event.getLevel().getGameTime() < 144L * 24_000) {
            event.setCanceled(true);
        }
    }
}
