package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import io.github.astraljaeger.raureif.zeit.api.AgingApi;
import io.github.astraljaeger.raureif.zeit.api.BlockAgedEvent;
import io.github.astraljaeger.raureif.zeit.api.BlockAgingEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Zeit for scripts. Only touched if it is installed. */
final class ZeitEvents {
    private ZeitEvents() {}

    static void register(Part part) {
        part.listen(BlockAgingEvent.class, event -> {
            if (RaureifEvents.BLOCK_AGING.hasListeners()) {
                RaureifEvents.ask(
                        RaureifEvents.BLOCK_AGING,
                        new KubeEvents.BlockChange(event.getLevel(), event.getPos(), event.getBefore(), event.getAfter()),
                        event);
            }
        });
        part.listen(BlockAgedEvent.class, event -> {
            if (RaureifEvents.BLOCK_AGED.hasListeners()) {
                RaureifEvents.tell(
                        RaureifEvents.BLOCK_AGED,
                        new KubeEvents.BlockChange(event.getLevel(), event.getPos(), event.getBefore(), event.getAfter()));
            }
        });
    }

    @Nullable
    static BlockState next(ServerLevel level, BlockPos pos) {
        return AgingApi.get().next(level, pos).orElse(null);
    }
}
