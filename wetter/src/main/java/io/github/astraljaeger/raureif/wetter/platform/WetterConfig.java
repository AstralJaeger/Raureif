package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.EnumMap;
import java.util.Map;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class WetterConfig {
    static final ModConfigSpec.BooleanValue GROWTH;
    static final ModConfigSpec.DoubleValue SLOWDOWN;
    static final ModConfigSpec.BooleanValue BEES_REST;
    static final ModConfigSpec.BooleanValue RAIN;
    static final ModConfigSpec.IntValue WARNING_MINUTES;
    static final Map<WeatherEvent, ModConfigSpec.IntValue> MAXIMUM = new EnumMap<>(WeatherEvent.class);
    static final ModConfigSpec SPEC;

    private static final int TICKS_PER_MINUTE = 20 * 60;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("growth");
        GROWTH = builder.comment(
                        "Crops and saplings grow more slowly, depending on the season. In winter, crops without a roof",
                        "do not grow and refuse bone meal.",
                        "Turn this off to get back the normal growth of the game, also in winter.")
                .define("enabled", true);
        SLOWDOWN = builder.comment(
                        "How many times as long crops and saplings take in summer. The season changes this further.",
                        "At 1, they grow at normal speed in spring and summer and slower in fall. In winter, saplings",
                        "are slower still, and crops do not grow outdoors.")
                .defineInRange("slowdown", 3.0, 1.0, CropSpeeds.MAX_SPEED);
        builder.pop();
        builder.push("bees");
        BEES_REST = builder.comment(
                        "Bees stay in their hive while nights freeze, from late fall to early spring in plains.",
                        "Turn this off to get back the normal bees of the game.")
                .define("restInWinter", true);
        builder.pop();
        builder.push("rain");
        RAIN = builder.comment(
                        "Wetter decides when it rains and thunders, depending on the season.",
                        "Turn this off to get back the normal weather of the game at once. There are no planned",
                        "thunderstorms then either, whatever maxThunderstorms says.")
                // The name alone would be the same as for growth.
                .translation(WetterMod.ID + ".configuration.rain.enabled")
                .define("enabled", true);
        builder.pop();
        builder.comment(
                        "Weather events are planned when a season starts. Only thunderstorms have an effect so far.",
                        "The limits count from the next season, but 0 switches an event off at once.",
                        "They are for a season of " + WeatherEvent.USUAL_SEASON + " days, the default. In longer or shorter seasons",
                        "they grow or shrink with it, so events are about as frequent. Only frosts stay at one per season.")
                .push("events");
        WARNING_MINUTES = builder.comment("Minutes between the warning and the start of an event.")
                .defineInRange("warningMinutes", 2, 2, 20);
        defineMaximum(builder, WeatherEvent.LATE_FROST, "maxLateFrosts", "Late frosts per spring, at most.");
        defineMaximum(builder, WeatherEvent.EARLY_FROST, "maxEarlyFrosts", "Early frosts per fall, at most.");
        defineMaximum(builder, WeatherEvent.HEATWAVE, "maxHeatwaves", perSeason("Heatwaves per summer"));
        defineMaximum(builder, WeatherEvent.BLIZZARD, "maxBlizzards", perSeason("Blizzards per winter"));
        defineMaximum(builder, WeatherEvent.HAIL, "maxHail", perSeason("Hailstorms per spring and per summer"));
        defineMaximum(
                builder,
                WeatherEvent.THUNDERSTORM,
                "maxThunderstorms",
                perSeason("Thunderstorms per summer and per fall"));
        builder.pop();
        SPEC = builder.build();
    }

    private WetterConfig() {}

    private static String perSeason(String events) {
        return events + " of " + WeatherEvent.USUAL_SEASON + " days, at most.";
    }

    private static void defineMaximum(
            ModConfigSpec.Builder builder, WeatherEvent type, String name, String comment) {
        MAXIMUM.put(type, builder.comment(comment)
                .defineInRange(name, type.defaultMaximum(), 0, type.isFrost() ? 1 : 30));
    }

    /** Limit for a season of the usual length, 0 if the event is switched off. */
    static int maximum(WeatherEvent type) {
        // A thunderstorm needs the rain of Wetter.
        return type == WeatherEvent.THUNDERSTORM && !RAIN.getAsBoolean() ? 0 : MAXIMUM.get(type).getAsInt();
    }

    static int warningTicks() {
        return WARNING_MINUTES.getAsInt() * TICKS_PER_MINUTE;
    }
}
