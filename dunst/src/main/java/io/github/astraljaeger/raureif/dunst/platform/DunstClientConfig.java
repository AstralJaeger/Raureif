package io.github.astraljaeger.raureif.dunst.platform;


import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings of each player, stored in the config folder of the client. */
final class DunstClientConfig {
    static final ModConfigSpec.IntValue HAZE;
    static final ModConfigSpec.BooleanValue HUD;
    static final ModConfigSpec.BooleanValue RAIN_WARNING;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("display");
        HAZE = builder.comment(
                        "How much smoke changes the view, in percent. With 0, you do not see it. It never hides anything closer than",
                        "64 blocks.")
                .defineInRange("haze", 100, 0, 100);
        HUD = builder.comment("Shows smog and acid rain with an icon next to the season.").define("hud", true);
        RAIN_WARNING = builder.comment("Shows above the hotbar that rain falls through smog, before it is acid.")
                .define("rainWarning", true);
        builder.pop();
        SPEC = builder.build();
    }

    private DunstClientConfig() {}
}
