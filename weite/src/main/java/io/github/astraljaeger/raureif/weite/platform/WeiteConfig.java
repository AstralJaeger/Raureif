package io.github.astraljaeger.raureif.weite.platform;

import io.github.astraljaeger.raureif.weite.domain.Factors;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

/**
 * Common settings, not those of a server: they can be changed in the main menu before the first world exists, and a server does
 * not send them to players, who may not have this mod.
 */
final class WeiteConfig {
    enum Limit implements TranslatableEnum {
        LARGER_WORLDS,
        ALWAYS,
        NEVER;

        @Override
        public Component getTranslatedName() {
            return Component.translatable(WeiteMod.ID + ".configuration.limit." + name().toLowerCase(Locale.ROOT));
        }
    }

    static final ModConfigSpec.DoubleValue CLIMATE;
    static final ModConfigSpec.DoubleValue MOUNTAINS;
    static final ModConfigSpec.DoubleValue CONTINENTS;
    static final ModConfigSpec.ConfigValue<List<? extends String>> DIMENSIONS;
    static final ModConfigSpec.BooleanValue MILD_START;
    static final ModConfigSpec.EnumValue<Limit> LIMIT;
    static final ModConfigSpec.IntValue MAX_SECONDS;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment(
                        "Only for new worlds. A world keeps the size that it was created with. /raureif biomes shows it.")
                .push("size");
        CLIMATE = builder.comment(
                        "How many times as long and wide as usual climate zones are, so how far it is from forests to deserts or snow.",
                        "1 is the usual size.")
                .defineInRange("climate", 3.0, Factors.LEAST, Factors.MOST);
        MOUNTAINS = builder.comment("The same for areas with mountains and for plains. Single mountains keep their height.")
                .defineInRange("mountains", 2.0, Factors.LEAST, Factors.MOST);
        CONTINENTS = builder.comment("The same for continents and oceans. The larger, the longer it takes to cross an ocean.")
                .defineInRange("continents", 2.0, Factors.LEAST, Factors.MOST);
        DIMENSIONS = builder.comment("Dimensions in which this is so. All others are as usual.")
                .defineListAllowEmpty(
                        "dimensions",
                        List.of("minecraft:overworld"),
                        () -> "yourmod:dimension",
                        id -> id instanceof String text && ResourceLocation.tryParse(text) != null);
        builder.pop();
        builder.push("start");
        MILD_START = builder.comment(
                        "If a new world that is larger than usual would begin in the sea, on a small island, or with too little mild land",
                        "within 500 blocks, players begin at the nearest place on mild land. A start that another mod or a pack has chosen stays.")
                .define("mild", true);
        builder.pop();
        builder.push("search");
        LIMIT = builder.comment(
                        "Where the game gives up a search for a structure or biome that takes too long: for the maps of villagers, for",
                        "treasure maps and for /locate. In larger worlds, a search can otherwise stop a server for minutes.")
                .defineEnum("limit", Limit.LARGER_WORLDS);
        MAX_SECONDS = builder.comment(
                        "After how many seconds. Searches soon after each other share this time, and take twice as long together at",
                        "most. By default, a server stops itself if it hangs for 60 seconds.")
                .defineInRange("maxSeconds", 20, 1, 600);
        builder.pop();
        SPEC = builder.build();
    }

    private WeiteConfig() {}

    static Factors factors() {
        return new Factors(number(CLIMATE), number(MOUNTAINS), number(CONTINENTS));
    }

    /** NeoForge lets {@code nan} through, and then no world would open. */
    private static double number(ModConfigSpec.DoubleValue setting) {
        double value = setting.getAsDouble();
        return Double.isNaN(value) ? setting.getDefault() : value;
    }

    static List<ResourceKey<Level>> dimensions() {
        return DIMENSIONS.get().stream()
                .map(id -> ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(id)))
                .distinct()
                .toList();
    }
}
