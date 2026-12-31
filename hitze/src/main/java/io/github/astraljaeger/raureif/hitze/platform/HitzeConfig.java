package io.github.astraljaeger.raureif.hitze.platform;

import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

/** Server settings, stored in the config folder. A copy in a world's serverconfig folder overrides them there. */
final class HitzeConfig {
    static final ModConfigSpec.EnumValue<Mode> MODE;
    static final ModConfigSpec.DoubleValue RATE;
    static final ModConfigSpec.BooleanValue DAMAGE;
    static final ModConfigSpec.ConfigValue<List<? extends String>> IGNORED_MODS;
    static final ModConfigSpec.BooleanValue LININGS;
    static final ModConfigSpec.BooleanValue ANIMALS;
    static final ModConfigSpec.DoubleValue ANIMAL_SPEED;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("exposure");
        MODE = builder.comment(
                        "Whether players feel heat and cold. A change counts at once.",
                        "AUTO: they do, except next to another mod with a body temperature, such as Cold Sweat or Tough As Nails.",
                        "ON: always, also next to such a mod. Both can then harm players for the same reason.",
                        "OFF: never.")
                .defineEnum("mode", Mode.AUTO);
        RATE = builder.comment("How many times as fast as usual players cool down and overheat. They recover as usual.")
                .defineInRange("rate", 1.0, 0.1, 10.0);
        DAMAGE = builder.comment(
                        "Heat and cold cost health during a heatwave or a blizzard. Without it, only the other effects",
                        "stay.")
                .define("damage", true);
        IGNORED_MODS = builder.comment(
                        "IDs of mods whose armour has no protection of its own, such as mekanism. Linings in it still count. A",
                        "change counts at once.")
                .defineListAllowEmpty("ignoredMods", List.of(), () -> "yourmod", id -> id instanceof String text && text.matches("[a-z][a-z0-9_]{1,63}"));
        builder.pop();
        builder.push("linings");
        LININGS = builder.comment(
                        "Linings in armour protect from cold and heat. If this is off, they stay in the armour without an effect,",
                        "and nobody can put in new ones. A change counts at once.")
                .translation(HitzeMod.ID + ".configuration.linings.enabled")
                .define("enabled", true);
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

    /** The setting is that of the server, also on a client. In the main menu there is none. */
    static boolean hasLinings() {
        return !SPEC.isLoaded() || LININGS.getAsBoolean();
    }

    /** Whether players feel heat and cold. */
    enum Mode implements TranslatableEnum {
        /** Unless one of the {@link OtherTemperatureMods} is installed. */
        AUTO,
        ON,
        OFF;

        @Override
        public Component getTranslatedName() {
            return Component.translatable(HitzeMod.ID + ".configuration.mode." + name().toLowerCase(Locale.ROOT));
        }
    }
}
