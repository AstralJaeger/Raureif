package io.github.astraljaeger.raureif.strom.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.Verdict;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerData;

/** What the screen of a device says, from the few numbers that the server sends. Each of them fits into 16 bits. */
record Reading(ContainerData data) {
    enum Value {
        VERDICT,
        /** Whole degrees. */
        TARGET,
        /** These three in FE per tick. */
        DRAWN,
        RATED,
        NEEDED,
        /** These two in tenths of a degree. */
        REACHED,
        OUTDOORS,
        ROOM,
        /** Percent. */
        STORED
    }

    static final Value[] VALUES = Value.values();

    private int get(Value value) {
        return data.get(value.ordinal());
    }

    Component target() {
        return Component.translatable("screen.raureif_strom.target", get(Value.TARGET));
    }

    Verdict verdict() {
        return Verdict.values()[get(Value.VERDICT)];
    }

    /** From the most important one on. */
    List<Component> lines() {
        return List.of(
                Component.translatable(
                        "screen.raureif_strom.verdict." + name(verdict()), get(Value.NEEDED), get(Value.RATED)),
                Component.translatable("screen.raureif_strom.draw", get(Value.DRAWN), get(Value.RATED)),
                Component.translatable(
                        "screen.raureif_strom.temperature", degrees(Value.REACHED), degrees(Value.OUTDOORS)),
                Component.translatable(
                        "screen.raureif_strom.room." + name(RoomState.values()[get(Value.ROOM)]), ClimateDevice.UNCOVERED),
                Component.translatable("screen.raureif_strom.stored", get(Value.STORED)));
    }

    private Component degrees(Value value) {
        return LocalNumbers.exactly(get(value) / 10.0, 1);
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
