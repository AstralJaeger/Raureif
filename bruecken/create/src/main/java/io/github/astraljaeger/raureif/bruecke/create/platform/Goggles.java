package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.simibubi.create.foundation.item.TooltipHelper;
import io.github.astraljaeger.raureif.bruecke.create.domain.Work;
import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.Verdict;
import java.util.List;
import java.util.Locale;
import net.createmod.catnip.lang.FontHelper.Palette;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** What somebody with goggles reads on a machine, below its stress. */
final class Goggles {
    private static final String KEY = "goggles.raureif_bruecke_create.";

    /** As far as Create moves its own lines, so that they do not touch the icon. */
    private static final String INDENT = "    ";

    private Goggles() {}

    /** Only on the client, because it asks for the language. */
    static void show(List<Component> tooltip, Machine machine, Reading reading, boolean overstressed) {
        for (Component line : numbers(machine, reading)) {
            tooltip.add(Component.literal(INDENT).append(line));
        }
        Palette colours = isFine(reading.verdict()) ? Palette.GRAY_AND_WHITE : Palette.GRAY_AND_GOLD;
        for (Component line : TooltipHelper.cutTextComponent(verdict(reading, overstressed), colours.highlight(), colours.highlight())) {
            tooltip.add(Component.literal(INDENT).append(line));
        }
    }

    private static boolean isFine(Verdict verdict) {
        return switch (verdict) {
            case ENOUGH, OTHERS, NOT_NEEDED, MEASURING, OFF -> true;
            default -> false;
        };
    }

    static List<Component> numbers(Machine machine, Reading reading) {
        if (reading.room() == RoomState.UNKNOWN) {
            return List.of();
        }
        return List.of(
                line("room", degrees(reading.reached())),
                line("outside", degrees(reading.outdoors())),
                line(name(machine.job), kilowatts(reading.heat()), kilowatts(reading.possible())),
                Component.translatable(KEY + "room." + name(reading.room()), ClimateDevice.UNCOVERED)
                        .withStyle(reading.room() == RoomState.CLOSED ? ChatFormatting.GRAY : ChatFormatting.GOLD));
    }

    /** @param overstressed then the shaft stands still, although there is one */
    static Component verdict(Reading reading, boolean overstressed) {
        if (overstressed && reading.verdict() == Verdict.NO_POWER) {
            return Component.translatable(KEY + "overstressed");
        }
        return switch (reading.verdict()) {
            case TOO_LITTLE_POWER -> text(reading.verdict(), reading.speed());
            case TOO_WEAK, TOO_OPEN -> text(reading.verdict(), reading.stress(), Work.FASTEST);
            default -> text(reading.verdict());
        };
    }

    private static Component text(Verdict verdict, Object... arguments) {
        return Component.translatable(KEY + "verdict." + name(verdict), arguments);
    }

    private static Component line(String key, MutableComponent... values) {
        for (MutableComponent value : values) {
            value.withStyle(ChatFormatting.AQUA);
        }
        return Component.translatable(KEY + key, (Object[]) values).withStyle(ChatFormatting.GRAY);
    }

    private static MutableComponent degrees(int tenths) {
        return LocalNumbers.exactly(tenths / 10.0, 1);
    }

    private static MutableComponent kilowatts(int watts) {
        return LocalNumbers.exactly(watts / 1_000.0, 1);
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
