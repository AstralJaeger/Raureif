package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.EventResult;
import dev.latvian.mods.kubejs.event.EventTargetType;
import dev.latvian.mods.kubejs.event.KubeEvent;
import dev.latvian.mods.kubejs.event.TargetedEventHandler;
import dev.latvian.mods.kubejs.script.ConsoleJS;
import dev.latvian.mods.rhino.type.TypeInfo;
import java.util.List;
import java.util.function.Supplier;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * All events for scripts, also those of Raureif mods that are missing. They then never come, but a script that listens to them
 * still works.
 */
final class RaureifEvents {
    static final EventGroup GROUP = EventGroup.of("RaureifEvents");

    static final List<String> SEASONS = List.of("spring", "summer", "fall", "winter");
    static final List<String> WEATHER =
            List.of("late_frost", "early_frost", "heatwave", "blizzard", "hail", "thunderstorm");
    static final List<String> STAGES = List.of("comfortable", "noticeable", "strong", "severe", "harmful");
    static final List<String> AIR = List.of("clear", "haze", "smog", "heavy_smog");

    static final TargetedEventHandler<String> SEASON_CHANGED =
            GROUP.server("seasonChanged", () -> KubeEvents.Season.class).supportsTarget(oneOf("season", SEASONS));
    static final EventHandler DAY_CHANGED = GROUP.server("dayChanged", () -> KubeEvents.Season.class);

    static final TargetedEventHandler<String> WEATHER_ANNOUNCED = GROUP.server("weatherAnnounced", () -> KubeEvents.Weather.class)
            .hasResult()
            .supportsTarget(oneOf("weather event", WEATHER));
    static final TargetedEventHandler<String> WEATHER_STARTED =
            GROUP.server("weatherStarted", () -> KubeEvents.Weather.class).supportsTarget(oneOf("weather event", WEATHER));
    static final TargetedEventHandler<String> WEATHER_ENDED =
            GROUP.server("weatherEnded", () -> KubeEvents.WeatherEnded.class).supportsTarget(oneOf("weather event", WEATHER));
    static final EventHandler HAIL_DAMAGES_CROP =
            GROUP.server("hailDamagesCrop", () -> KubeEvents.BlockChange.class).hasResult();

    static final TargetedEventHandler<String> EXPOSURE_STAGE_CHANGED =
            GROUP.server("exposureStageChanged", () -> KubeEvents.ExposureStage.class).supportsTarget(oneOf("stage", STAGES));
    static final EventHandler EXPOSURE_DAMAGE =
            GROUP.server("exposureDamage", () -> KubeEvents.ExposureDamage.class).hasResult();
    static final EventHandler COMFORT_RANGE = GROUP.server("comfortRange", () -> KubeEvents.ComfortRange.class);

    static final EventHandler DROUGHT_STARTING =
            GROUP.server("droughtStarting", () -> KubeEvents.InLevel.class).hasResult();
    static final EventHandler DROUGHT_ENDED = GROUP.server("droughtEnded", () -> KubeEvents.DroughtEnded.class);
    static final EventHandler WATER_SOURCE_FORMED = GROUP.server("waterSourceFormed", () -> KubeEvents.WaterSource.class);

    static final TargetedEventHandler<String> AIR_QUALITY_CHANGED =
            GROUP.server("airQualityChanged", () -> KubeEvents.AirQuality.class).supportsTarget(oneOf("air quality", AIR));
    static final EventHandler ACID_RAIN_STARTING =
            GROUP.server("acidRainStarting", () -> KubeEvents.InChunk.class).hasResult();

    static final EventHandler BLOCK_AGING = GROUP.server("blockAging", () -> KubeEvents.BlockChange.class).hasResult();
    static final EventHandler BLOCK_AGED = GROUP.server("blockAged", () -> KubeEvents.BlockChange.class);

    /** Events that a script causes while it is told of another one. More of them mean that it would never end. */
    private static final int MOST_NESTED = 8;

    private static int nested;

    private RaureifEvents() {}

    /** KubeJS itself takes an unknown name for none at all, and then tells the script of everything. */
    private static EventTargetType<String> oneOf(String what, List<String> names) {
        return EventTargetType.create(String.class)
                .transformer(name -> new Arguments(null).name(what, names, name))
                .describeType(TypeInfo.STRING);
    }

    /** Tells the scripts that want to hear of it. Only call it if there are any. */
    static EventResult tell(EventHandler handler, KubeEvent event) {
        return tell(handler, () -> handler.post(event));
    }

    static EventResult tell(TargetedEventHandler<String> handler, String target, KubeEvent event) {
        return tell(handler, () -> handler.post(event, target));
    }

    /** The same for events that a script can prevent. */
    static void ask(EventHandler handler, KubeEvent event, ICancellableEvent original) {
        tell(handler, event).applyCancel(original);
    }

    private static EventResult tell(EventHandler handler, Supplier<EventResult> post) {
        if (nested >= MOST_NESTED) {
            ConsoleJS.SERVER.error(handler + ": a script causes this event while it is told of it, again and again. It is not told any more this time.");
            return EventResult.PASS;
        }
        nested++;
        try {
            return post.get();
        } finally {
            nested--;
        }
    }
}
