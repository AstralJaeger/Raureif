package io.github.astraljaeger.raureif.wasser.platform;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class WasserConfig {
    static final ModConfigSpec.BooleanValue LIMITED;
    static final ModConfigSpec.IntValue RESERVE;
    static final ModConfigSpec.DoubleValue REFILL;
    static final ModConfigSpec.DoubleValue RAIN_REFILL;
    static final ModConfigSpec.IntValue LARGE_FROM;
    static final ModConfigSpec.IntValue SMALLEST_POOL;
    static final ModConfigSpec.BooleanValue DROUGHT;
    static final ModConfigSpec.IntValue DRY_DAYS;
    static final ModConfigSpec.ConfigValue<List<? extends String>> HEAT;
    static final ModConfigSpec.BooleanValue DROUGHT_STOPS_SOURCES;
    static final ModConfigSpec.BooleanValue MESSAGES;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("water");
        LIMITED = builder.comment(
                        "Small water only renews as long as its chunk has water left. Rivers, oceans and large lakes are",
                        "endless. Turn this off to get back the normal water of the game everywhere. No water that is there",
                        "ever disappears because of this.")
                .define("limited", true);
        RESERVE = builder.comment(
                        "Sources that can form in a chunk before it needs rain or time. Dry biomes have a quarter of it, and",
                        "swamps and jungles have twice as much.")
                .defineInRange("reserve", 200, 1, 100_000);
        REFILL = builder.comment("Sources per chunk that come back in each minute without rain.")
                .defineInRange("refillPerMinute", 1.0, 0.0, 10_000.0);
        RAIN_REFILL = builder.comment("The same while it rains or snows. Never less than without rain.")
                .defineInRange("rainPerMinute", 10.0, 0.0, 10_000.0);
        LARGE_FROM = builder.comment("Water with this many connected sources is a large lake, which is endless.")
                .defineInRange("largeFrom", 512, 16, 4_096);
        SMALLEST_POOL = builder.comment(
                        "Pools with at most this many connected sources always renew, so that nobody can lose their last water.",
                        "With 4, a pool of 2x2 is as in the normal game. Made for skyblock worlds. With 0, there is no such",
                        "pool.")
                .defineInRange("smallestPool", 0, 0, 16);
        builder.pop();
        builder.push("drought");
        DROUGHT = builder.comment(
                        "In a drought, no water comes back. The next rain ends it, or else the end of the summer.")
                .translation(WasserMod.ID + ".configuration.drought.enabled")
                .define("enabled", true);
        DRY_DAYS = builder.comment("In summer, a drought starts once it has not rained for this many days.")
                .defineInRange("dryDays", 4, 1, 1_000);
        HEAT = builder.comment(
                        "Conditions of Kern that start a drought at once, such as the heatwave of Wetter.",
                        "/raureif climate shows those that are active.")
                .defineListAllowEmpty(
                        "heatConditions",
                        List.of("raureif_wetter:heatwave"),
                        () -> "yourmod:condition",
                        id -> id instanceof String text && ResourceLocation.tryParse(text) != null);
        DROUGHT_STOPS_SOURCES = builder.comment(
                        "In a drought, no new source forms in small water at all, even if its chunk has water left. Below",
                        "y = 40, water still renews from what its chunk has left. Smallest pools always renew.")
                .define("stopsNewSources", false);
        builder.pop();
        builder.push("messages");
        MESSAGES = builder.comment(
                        "Players who fill a bucket are told when a chunk runs out of water, once a minute at most.",
                        "Each player can also turn this off.")
                .translation(WasserMod.ID + ".configuration.messages.enabled")
                .define("enabled", true);
        builder.pop();
        SPEC = builder.build();
    }

    private WasserConfig() {}
}
