package io.github.astraljaeger.raureif.kern.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored per world. */
final class KernConfig {
    static final ModConfigSpec.IntValue SEASON_LENGTH;
    static final ModConfigSpec.BooleanValue PAUSE_WHEN_EMPTY;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("calendar");
        SEASON_LENGTH = builder.comment("Days per season. Changing this in an existing world also changes its current date.")
                .defineInRange("seasonLengthDays", 12, 1, 1000);
        PAUSE_WHEN_EMPTY = builder.comment("Stops the calendar while no player is online.")
                .define("pauseWhenEmpty", true);
        builder.pop();
        SPEC = builder.build();
    }

    private KernConfig() {}
}
