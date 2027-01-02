package io.github.astraljaeger.raureif.strom.platform;

import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.Verdict;
import net.minecraft.world.inventory.ContainerData;

/** What the screen of a device shows, from the few numbers that the server sends. Each of them fits into 16 bits. */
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
        /** In thousandths of all that it can store. */
        STORED,
        /** In thousands of FE. */
        CAPACITY
    }

    /** Of {@link Value#STORED}. */
    static final int FULL = 1_000;

    static final Value[] VALUES = Value.values();

    private int get(Value value) {
        return data.get(value.ordinal());
    }

    int target() {
        return get(Value.TARGET);
    }

    Verdict verdict() {
        return Verdict.values()[get(Value.VERDICT)];
    }

    int drawn() {
        return get(Value.DRAWN);
    }

    int rated() {
        return get(Value.RATED);
    }

    int needed() {
        return get(Value.NEEDED);
    }

    float reached() {
        return get(Value.REACHED) / 10f;
    }

    float outdoors() {
        return get(Value.OUTDOORS) / 10f;
    }

    RoomState room() {
        return RoomState.values()[get(Value.ROOM)];
    }

    /** From 0 to 1. */
    float fullness() {
        return get(Value.STORED) / (float) FULL;
    }

    int capacity() {
        return get(Value.CAPACITY) * 1_000;
    }

    /** In FE, as exactly as the server says it. */
    int stored() {
        return get(Value.STORED) * get(Value.CAPACITY);
    }
}
