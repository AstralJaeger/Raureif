package io.github.astraljaeger.raureif.hitze.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class HitzeConfig {
    static final ModConfigSpec.BooleanValue ENABLED;
    static final ModConfigSpec.DoubleValue RATE;
    static final ModConfigSpec.BooleanValue DAMAGE;
    static final ModConfigSpec.BooleanValue ANIMALS;
    static final ModConfigSpec.DoubleValue ANIMAL_SPEED;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("exposure");
        ENABLED = builder.comment("Players feel heat and cold. Turn this off to remove all effects on players at once.")
                .define("enabled", true);
        RATE = builder.comment("How many times as fast as usual players cool down and overheat. They recover as usual.")
                .defineInRange("rate", 1.0, 0.1, 10.0);
        DAMAGE = builder.comment(
                        "Heat and cold cost health during a heatwave or a blizzard. Without it, only the other effects",
                        "stay.")
                .define("damage", true);
        builder.pop();
        builder.push("animals");
        ANIMALS = builder.comment(
                        "Animals grow up and can breed again sooner where they are comfortable, which needs a roof. Heat and",
                        "cold never harm them. Does not depend on whether players feel heat and cold.")
                .translation(HitzeMod.ID + ".configuration.animals.enabled")
                .define("enabled", true);
        ANIMAL_SPEED = builder.comment(
                        "About how many times as fast as usual comfortable animals do so. With 1, nothing changes.")
                .defineInRange("speed", 1.5, 1.0, 4.0);
        builder.pop();
        SPEC = builder.build();
    }

    private HitzeConfig() {}
}
