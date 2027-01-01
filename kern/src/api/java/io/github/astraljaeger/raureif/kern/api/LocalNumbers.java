package io.github.astraljaeger.raureif.kern.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Numbers for messages from the server, such as 1.5 in English and 1,5 in German. The server does not have to know the language
 * of a player, because the decimal sign is a translated text too.
 */
@ApiStatus.Experimental
public final class LocalNumbers {
    private static final String KEY = "number.raureif_kern.decimal";

    private LocalNumbers() {}

    /**
     * Always with this many decimal places. Never shows a negative zero. What another mod adds to a temperature can be no number
     * at all, and then this says so.
     */
    public static MutableComponent exactly(double value, int decimals) {
        return Double.isFinite(value)
                ? text(BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP))
                : Component.literal(Double.toString(value));
    }

    /** Without zeros at the end that say nothing. Never shows a negative zero. */
    public static MutableComponent atMost(double value, int decimals) {
        BigDecimal rounded = BigDecimal.valueOf(value)
                .setScale(decimals, RoundingMode.HALF_UP)
                .stripTrailingZeros();
        return text(rounded.scale() < 0 ? rounded.setScale(0) : rounded);
    }

    private static MutableComponent text(BigDecimal number) {
        String[] parts = number.toPlainString().split("\\.");
        return parts.length == 1
                ? Component.literal(parts[0])
                : Component.translatableWithFallback(KEY, "%s.%s", parts[0], parts[1]);
    }
}
