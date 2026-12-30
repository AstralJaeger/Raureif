package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import io.github.astraljaeger.raureif.dunst.api.AcidRainStartingEvent;
import io.github.astraljaeger.raureif.dunst.api.AirApi;
import io.github.astraljaeger.raureif.dunst.api.AirQuality;
import io.github.astraljaeger.raureif.dunst.api.AirQualityChangedEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;

/** Dunst for scripts. Only touched if it is installed. */
final class DunstEvents {
    private DunstEvents() {}

    static void register(Part part) {
        part.listen(AirQualityChangedEvent.class, event -> {
            if (RaureifEvents.AIR_QUALITY_CHANGED.hasListeners()) {
                String quality = KernEvents.text(event.getNow());
                RaureifEvents.tell(
                        RaureifEvents.AIR_QUALITY_CHANGED,
                        quality,
                        new KubeEvents.AirQuality(
                                event.getLevel(), event.getChunk(), KernEvents.text(event.getBefore()), quality));
            }
        });
        part.listen(AcidRainStartingEvent.class, event -> {
            if (RaureifEvents.ACID_RAIN_STARTING.hasListeners()) {
                RaureifEvents.ask(
                        RaureifEvents.ACID_RAIN_STARTING, new KubeEvents.InChunk(event.getLevel(), event.getChunk()), event);
            }
        });
    }

    @Nullable
    static String quality(ServerLevel level, BlockPos pos) {
        AirQuality quality = AirApi.get().quality(level, new ChunkPos(pos));
        return quality == null ? null : KernEvents.text(quality);
    }
}
