package io.github.astraljaeger.raureif.kern.api;

import org.jetbrains.annotations.ApiStatus;

/**
 * When a device runs. It never changes: each setting gives a new one. It goes by the temperature outdoors by day, as crops do. So a
 * device does not go on and off every night, and it does not measure its own heat.
 */
@ApiStatus.Experimental
public final class Thermostat {
    /** What a device is there for. */
    public enum Job {
        /** Runs while it is colder than the target. */
        HEAT(new float[] {0, 5, 10, 15}, 10),
        /** Runs while it is hotter than the target. */
        COOL(new float[] {25, 30, 35, 40}, 30);

        private final float[] steps;
        private final float usual;

        Job(float[] steps, float usual) {
            this.steps = steps;
            this.usual = usual;
        }

        boolean isMissing(float outdoors, float target) {
            return this == HEAT ? outdoors < target : outdoors > target;
        }

        /** Whether it is so mild that nobody needs this job: no crop, no animal and no player. At the limit, it is as for the slack. */
        boolean isMild(float outdoors) {
            return !isMissing(outdoors, this == HEAT ? usual - SLACK : usual + SLACK);
        }
    }

    /** How many settings a player can choose from with {@link #stepped}. */
    public static final int STEPS = 4;

    private static final float LOWEST = 0;
    private static final float HIGHEST = 40;

    /** Degrees around the target in which a device goes on as before. */
    private static final float SLACK = 0.5f;

    private final Job job;
    private final float target;

    private Thermostat(Job job, float target) {
        this.job = job;
        this.target = Math.clamp(target, LOWEST, HIGHEST);
    }

    /** As in a new device: it runs as long as crops, animals or players could need it. */
    public static Thermostat usual(Job job) {
        return new Thermostat(job, job.usual);
    }

    public Job job() {
        return job;
    }

    /** Degrees Celsius, from 0 to 40: outdoors by day, or in the room for {@link ClimateDevice#powered}. */
    public float target() {
        return target;
    }

    /** For a computer or a screen. Takes the closest target that is possible. Something that is no number changes nothing. */
    public Thermostat withTarget(float target) {
        return Float.isNaN(target) ? this : new Thermostat(job, target);
    }

    /** For devices that can do both. The target of one job makes no sense for the other, so it is the usual one again. */
    public Thermostat withJob(Job job) {
        return job == this.job ? this : usual(job);
    }

    /**
     * For a button. There are 0, 5, 10 and 15 °C for heat, and 25, 30, 35 and 40 °C for cooling.
     *
     * @param direction to the next higher one if positive, or to the next lower one. At the end, it stays as it is
     */
    public Thermostat stepped(int direction) {
        for (int i = 0; i < STEPS; i++) {
            float step = job.steps[direction > 0 ? i : STEPS - 1 - i];
            if (direction > 0 ? step > target : step < target) {
                return new Thermostat(job, step);
            }
        }
        return this;
    }

    /** Which of these settings it has, from 1 to {@value #STEPS}, for what a block looks like. In between, it is the lower one. */
    public int step() {
        int step = 1;
        while (step < STEPS && job.steps[step] <= target) {
            step++;
        }
        return step;
    }

    /** @param running whether the device has run until now, because then it goes on a little longer */
    boolean wantsToRun(float outdoors, boolean running) {
        boolean higher = running == (job == Job.HEAT);
        return job.isMissing(outdoors, higher ? target + SLACK : target - SLACK);
    }
}
