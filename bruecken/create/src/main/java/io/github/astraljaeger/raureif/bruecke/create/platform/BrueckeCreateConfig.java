package io.github.astraljaeger.raureif.bruecke.create.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, one switch for each part. */
final class BrueckeCreateConfig {
    static final ModConfigSpec.BooleanValue SHELTER;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("contraptions");
        SHELTER = builder.comment(
                        "On trains and other contraptions, their own roofs and heat sources count for players and animals. A change",
                        "counts at once.")
                .define("shelter", true);
        builder.pop();
        SPEC = builder.build();
    }

    private BrueckeCreateConfig() {}
}
