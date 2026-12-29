package io.github.astraljaeger.raureif.hitze.platform;

import net.minecraft.network.chat.Component;

/** Texts that the command and the HUD share. */
final class WarmthTexts {
    private WarmthTexts() {}

    /** @param value not 0 */
    static Component exposure(int value, int trend) {
        String direction = trend > 0 ? ".rising" : trend < 0 ? ".falling" : "";
        return Component.translatable("exposure.raureif_hitze." + name(value) + direction, Math.abs(value));
    }

    static String name(int value) {
        return value > 0 ? "heat" : "cold";
    }
}
