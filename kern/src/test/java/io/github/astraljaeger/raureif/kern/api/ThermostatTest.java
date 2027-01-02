package io.github.astraljaeger.raureif.kern.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.astraljaeger.raureif.kern.api.Thermostat.Job;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ThermostatTest {
    @ParameterizedTest
    @CsvSource({
        // outdoors, runs if it was idle, runs if it was running
        "HEAT, -30, true, true",
        "HEAT, 9.4, true, true",
        "HEAT, 9.6, false, true",
        "HEAT, 10.4, false, true",
        "HEAT, 10.6, false, false",
        "HEAT, 48, false, false",
        "COOL, 48, true, true",
        "COOL, 30.6, true, true",
        "COOL, 30.4, false, true",
        "COOL, 29.6, false, true",
        "COOL, 29.4, false, false",
        "COOL, -30, false, false",
    })
    void runsWhenItIsNeeded(Job job, float outdoors, boolean starts, boolean goesOn) {
        Thermostat thermostat = Thermostat.usual(job);
        assertEquals(starts, thermostat.wantsToRun(outdoors, false), "starts");
        assertEquals(goesOn, thermostat.wantsToRun(outdoors, true), "goes on");
    }

    /** A temperature that goes up and down by less than a degree must not switch it each time. */
    @Test
    void smallChangesDoNotSwitchIt() {
        for (Job job : Job.values()) {
            Thermostat thermostat = Thermostat.usual(job);
            for (boolean running : new boolean[] {true, false}) {
                for (float change = -0.45f; change < 0.5f; change += 0.05f) {
                    assertEquals(running, thermostat.wantsToRun(thermostat.target() + change, running), job + ", " + change);
                }
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"12.5, 12.5", "-5, 0", "41, 40", "Infinity, 40", "-Infinity, 0", "NaN, 10"})
    void anyTargetCanBeSent(float sent, float expected) {
        assertEquals(expected, Thermostat.usual(Job.HEAT).withTarget(sent).target());
    }

    /** A target in between goes on to the next one, and at the end it stays. */
    @ParameterizedTest
    @CsvSource({
        "HEAT, 10, 15, 5", "HEAT, 15, 15, 10", "HEAT, 0, 5, 0", "HEAT, 11, 15, 10", "HEAT, 40, 40, 15",
        "COOL, 30, 35, 25", "COOL, 40, 40, 35", "COOL, 25, 30, 25", "COOL, 3, 25, 3"
    })
    void buttonsGoUpAndDown(Job job, float target, float higher, float lower) {
        Thermostat thermostat = Thermostat.usual(job).withTarget(target);
        assertEquals(higher, thermostat.stepped(1).target());
        assertEquals(lower, thermostat.stepped(-1).target());
    }

    @ParameterizedTest
    @CsvSource({"HEAT, 0, 1", "HEAT, 4.9, 1", "HEAT, 5, 2", "HEAT, 10, 3", "HEAT, 15, 4", "HEAT, 40, 4", "COOL, 0, 1", "COOL, 30, 2", "COOL, 40, 4"})
    void everyTargetHasALook(Job job, float target, int step) {
        assertEquals(step, Thermostat.usual(job).withTarget(target).step());
    }

    @Test
    void anotherJobHasItsOwnTarget() {
        Thermostat heats = Thermostat.usual(Job.HEAT).withTarget(18);
        assertEquals(18, heats.withJob(Job.HEAT).target());
        assertEquals(30, heats.withJob(Job.COOL).target());
        assertEquals(Job.COOL, heats.withJob(Job.COOL).job());
    }
}
