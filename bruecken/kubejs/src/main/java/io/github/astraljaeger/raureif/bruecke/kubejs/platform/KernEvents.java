package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.DayChangedEvent;
import io.github.astraljaeger.raureif.kern.api.SeasonChangedEvent;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/** Kern for scripts. */
final class KernEvents {
    private KernEvents() {}

    static String text(Enum<?> name) {
        return name.name().toLowerCase(Locale.ROOT);
    }

    static void onSeason(SeasonChangedEvent event) {
        if (RaureifEvents.SEASON_CHANGED.hasListeners()) {
            String season = text(event.getCurrent().season());
            RaureifEvents.tell(
                    RaureifEvents.SEASON_CHANGED,
                    season,
                    new KubeEvents.Season(event.getServer().overworld(), date(event.getPrevious()), date(event.getCurrent())));
        }
    }

    static void onDay(DayChangedEvent event) {
        if (RaureifEvents.DAY_CHANGED.hasListeners()) {
            RaureifEvents.tell(
                    RaureifEvents.DAY_CHANGED,
                    new KubeEvents.Season(event.getServer().overworld(), date(event.getPrevious()), date(event.getCurrent())));
        }
    }

    private static Answers.Season date(SeasonInfo info) {
        return new Answers.Season(
                text(info.season()), info.dayOfSeason(), info.seasonLength(), info.dayOfYear(), info.year());
    }

    @Nullable
    static Answers.Season season(ServerLevel level) {
        SeasonInfo info = ClimateApi.get().season(level);
        return info == null ? null : date(info);
    }

    static float temperature(ServerLevel level, BlockPos pos) {
        return ClimateApi.get().temperature(level, pos);
    }

    static boolean isSheltered(ServerLevel level, BlockPos pos) {
        return ClimateApi.get().isSheltered(level, pos);
    }

    static boolean isWarmed(ServerLevel level, BlockPos pos) {
        return ClimateApi.get().isWarmed(level, pos);
    }

    static boolean isCooled(ServerLevel level, BlockPos pos) {
        return ClimateApi.get().isCooled(level, pos);
    }

    static boolean hasHeatSource(ServerLevel level, BlockPos pos, int radius) {
        return ClimateApi.get().hasHeatSourceNearby(level, pos, radius);
    }
}
