package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import io.github.astraljaeger.raureif.wasser.api.DroughtEndedEvent;
import io.github.astraljaeger.raureif.wasser.api.DroughtStartingEvent;
import io.github.astraljaeger.raureif.wasser.api.WaterApi;
import io.github.astraljaeger.raureif.wasser.api.WaterReserve;
import io.github.astraljaeger.raureif.wasser.api.WaterSourceFormedEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/** Wasser for scripts. Only touched if it is installed. */
final class WasserEvents {
    private WasserEvents() {}

    static void register(Part part) {
        part.listen(DroughtStartingEvent.class, event -> {
            if (RaureifEvents.DROUGHT_STARTING.hasListeners()) {
                RaureifEvents.ask(RaureifEvents.DROUGHT_STARTING, new KubeEvents.InLevel(event.getLevel()), event);
            }
        });
        part.listen(DroughtEndedEvent.class, event -> {
            if (RaureifEvents.DROUGHT_ENDED.hasListeners()) {
                RaureifEvents.tell(
                        RaureifEvents.DROUGHT_ENDED, new KubeEvents.DroughtEnded(event.getLevel(), event.isByRain()));
            }
        });
        part.listen(WaterSourceFormedEvent.class, event -> {
            if (RaureifEvents.WATER_SOURCE_FORMED.hasListeners()) {
                RaureifEvents.tell(
                        RaureifEvents.WATER_SOURCE_FORMED,
                        new KubeEvents.WaterSource(event.getLevel(), event.getPos(), event.isFree()));
            }
        });
    }

    static boolean isDrought(ServerLevel level) {
        return WaterApi.get().isDrought(level);
    }

    @Nullable
    static Answers.Reserve reserve(ServerLevel level, BlockPos pos) {
        WaterReserve reserve = WaterApi.get().reserve(level, pos);
        return reserve == null ? null : new Answers.Reserve(reserve.left(), reserve.most());
    }
}
