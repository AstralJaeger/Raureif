package io.github.astraljaeger.raureif.kern.platform;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

/** Settings of each player, stored in the config folder of the client. */
final class KernClientConfig {
    static final ModConfigSpec.BooleanValue SHOW_SEASON;
    static final ModConfigSpec.EnumValue<HudPosition> POSITION;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("hud");
        SHOW_SEASON = builder.comment("Shows the season and day on the screen.").define("showSeason", true);
        POSITION = builder.comment("Where the season and day are shown.").defineEnum("position", HudPosition.TOP_LEFT);
        builder.pop();
        SPEC = builder.build();
    }

    private KernClientConfig() {}

    /** Not at the bottom right, because subtitles and the saving indicator are there. */
    enum HudPosition implements TranslatableEnum {
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_LEFT;

        @Override
        public Component getTranslatedName() {
            return Component.translatable(
                    KernMod.ID + ".configuration.position." + name().toLowerCase(Locale.ROOT));
        }
    }
}
