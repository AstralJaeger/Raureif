package io.github.astraljaeger.raureif.wetter.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings of each player, stored in the config folder of the client. */
final class WetterClientConfig {
    static final ModConfigSpec.BooleanValue HUD;
    static final ModConfigSpec.BooleanValue SOUND;
    static final ModConfigSpec.BooleanValue SKY;
    static final ModConfigSpec.IntValue BLIZZARD_FOG;
    static final ModConfigSpec.BooleanValue HOARFROST;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("How weather events are announced and shown.").push("warnings");
        HUD = builder.comment(
                        "Shows the event with its icon and the time left, and once above the hotbar. The narrator reads it.")
                .define("hud", true);
        SOUND = builder.comment("Plays a sound once per event.").define("sound", true);
        SKY = builder.comment("Changes the colour of the sky and the fog.").define("sky", true);
        builder.pop();
        builder.push("blizzard");
        BLIZZARD_FOG = builder.comment(
                        "How thick the fog of a blizzard is, in percent. With 100, players see 32 blocks far. 0 turns it off.")
                .defineInRange("fog", 100, 0, 100);
        builder.pop();
        builder.push("hoarfrost");
        HOARFROST = builder.comment(
                        "Shows hoarfrost on leaves where it is cold. If it was off when the game started, turning it on needs a restart, or",
                        "F3 and T together.")
                .translation(WetterMod.ID + ".configuration.hoarfrost.enabled")
                .define("enabled", true);
        builder.pop();
        SPEC = builder.build();
    }

    private WetterClientConfig() {}
}
