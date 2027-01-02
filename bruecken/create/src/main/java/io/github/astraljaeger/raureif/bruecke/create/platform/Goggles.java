package io.github.astraljaeger.raureif.bruecke.create.platform;

import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.Verdict;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** What somebody with goggles reads on a machine, below its stress. Nothing that one can see without them. */
final class Goggles {
    private static final String KEY = "goggles.raureif_bruecke_create.";

    /** As far as Create moves its own lines, so that they do not touch the icon. */
    private static final String INDENT = "    ";

    private Goggles() {}

    static void show(List<Component> tooltip, Machine machine, Reading reading) {
        for (Component line : lines(machine, reading)) {
            tooltip.add(Component.literal(INDENT).append(line));
        }
    }

    static List<Component> lines(Machine machine, Reading reading) {
        if (reading.room() == RoomState.UNKNOWN) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>(List.of(
                line("room", reading.reached() / 10.0),
                line("outside", reading.outdoors() / 10.0),
                line(name(machine.job), reading.heat() / 1_000.0)));
        Component problem = problem(reading);
        if (problem != null) {
            lines.add(problem.copy().withStyle(ChatFormatting.GOLD));
        }
        return lines;
    }

    /** The one that somebody should solve first, or null. */
    @Nullable
    private static Component problem(Reading reading) {
        if (reading.verdict() == Verdict.DISABLED) {
            return text("disabled");
        }
        if (reading.room() != RoomState.CLOSED) {
            return text(name(reading.room()));
        }
        return switch (reading.verdict()) {
            case NO_POWER, TOO_LITTLE_POWER -> reading.speed() > 0 ? text("speed", reading.speed()) : null;
            case TOO_WEAK -> text("too_weak");
            default -> null;
        };
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(KEY + key, arguments);
    }

    private static Component line(String key, double value) {
        return Component.translatable(KEY + key, LocalNumbers.exactly(value, 1).withStyle(ChatFormatting.AQUA))
                .withStyle(ChatFormatting.GRAY);
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
