package io.github.astraljaeger.raureif.kern.example;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** The example in the wiki, and nothing else, so that the build proves that it compiles. */
// In the constructor of your mod, if Kern is loaded: PumpExample.register();
public final class PumpExample {
    public static void register() {
        ClimateApi.get().registerWaterReport(ResourceLocation.fromNamespaceAndPath("yourmod", "pump"), PumpExample::describe);
    }

    private static List<Component> describe(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(Blocks.HOPPER)
                ? List.of(Component.translatable("commands.yourmod.water.pump"))
                : List.of();
    }
}
