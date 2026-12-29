package io.github.astraljaeger.raureif.wasser.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings of each player, stored in the config folder of the client. */
final class WasserClientConfig {
    static final ModConfigSpec.BooleanValue HUD;
    static final ModConfigSpec.BooleanValue BUCKET_MESSAGES;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("display");
        HUD = builder.comment("Shows a drought with an icon next to the season.").define("hud", true);
        BUCKET_MESSAGES = builder.comment(
                        "Shows above the hotbar that the water here runs out, when you use an empty bucket.")
                .define("bucketMessages", true);
        builder.pop();
        SPEC = builder.build();
    }

    private WasserClientConfig() {}
}
