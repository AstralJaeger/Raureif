package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * Lets each device look around from time to time, and only a few of them in each tick. With tickers of their own, thousands of them
 * would be asked in every tick, only to do nothing.
 */
final class DeviceClock {
    /** So many of those that have asked for it have their turn in a tick. More only ask if much land is loaded at once. */
    private static final int MOST_WOKEN = 100;

    private final List<List<ClimateDevice.Run>> byTick = new ArrayList<>();
    private final ArrayDeque<ClimateDevice.Run> woken = new ArrayDeque<>();

    DeviceClock() {
        for (int i = 0; i < ClimateDevice.PAUSE; i++) {
            byTick.add(new ArrayList<>());
        }
    }

    void start(BlockPos pos, ClimateDevice.Run device) {
        byTick.get(Math.floorMod(pos.hashCode(), ClimateDevice.PAUSE)).add(device);
    }

    void wake(ClimateDevice.Run device) {
        woken.add(device);
    }

    void tick(long gameTime) {
        // Who is woken by one of these has to wait for the next tick.
        for (int i = Math.min(woken.size(), MOST_WOKEN); i > 0; i--) {
            ClimateDevice.Run device = woken.poll();
            if (!device.isOver()) {
                device.look();
            }
        }
        List<ClimateDevice.Run> due = byTick.get((int) (gameTime % ClimateDevice.PAUSE));
        for (int i = due.size() - 1; i >= 0; i--) {
            if (due.get(i).isOver()) {
                due.set(i, due.getLast());
                due.removeLast();
            } else {
                due.get(i).look();
            }
        }
    }
}
