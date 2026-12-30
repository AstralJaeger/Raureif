package io.github.astraljaeger.raureif.zeit.platform;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class ZeitConfig {
    static final ModConfigSpec.BooleanValue MOSS;
    static final ModConfigSpec.BooleanValue CRACKS;
    static final ModConfigSpec.DoubleValue SPEED;
    static final ModConfigSpec.DoubleValue AMOUNT;
    static final ModConfigSpec.IntValue MACHINES;
    static final ModConfigSpec.ConfigValue<List<? extends String>> ACID_RAIN;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("aging");
        MOSS = builder.comment("Some stones outside turn mossy where it is damp.").define("moss", true);
        CRACKS = builder.comment("Some bricks outside crack in frost and great heat.").define("cracks", true);
        SPEED = builder.comment("Times the usual speed. It does not change how many blocks age in the end.")
                .defineInRange("speed", 1.0, 0.01, 100.0);
        AMOUNT = builder.comment(
                        "Times the usual number of blocks that age in the end. With 1, that is about 7 percent of a wall. A larger",
                        "number adds blocks. A smaller one does not make any new again.")
                .defineInRange("amount", 1.0, 0.0, 4.0);
        MACHINES = builder.comment(
                        "Nothing ages within this many blocks of a machine or anything else of another mod with a block entity.")
                .defineInRange("machineDistance", 8, 1, 32);
        ACID_RAIN = builder.comment(
                        "Conditions of Kern in which moss stops growing and bricks crack three times as fast. The acid rain of Dunst",
                        "is one of them.")
                .defineListAllowEmpty(
                        "acidRain",
                        List.of("raureif_dunst:acid_rain"),
                        () -> "yourmod:condition",
                        id -> id instanceof String text && ResourceLocation.tryParse(text) != null);
        builder.pop();
        SPEC = builder.build();
    }

    private ZeitConfig() {}
}
