package io.github.astraljaeger.raureif.hitze.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** What a tooltip says about protection. Must not use client classes, so that it can be tested without a client. */
final class ProtectionTexts {
    private ProtectionTexts() {}

    /** How to use a lining, except where it has no effect. */
    static Component hint(ComfortPayload comfort) {
        String key = comfort.isOff() ? "no_effect" : HitzeConfig.hasLinings() ? "hint" : "switched_off";
        return Component.translatable("item.raureif_hitze.lining." + key).withStyle(ChatFormatting.GRAY);
    }

    /**
     * The name of the lining, whether the item needs energy, and what the item and its lining do together right now.
     *
     * @param counts whether heat and cold matter to the player now. Without that, no degrees are promised.
     */
    static List<Component> lines(ItemStack stack, boolean counts) {
        List<Component> lines = new ArrayList<>();
        ResourceLocation lining = stack.get(Linings.COMPONENT);
        if (lining != null) {
            var item = BuiltInRegistries.ITEM.get(lining);
            if (item != Items.AIR) {
                lines.add(item.getDescription().copy().withStyle(ChatFormatting.GRAY));
            }
        }
        if (counts) {
            Protection own = Protection.of(stack);
            if (Protection.entry(stack).needsEnergy()) {
                boolean isOut = Protection.isOutOfEnergy(stack);
                lines.add(Component.translatable("protection.raureif_hitze." + (isOut ? "no_energy" : "needs_energy"))
                        .withStyle(isOut ? ChatFormatting.RED : ChatFormatting.GRAY));
            }
            Protection added = Protection.ofLining(stack);
            add(lines, "cold", own.cold() + added.cold());
            add(lines, "heat", own.heat() + added.heat());
        }
        return lines;
    }

    private static void add(List<Component> lines, String key, float degrees) {
        if (degrees != 0) {
            String number = ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(degrees);
            lines.add(Component.translatable("protection.raureif_hitze." + key, degrees > 0 ? "+" + number : number)
                    .withStyle(degrees > 0 ? ChatFormatting.BLUE : ChatFormatting.RED));
        }
    }
}
