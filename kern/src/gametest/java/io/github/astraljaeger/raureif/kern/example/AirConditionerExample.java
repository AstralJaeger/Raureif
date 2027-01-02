package io.github.astraljaeger.raureif.kern.example;

import io.github.astraljaeger.raureif.kern.api.ClimateDevice;
import io.github.astraljaeger.raureif.kern.api.DeviceState;
import io.github.astraljaeger.raureif.kern.api.Thermostat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.energy.EnergyStorage;

/** The example in the wiki, and nothing else, so that the build proves that it compiles. */
// In the constructor of your mod, nothing is needed. The block entity of your machine does this, without a ticker.
public final class AirConditionerExample implements ClimateDevice.Supply {
    private static final int ENERGY_PER_TICK = 30;

    public final EnergyStorage energy = new EnergyStorage(120_000);

    /** It cools 8 blocks far in a closed room, and 10 without one. */
    public final ClimateDevice device = new ClimateDevice(Thermostat.Job.COOL, 8, 10, 1);

    private boolean isOn = true;

    /** In onLoad. The cold comes out of its front, and the heat out of its back. */
    public void load(ServerLevel level, BlockPos pos, Direction front) {
        device.start(level, pos, front, this, () -> show(level, pos));
    }

    /** In setRemoved. */
    public void remove() {
        device.stop();
    }

    /** In neighborChanged of the block, with level.hasNeighborSignal(pos). */
    public void onRedstone(boolean powered) {
        isOn = !powered;
        device.look(); // or it would take up to 10 seconds until it notices
    }

    @Override
    public boolean isOn() {
        return isOn;
    }

    @Override
    public boolean has(int ticks) {
        return energy.getEnergyStored() >= ticks * ENERGY_PER_TICK;
    }

    @Override
    public void use(int ticks) {
        energy.extractEnergy(ticks * ENERGY_PER_TICK, false);
    }

    private void show(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        boolean running = device.state() == DeviceState.RUNNING;
        if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT) != running) {
            level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.LIT, running));
        }
    }
}
