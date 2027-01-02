package io.github.astraljaeger.raureif.kern.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.astraljaeger.raureif.kern.api.Thermostat.Job;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DeviceStateTest {
    /** Nobody gets heat where it is cold, or cold where it is hot, for nothing. */
    @ParameterizedTest
    @CsvSource({
        // job, target, outdoors, on, has something to run on | state, helps
        "HEAT, 10, -10, true, true, RUNNING, true",
        "HEAT, 10, 24, true, true, IDLE, true",
        "HEAT, 0, 5, true, true, IDLE, false",
        "HEAT, 10, 9.6, true, true, IDLE, true", // it has not started yet, and nothing may stop for that
        "COOL, 30, 30.4, true, true, IDLE, true",
        "HEAT, 0, 10, true, true, IDLE, true",
        "HEAT, 10, -10, true, false, EMPTY, false",
        "HEAT, 10, 24, true, false, EMPTY, false",
        "HEAT, 10, -10, false, true, OFF, false",
        "HEAT, 10, 24, false, false, OFF, false",
        "COOL, 30, 48, true, true, RUNNING, true",
        "COOL, 30, 24, true, true, IDLE, true",
        "COOL, 30, -10, true, true, IDLE, true",
        "COOL, 40, 35, true, true, IDLE, false",
        "COOL, 30, 48, true, false, EMPTY, false",
    })
    void onlyARunningDeviceHelpsInBadWeather(
            Job job, float target, float outdoors, boolean on, boolean hasSupply, DeviceState expected, boolean helps) {
        Thermostat thermostat = Thermostat.usual(job).withTarget(target);
        DeviceState state = DeviceState.next(DeviceState.IDLE, thermostat, outdoors, on, hasSupply);
        assertEquals(expected, state);
        assertEquals(helps, state.doesItsJob(job, outdoors));
    }
}
