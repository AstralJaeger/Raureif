package io.github.astraljaeger.raureif.bruecke.coldsweat.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, one switch for each part. */
final class BrueckeColdSweatConfig {
    static final ModConfigSpec.BooleanValue TEMPERATURE;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("cold_sweat");
        TEMPERATURE = builder.comment(
                        "Cold Sweat takes the temperature of biomes, seasons, nights and weather from Raureif. If this is off, it",
                        "uses its own again. A change counts within seconds for players.")
                .define("temperature", true);
        builder.pop();
        SPEC = builder.build();
    }

    private BrueckeColdSweatConfig() {}
}
