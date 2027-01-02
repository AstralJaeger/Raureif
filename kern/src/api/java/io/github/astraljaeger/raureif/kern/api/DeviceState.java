package io.github.astraljaeger.raureif.kern.api;

import org.jetbrains.annotations.ApiStatus;

/** What a {@link ClimateDevice} does right now. */
@ApiStatus.Experimental
public enum DeviceState {
    /** Switched off, for example by redstone, or because Raureif itself is. */
    OFF,
    /** Not enough fuel or energy. */
    EMPTY,
    /** The thermostat says that nobody needs it now. */
    IDLE,
    RUNNING;

    static DeviceState next(DeviceState before, Thermostat thermostat, float outdoors, boolean on, boolean hasSupply) {
        if (!on) {
            return OFF;
        }
        if (!hasSupply) {
            return EMPTY;
        }
        return thermostat.wantsToRun(outdoors, before == RUNNING) ? RUNNING : IDLE;
    }

    /**
     * Whether a device helps its surroundings. In mild weather, an idle one does too. So crops below greenhouse glass grow well all
     * year, and it only costs something when it is cold. But nobody gets heat for nothing with a low target.
     */
    boolean doesItsJob(Thermostat.Job job, float outdoors) {
        return this == RUNNING || this == IDLE && job.isMild(outdoors);
    }
}
