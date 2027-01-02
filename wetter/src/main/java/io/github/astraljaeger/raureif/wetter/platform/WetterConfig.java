package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.SnowCover;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.EnumMap;
import java.util.Map;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class WetterConfig {
    static final ModConfigSpec.BooleanValue GROWTH;
    static final ModConfigSpec.DoubleValue SLOWDOWN;
    static final ModConfigSpec.BooleanValue BEES_REST;
    static final ModConfigSpec.BooleanValue CATS;
    static final ModConfigSpec.BooleanValue DOGS_PLAY;
    static final ModConfigSpec.BooleanValue DOGS_SEEK_SHADE;
    static final ModConfigSpec.BooleanValue VILLAGERS;
    static final ModConfigSpec.BooleanValue RAIN;
    static final ModConfigSpec.BooleanValue SNOW;
    static final ModConfigSpec.IntValue MAX_LAYERS;
    static final ModConfigSpec.IntValue ICE_DISTANCE;
    static final ModConfigSpec.IntValue WARNING_MINUTES;
    static final Map<WeatherEvent, ModConfigSpec.IntValue> MAXIMUM = new EnumMap<>(WeatherEvent.class);
    static final ModConfigSpec SPEC;

    private static final int TICKS_PER_MINUTE = 20 * 60;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("growth");
        GROWTH = builder.comment(
                        "Crops and saplings grow more slowly, depending on the temperature by day. Where it is too cold or",
                        "too hot, crops do not grow and refuse bone meal. A roof helps, and a heat source against the cold.",
                        "Turn this off to get back the normal growth of the game everywhere.")
                .define("enabled", true);
        SLOWDOWN = builder.comment(
                        "How many times as long crops and saplings take at 24 °C, as in plains in the middle of summer.",
                        "Other temperatures and the season change this further. Nothing grows faster than in the normal game.")
                .defineInRange("slowdown", 3.0, 1.0, 100.0);
        builder.pop();
        builder.push("bees");
        BEES_REST = builder.comment(
                        "Bees stay in their hive while nights freeze, from late fall to early spring in plains.",
                        "Turn this off to get back the normal bees of the game.")
                .define("restInWinter", true);
        builder.pop();
        builder.push("cats");
        CATS = builder.comment(
                        "Cats look for a warm fire below a roof when a blizzard is announced, and stay there until it is over.",
                        "Those that were told to sit stay where they are.")
                .define("seekWarmth", true);
        builder.pop();
        builder.push("dogs");
        DOGS_PLAY = builder.comment(
                        "Dogs and wolves with nothing to do run around in snow and shake it off. On some nights, a tame one sits in it.")
                .define("playInSnow", true);
        DOGS_SEEK_SHADE = builder.comment(
                        "From 30 °C on, dogs and wolves with nothing to do go into shallow water or sit down in the shade.")
                .define("seekShade", true);
        builder.pop();
        builder.push("villagers");
        VILLAGERS = builder.comment(
                        "On evenings with 0 °C or less, villagers stand around a burning campfire or furnace near their bell until they go to bed.")
                .define("gatherAtFires", true);
        builder.pop();
        builder.push("rain");
        RAIN = builder.comment(
                        "Wetter decides when it rains and thunders, depending on the season.",
                        "Turn this off to get back the normal weather of the game at once. There are no planned",
                        "thunderstorms and blizzards then either, whatever maxThunderstorms and maxBlizzards say.")
                // The name alone would be the same as for growth.
                .translation(WetterMod.ID + ".configuration.rain.enabled")
                .define("enabled", true);
        builder.pop();
        builder.push("snow");
        SNOW = builder.comment(
                        "Rain falls as snow where it is 0 °C or colder, and snow as rain where it is warmer. Snow on the",
                        "ground builds up and melts with the temperature, and water freezes and thaws. Turn this off to get",
                        "back the rule of the normal game, where only the biome and the height count. Snow and ice that",
                        "are there already then stay.")
                .translation(WetterMod.ID + ".configuration.snow.enabled")
                .define("enabled", true);
        MAX_LAYERS = builder.comment(
                        "Layers that snow builds up to. Mobs cannot walk over more than 4. Deeper snow never melts, so",
                        "lower this in summer. The game rule snowAccumulationHeight does not count, but 0 stops new snow.")
                .defineInRange("maxLayers", 4, 1, SnowCover.MOST_LAYERS);
        ICE_DISTANCE = builder.comment(
                        "Water stays liquid within this many blocks of a block entity, such as a machine or a chest. With 0, it",
                        "freezes there too, and players have to protect it with a heat source.")
                .defineInRange("iceDistance", 0, 0, 16);
        builder.pop();
        builder.comment(
                        "Weather events are planned when a season starts.",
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
        // Thunderstorms and blizzards need the rain of Wetter.
        return type.needsSky() && !RAIN.getAsBoolean() ? 0 : MAXIMUM.get(type).getAsInt();
    }

    static int warningTicks() {
        return WARNING_MINUTES.getAsInt() * TICKS_PER_MINUTE;
    }
}
