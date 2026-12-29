package io.github.astraljaeger.raureif.kern.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class KernConfig {
    static final ModConfigSpec.IntValue SEASON_LENGTH;
    static final ModConfigSpec.IntValue START_DAY;
    static final ModConfigSpec.BooleanValue PAUSE_WHEN_EMPTY;
    static final ModConfigSpec.BooleanValue ALTITUDE_COOLING;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("calendar");
        SEASON_LENGTH = builder.comment(
                        "Days per season. Changing this in an existing world also changes its current date, and with it",
                        "the temperature.")
                .defineInRange("seasonLengthDays", 36, 1, 1000);
        START_DAY = builder.comment(
                        "Day on which a new world starts, counted from day 1 of spring through all seasons. With 36 days per",
                        "season, 19 is the middle of spring and 37 is day 1 of summer. After a whole year it starts over.",
                        "A world that already has a calendar keeps its date.")
                .defineInRange("startDay", 1, 1, 4000);
        PAUSE_WHEN_EMPTY = builder.comment("Stops the calendar while no player is online.")
                .define("pauseWhenEmpty", true);
        builder.pop();
        builder.push("climate");
        ALTITUDE_COOLING = builder.comment(
                        "Makes it colder high up, by 1 °C per 16 blocks above y = 80.",
                        "Turn this off for skyblock worlds.")
                .define("altitudeCooling", true);
        builder.pop();
        SPEC = builder.build();
    }

    private KernConfig() {}
}
