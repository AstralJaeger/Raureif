package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.kern.api.DeviceState;
import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.Thermostat;
import net.minecraft.world.inventory.ContainerData;

/** What the screen of a device shows, from the few numbers that the server sends. Each of them fits into 16 bits. */
record Reading(ContainerData data) {
    enum Value {
        JOB,
        STATE,
        /** Whole degrees. */
        TARGET,
        /** In tenths of a degree. */
        OUTDOORS,
        ROOM,
        /** What is left of the piece that burns, in thousandths. 0 if nothing burns. */
        FLAME
    }

    static final Value[] VALUES = Value.values();

    /** Of {@link Value#FLAME}. */
    static final int WHOLE_PIECE = 1_000;

    private int get(Value value) {
        return data.get(value.ordinal());
    }

    boolean heats() {
        return get(Value.JOB) == Thermostat.Job.HEAT.ordinal();
    }

    DeviceState state() {
        return DeviceState.values()[get(Value.STATE)];
    }

    int target() {
        return get(Value.TARGET);
    }

    float outdoors() {
        return get(Value.OUTDOORS) / 10f;
    }

    RoomState room() {
        return RoomState.values()[get(Value.ROOM)];
    }

    float flame() {
        return get(Value.FLAME) / (float) WHOLE_PIECE;
    }
}
