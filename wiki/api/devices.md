# Heaters and coolers

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.3 on Minecraft 1.21.1

If a block of your mod is simply hot, such as a stove, [an entry as a heat source](../packs/heat-sources.md) is enough. It then warms everything within 8 blocks. A device can do more: cool, reach up to 16 blocks, work on two sides, have a thermostat, and warm a room up to its walls. Crops, hives, animals, water and players follow, without knowing your mod.

All of this is experimental and can still change. [Glut](../guide/heaters-and-coolers.md) is made with it, and a Brücke can use it for a heater in the style of another mod.

## A whole device

`ClimateDevice` is everything except the block. You say how far it reaches and what it runs on:

```java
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
```

- **No ticker.** Kern lets each device look around every 10 seconds, so thousands of them cost hardly anything. Call `device.look()` if something has changed. Without walls and a roof on all sides, it asks for three times as many ticks.
- **The front** is the side that does the job, and the back gives the opposite while it runs. With `null`, there are no sides, as for a heater.
- **The thermostat** is `device.thermostat()`. Set another one with `device.setThermostat`, from a click with `next()`, or from a computer with `withTarget(degrees)`. `device.save` and `device.load` keep it.
- **`device.state()`** is `OFF`, `EMPTY`, `IDLE` or `RUNNING`. In mild weather, an idle device still counts for its job, but not for its back.
- **For players,** `device.describe()` is a line about thermostat and state, `ClimateDevice.describeRoom` one about the room, and `ClimateDevice.showRoom` shows it with particles.
- **The block must not be a heat source too,** or it reaches 8 blocks in all directions as well. If it has a block entity, add it to the tag [`raureif_zeit:harmless_machines`](../packs/aging.md#machines), so that stones beside it still age.

## Only the heat

If your machine has rules of its own, tell Kern itself what it gives to its surroundings:

| You want to | Use |
| --- | --- |
| Say what a device gives from now on | `ClimateApi.get().setSources(level, pos, sources…)`. It replaces what the device gave before |
| Say that it is off or gone | The same without sources |
| Something warm or cold | `ClimateSource.warm(range)` and `ClimateSource.cold(range)`, from 1 to 16 blocks |
| Only on one side | `.toward(direction)`, for all that is in front of that side |
| A device of several blocks | `.length(blocks)`, so that it is not a wall for its own heat |
| Nothing for now, but keep an eye on the room | `.inactive()` |
| Know the room around it | `ClimateApi.get().room(level, pos)`, about a second after the device has come |
| Know how much power a room needs | `RoomPower`, in watts, by the size, the walls and the temperature outside |
| Know whether something keeps the cold away from a place | `ClimateApi.get().isWarmed(level, pos)`, for blocks and devices |
| Know whether something keeps the heat away | `ClimateApi.get().isCooled(level, pos)` |
| Know whether the roof is greenhouse glass | `ClimateApi.get().hasGreenhouseRoof(level, pos)` |

- **Call `setSources` when the block entity is loaded, when something changes, and when it is removed.** Kern saves nothing, and forgets the devices of a chunk that is unloaded. Calling it every second does no harm.
- **The range is a sphere** around the block. In a closed room, only places in this room count. Without one, walls do not matter.
- **Kern finds the rooms by itself,** a few blocks in each tick, and again about a second after a wall has changed. Until then, the old answer counts. Devices in the same room share one.
- **Warm and cold do not cancel each other out.** Each only helps against one of them, and neither changes the temperature in numbers. To do that, use a [climate modifier](heat-and-cold.md).
- **A system of several units,** such as one outside and three inside, is a device for each unit. Your system decides what each of them gives, for example less on a very hot day.
- **Servers can leave out your mod** with the setting [`heat.ignoredMods`](../packs/settings-kern.md).
- Everything is on the server only, and nothing of it loads a chunk.
