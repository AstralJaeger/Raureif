package io.github.astraljaeger.raureif.zeit.example;

import io.github.astraljaeger.raureif.zeit.api.AgingApi;
import io.github.astraljaeger.raureif.zeit.api.BlockAgedEvent;
import io.github.astraljaeger.raureif.zeit.api.BlockAgingEvent;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;

/** The example in the wiki, and nothing else, so that a test proves that it works. */
// In the constructor of your mod, if Zeit is loaded: AgingExample.register();
public final class AgingExample {
    public static void register() {
        AgingApi.get().registerProtection(ResourceLocation.fromNamespaceAndPath("yourmod", "beacon"), AgingExample::isProtected);
    }

    /** Whatever stands right on the base of a beacon stays as it is. */
    public static boolean isProtected(ServerLevel level, BlockPos pos, BlockState state) {
        return level.getBlockState(pos.below()).is(BlockTags.BEACON_BASE_BLOCKS);
    }

    /** For a tool that tells a builder what will become of a block. */
    public static Optional<BlockState> lookAhead(ServerLevel level, BlockPos pos) {
        return AgingApi.get().next(level, pos);
    }

    /** No cracked stone bricks in the first year of a world. Register it with NeoForge.EVENT_BUS.register(AgingExample.class). */
    @SubscribeEvent
    public static void onAging(BlockAgingEvent event) {
        if (event.getAfter().is(Blocks.CRACKED_STONE_BRICKS) && event.getLevel().getGameTime() < 144L * 24_000) {
            event.setCanceled(true);
        }
    }

    /** Counts what has aged. */
    public static int aged;

    @SubscribeEvent
    public static void onAged(BlockAgedEvent event) {
        aged++;
    }
}
