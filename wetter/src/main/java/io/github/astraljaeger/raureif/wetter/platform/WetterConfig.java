package io.github.astraljaeger.raureif.wetter.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class WetterConfig {
    static final ModConfigSpec.BooleanValue GROWTH;
    static final ModConfigSpec.DoubleValue SLOWDOWN;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("growth");
        GROWTH = builder.comment(
                        "Crops grow more slowly, depending on the season.",
                        "Turn this off to get back the normal growth of the game, also in winter.")
                .define("enabled", true);
        SLOWDOWN = builder.comment(
                        "How many times as long crops take in summer. The season changes this further.",
                        "At 1, crops grow at normal speed in spring and summer, slower in fall, and not at all outdoors",
                        "in winter.")
                .defineInRange("slowdown", 3.0, 1.0, CropSpeeds.MAX_SPEED);
        builder.pop();
        SPEC = builder.build();
    }

    private WetterConfig() {}
}
