package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.api.ComfortRangeEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ExposureDamageEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureStageChangedEvent;
import net.minecraft.server.level.ServerPlayer;

/** Hitze for scripts. Only touched if it is installed. */
final class HitzeEvents {
    private HitzeEvents() {}

    static void register(Part part) {
        part.listen(ExposureStageChangedEvent.class, event -> {
            if (RaureifEvents.EXPOSURE_STAGE_CHANGED.hasListeners()) {
                String stage = KernEvents.text(event.getCurrent());
                RaureifEvents.tell(
                        RaureifEvents.EXPOSURE_STAGE_CHANGED,
                        stage,
                        new KubeEvents.ExposureStage(
                                event.getPlayer(), KernEvents.text(event.getPrevious()), stage, event.isHot()));
            }
        });
        part.listen(ExposureDamageEvent.class, event -> {
            if (RaureifEvents.EXPOSURE_DAMAGE.hasListeners()) {
                RaureifEvents.ask(
                        RaureifEvents.EXPOSURE_DAMAGE, new KubeEvents.ExposureDamage(event.getPlayer(), event.isHot()), event);
            }
        });
        part.listen(ComfortRangeEvent.class, event -> {
            if (RaureifEvents.COMFORT_RANGE.hasListeners()) {
                KubeEvents.ComfortRange range = new KubeEvents.ComfortRange(event.getPlayer());
                RaureifEvents.tell(RaureifEvents.COMFORT_RANGE, range);
                range.end();
                event.addColdProtection((float) range.cold());
                event.addHeatProtection((float) range.heat());
            }
        });
    }

    static float exposure(ServerPlayer player) {
        return ExposureApi.get().exposure(player);
    }

    static Answers.Comfort comfortRange(ServerPlayer player) {
        ComfortRange range = ExposureApi.get().comfortRange(player);
        return new Answers.Comfort(range.coldest(), range.hottest());
    }
}
