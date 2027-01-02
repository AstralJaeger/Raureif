package io.github.astraljaeger.raureif.bruecke.create.platform;

import io.github.astraljaeger.raureif.bruecke.create.domain.Work;
import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.RoomState;
import io.github.astraljaeger.raureif.kern.api.Verdict;
import org.jetbrains.annotations.Nullable;

/**
 * What the goggles show, as the server knows it.
 *
 * @param reached in the room, and the next one outside of it, in tenths of a degree
 * @param heat watts that it gives to the room, or takes from it
 * @param possible the same at the speed of now
 * @param speed RPM at which it would be enough together with the others in the room
 * @param stress SU that the whole room needs
 */
record Reading(Verdict verdict, RoomState room, int reached, int outdoors, int heat, int possible, int speed, int stress) {
    static Reading of(Machine machine, ClimateDevice device, int watts, float outdoors) {
        int speed = Work.speed(machine.impact, device.wanted());
        Verdict verdict = device.verdict();
        if (verdict == Verdict.TOO_LITTLE_POWER && speed > Work.FASTEST) {
            // Nobody should build gears for a room that stays cold anyway.
            verdict = device.room() == RoomState.OPEN ? Verdict.TOO_OPEN : Verdict.TOO_WEAK;
        } else if (verdict == Verdict.TOO_LITTLE_POWER && device.room() == RoomState.UNKNOWN) {
            verdict = Verdict.MEASURING; // just loaded, so nobody knows at which speed it would be enough
        }
        return new Reading(
                verdict,
                device.room(),
                tenths(device.reached()),
                tenths(outdoors),
                device.drawn() * machine.factor,
                watts * machine.factor,
                speed,
                Work.stress(device.needed()));
    }

    private static int tenths(float celsius) {
        return Math.round(Math.clamp(celsius, -1_000, 1_000) * 10);
    }

    int[] toNumbers() {
        return new int[] {verdict.ordinal(), room.ordinal(), reached, outdoors, heat, possible, speed, stress};
    }

    /** @return null if nobody has sent any */
    @Nullable
    static Reading of(int[] numbers) {
        return numbers.length == 0
                ? null
                : new Reading(
                        Verdict.values()[numbers[0]],
                        RoomState.values()[numbers[1]],
                        numbers[2],
                        numbers[3],
                        numbers[4],
                        numbers[5],
                        numbers[6],
                        numbers[7]);
    }
}
