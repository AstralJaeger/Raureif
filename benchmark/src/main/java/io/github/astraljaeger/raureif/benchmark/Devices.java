package io.github.astraljaeger.raureif.benchmark;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.RoomInfo;
import io.github.astraljaeger.raureif.kern.api.Thermostat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** What the heaters of a mod would do. Apart from everything else, because it can only be loaded together with Kern. */
final class Devices {
    private static final ClimateDevice.Supply FOR_NOTHING = new ClimateDevice.Supply() {
        @Override
        public boolean isOn() {
            return true;
        }

        @Override
        public boolean has(int ticks) {
            return true;
        }

        @Override
        public void use(int ticks) {}
    };

    private static final ClimateDevice.PowerSupply ENDLESS = new ClimateDevice.PowerSupply() {
        @Override
        public boolean isOn() {
            return true;
        }

        @Override
        public long left() {
            return Long.MAX_VALUE;
        }

        @Override
        public void use(long amount) {}
    };

    private final ServerLevel level;
    private final List<BlockPos> places;
    private final List<ClimateDevice> devices = new ArrayList<>();

    /** @param electric whether they draw as much as their room needs */
    Devices(ServerLevel level, List<BlockPos> places, boolean electric) {
        this.level = level;
        this.places = places;
        for (BlockPos pos : places) {
            ClimateDevice device;
            if (electric) {
                device = ClimateDevice.powered(Thermostat.Job.HEAT, 12, 8, 1, 20_000, 1);
                device.start(level, pos, null, ENDLESS, () -> {});
            } else {
                device = new ClimateDevice(Thermostat.Job.HEAT, 10, 10, 1);
                device.start(level, pos, null, FOR_NOTHING, () -> {});
            }
            devices.add(device);
        }
    }

    void remove() {
        devices.forEach(ClimateDevice::stop);
    }

    String describe() {
        List<RoomInfo> rooms = places.stream().map(pos -> ClimateApi.get().room(level, pos)).toList();
        return String.format(
                Locale.ROOT,
                "- Of %d rooms, %d are closed and %d not known yet. All devices draw %d kW.\n",
                rooms.size(),
                rooms.stream().filter(room -> room != null && room.isCovered()).count(),
                rooms.stream().filter(room -> room == null).count(),
                devices.stream().mapToLong(ClimateDevice::drawn).sum() / 1_000);
    }
}
