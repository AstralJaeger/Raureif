package io.github.astraljaeger.raureif.wege.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Common settings, not those of a server: they also count for the first land of a world, and are not sent to players. */
final class WegeConfig {
    static final ModConfigSpec.BooleanValue REMAINS;
    static final ModConfigSpec.BooleanValue SIGNS;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("remains");
        REMAINS = builder.comment(
                        "New land has remains of ancient roads: broken bridges and short pieces of path. Land that is already there never",
                        "changes. A datapack can change how many there are.")
                .define("enabled", true);
        builder.pop();
        builder.push("signs");
        SIGNS = builder.comment("Some of them have a sign that points to a village.").define("enabled", true);
        builder.pop();
        SPEC = builder.build();
    }

    private WegeConfig() {}
}
