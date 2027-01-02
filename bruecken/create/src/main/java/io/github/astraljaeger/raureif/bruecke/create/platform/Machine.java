package io.github.astraljaeger.raureif.bruecke.create.platform;

import io.github.astraljaeger.raureif.bruecke.create.domain.Work;
import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.Thermostat;

/** What the two machines differ in. Each one always takes its whole stress, and the faster it turns, the more it does. */
enum Machine {
    /** All work becomes heat, and it takes twice as much as a press. */
    FRICTION_HEATER(Thermostat.Job.HEAT, 16, 1, 0, 30, 10),
    /** It only moves the heat, so it does three times as much with its work as it costs. Animals like it up to 25 degrees. */
    MECHANICAL_COOLER(Thermostat.Job.COOL, 4, 3, 15, 40, 25);

    final Thermostat.Job job;

    /** SU for each RPM. */
    final int impact;

    /** Watts of heat that it moves for each watt of work. */
    final int factor;

    /** Degrees in the room that a player can choose. */
    final int lowest;

    final int highest;
    final int usual;

    Machine(Thermostat.Job job, int impact, int factor, int lowest, int highest, int usual) {
        this.job = job;
        this.impact = impact;
        this.factor = factor;
        this.lowest = lowest;
        this.highest = highest;
        this.usual = usual;
    }

    /** It reaches as far as the devices of Strom. */
    ClimateDevice device() {
        return ClimateDevice.powered(job, 12, 8, 1, Work.watts(impact, Work.FASTEST), factor);
    }
}
