package io.github.astraljaeger.raureif.hitze.platform;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings of each player, stored in the config folder of the client. */
final class HitzeClientConfig {
    static final ModConfigSpec.BooleanValue HUD;
    static final ModConfigSpec.IntValue SCREEN_EDGE;
    static final ModConfigSpec.BooleanValue PROTECTION_TOOLTIP;
    static final ModConfigSpec.BooleanValue INVENTORY_RANGE;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("display");
        HUD = builder.comment("Shows how far you have cooled down or overheated, with an icon next to the season.")
                .define("hud", true);
        SCREEN_EDGE = builder.comment(
                        "Strength of the frost and the warm colour at the edge of the screen, in percent. 0 turns it off.")
                .defineInRange("screenEdge", 100, 0, 100);
        PROTECTION_TOOLTIP = builder.comment(
                        "Tooltips show the lining of armour, and how much an item protects from cold and heat.")
                .define("protectionTooltip", true);
        INVENTORY_RANGE = builder.comment("The inventory shows the coldest and the hottest that you can stand.")
                .define("inventoryRange", true);
        builder.pop();
        SPEC = builder.build();
    }

    private HitzeClientConfig() {}
}
