package io.github.astraljaeger.raureif.dunst.platform;


import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class DunstConfig {
    static final ModConfigSpec.BooleanValue SMOKE;
    static final ModConfigSpec.DoubleValue AMOUNT;
    static final ModConfigSpec.DoubleValue SPREAD;
    static final ModConfigSpec.ConfigValue<List<? extends String>> IGNORED_MODS;
    static final ModConfigSpec.IntValue HAZE_FROM;
    static final ModConfigSpec.IntValue SMOG_FROM;
    static final ModConfigSpec.IntValue HEAVY_FROM;
    static final ModConfigSpec.DoubleValue DRY;
    static final ModConfigSpec.DoubleValue COLD;
    static final ModConfigSpec.DoubleValue RAIN;
    static final ModConfigSpec.DoubleValue SNOW;
    static final ModConfigSpec.DoubleValue FOREST;
    static final ModConfigSpec.BooleanValue ACID_RAIN;
    static final ModConfigSpec.DoubleValue GROWTH_IN_SMOG;
    static final ModConfigSpec.DoubleValue GROWTH_IN_HEAVY;
    static final ModConfigSpec.BooleanValue FROST;
    static final ModConfigSpec.ConfigValue<List<? extends String>> FROSTS;
    static final ModConfigSpec.BooleanValue MESSAGES;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("smoke");
        SMOKE = builder.comment(
                        "Burning fuel gives off smoke, which spreads and slowly clears. Turn this off to have no smoke, no haze and",
                        "no acid rain. What is in the air then waits until it is on again.")
                .translation(DunstMod.ID + ".configuration.smoke.enabled")
                .define("enabled", true);
        AMOUNT = builder.comment("Times the usual smoke that everything gives off.")
                .defineInRange("amount", 1.0, 0.0, 100.0);
        SPREAD = builder.comment(
                        "Percent of the difference that moves to a neighbour chunk with cleaner air in each minute.")
                .defineInRange("spreadPercent", 10.0, 0.0, 20.0);
        IGNORED_MODS = builder.comment(
                        "IDs of mods whose machines give off no smoke, such as create or powah. A change counts at once.")
                .defineListAllowEmpty("ignoredMods", List.of(), () -> "yourmod", id -> id instanceof String text && text.matches("[a-z][a-z0-9_]{1,63}"));
        HAZE_FROM = builder.comment("Smoke in a chunk from which on there is haze. A furnace gives off 1 per minute.")
                .defineInRange("hazeFrom", 40, 1, 2_000);
        SMOG_FROM = builder.comment("The same for smog, in which rain is acid. Never less than for haze.")
                .defineInRange("smogFrom", 120, 1, 2_000);
        HEAVY_FROM = builder.comment("The same for heavy smog. Never less than for smog.")
                .defineInRange("heavySmogFrom", 360, 1, 2_000);
        builder.pop();
        builder.push("clearing");
        DRY = builder.comment("Percent of the smoke that is gone after each minute without rain.")
                .defineInRange("dryPercent", 1.0, 0.1, 100.0);
        COLD = builder.comment("The same where it is 5 degrees Celsius or colder by day.")
                .defineInRange("coldPercent", 0.5, 0.1, 100.0);
        RAIN = builder.comment("The same in rain.").defineInRange("rainPercent", 8.0, 0.1, 100.0);
        SNOW = builder.comment("The same in snowfall.").defineInRange("snowPercent", 4.0, 0.1, 100.0);
        FOREST = builder.comment("Times as fast below a closed forest. With fewer trees, it is less.")
                .defineInRange("forestFactor", 3.0, 1.0, 10.0);
        builder.pop();
        builder.push("acidRain");
        ACID_RAIN = builder.comment(
                        "Rain through smog is acid and slows down crops below the open sky. It harms nothing else.")
                .translation(DunstMod.ID + ".configuration.acidRain.enabled")
                .define("enabled", true);
        GROWTH_IN_SMOG = builder.comment("Times the usual growth in acid rain. 0 stops it, 1 changes nothing.")
                .defineInRange("growthInSmog", 0.5, 0.0, 1.0);
        GROWTH_IN_HEAVY = builder.comment("The same in heavy smog.").defineInRange("growthInHeavySmog", 0.25, 0.0, 1.0);
        builder.pop();
        builder.push("frost");
        FROST = builder.comment(
                        "Smoke keeps out a frost. Farmers used to protect their fields with smoky fires. Haze takes away half of the",
                        "cold, and smog all of it. It is never warmer than without the frost.")
                .define("smokeProtects", true);
        FROSTS = builder.comment(
                        "Conditions of Kern that are such a frost. /raureif climate shows those that are active.")
                .defineListAllowEmpty(
                        "conditions",
                        List.of("raureif_wetter:late_frost", "raureif_wetter:early_frost"),
                        () -> "yourmod:condition",
                        id -> id instanceof String text && ResourceLocation.tryParse(text) != null);
        builder.pop();
        builder.push("messages");
        MESSAGES = builder.comment(
                        "Players are told when rain begins to fall through smog, once per rain. Each player can also turn this off.")
                .translation(DunstMod.ID + ".configuration.messages.enabled")
                .define("enabled", true);
        builder.pop();
        SPEC = builder.build();
    }

    private DunstConfig() {}
}
