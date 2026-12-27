package io.github.astraljaeger.raureif.wetter.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class WetterConfig {
    static final ModConfigSpec.BooleanValue GROWTH;
    static final ModConfigSpec.DoubleValue SLOWDOWN;
    static final ModConfigSpec.BooleanValue BEES_REST;
    static final ModConfigSpec SPEC;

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
        SPEC = builder.build();
    }

    private WetterConfig() {}
}
