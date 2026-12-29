package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import net.minecraft.network.chat.Component;

/** Texts and numbers that the command and the client share. */
final class WarmthTexts {
    private WarmthTexts() {}

    /** @param value not 0 */
    static Component exposure(int value, int trend) {
        String direction = trend > 0 ? ".rising" : trend < 0 ? ".falling" : "";
        return Component.translatable("exposure.raureif_hitze." + name(value) + direction, Math.abs(value));
    }

    // Whole degrees that are not better than the real ones.

    static int coldest(ComfortRange range) {
        return (int) Math.ceil(range.coldest());
    }

    static int hottest(ComfortRange range) {
        return (int) Math.floor(range.hottest());
    }

    static String name(int value) {
        return value > 0 ? "heat" : "cold";
    }
}
