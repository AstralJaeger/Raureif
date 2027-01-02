# Heaters and coolers

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2 on Minecraft 1.21.1

If a block of your mod is simply hot, such as a stove, [an entry as a heat source](../packs/heat-sources.md) is enough. It then warms everything within 8 blocks. A device can do more: cool, reach up to 16 blocks, work on two sides, have a thermostat, and warm a room up to its walls. Crops, hives, animals, water and players follow, without knowing your mod.

All of this is experimental and can still change. [Glut](../guide/heaters-and-coolers.md) and [Strom](../guide/electric-heating.md) are made with it, and so are the [heater and the cooler for Create](../guide/with-create.md#a-heater-and-a-cooler-that-run-on-rotation).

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
- **The thermostat** is `device.thermostat()`. Set another one with `device.setThermostat`, from a button with `stepped(direction)`, or from a computer with `withTarget(degrees)`. `device.save` and `device.load` keep it.
- **`device.state()`** is `DISABLED`, `OFF`, `EMPTY`, `IDLE` or `RUNNING`. It is disabled while the server leaves out your mod. In mild weather, an idle device still counts for its job, but not for its back.
- **For players,** `ClimateDevice.describeRoom` is a line about the room, and `ClimateDevice.showRoom` shows it with particles.
- **The block must not be a heat source too,** or it reaches 8 blocks in all directions as well. If it has a block entity, add it to the tag [`raureif_zeit:harmless_machines`](../packs/aging.md#machines), so that stones beside it still age.

## A device that draws what the room needs

`ClimateDevice.powered(job, range, rangeOutdoors, length, rated, factor)` is for energy that can be drawn in any amount. It asks a `PowerSupply` and not a `Supply`, and all amounts are watts, or watts for one tick:

- **`left()`** is what you have stored, and **`use(amount)`** takes what was used. How many watts one unit of your energy is, is up to you. Strom takes 200 W for 1 FE per tick.
- **`rated`** is the most that it draws, and **`factor`** how much heat it moves with each watt: 1 for a heater, 3 for the air conditioner of Strom.
- **For something that nobody can store,** such as a shaft that turns, `PowerSupply.steady(isOn, watts)` is the whole supply. What the room does not need is lost.
- **The target is the temperature in the room** and not outside.
- **`drawn()`, `needed()` and `reached()`** are for your screen: what it draws, what the room needs, and how warm or cold it gets. `wanted()` is what it would draw if it could, and leaves out what other devices in the room do.
- **`verdict()`** says whether it is enough, and if not, why: too little power, a device that is too weak, or an open room. **`room()`** says whether the room is closed. Both only on the server, so send them to your screen. Later versions can have more of them.
- **Call `onEnergy()`** when energy has come in, or a new cable would only help after 10 seconds. It is cheap.
- **Save your energy after `device.save`,** because that takes what it has used until now.
- **If it is too weak, that counts.** Below 10 °C, or above 30 °C for cooling, `isWarmed` and `isCooled` are false. Devices in one closed room add up.

## A menu for it

If your device has one slot for what it runs on, take the menu of Glut and Strom. It has the thermostat, the state, the room and the inventory of the player, works with the keyboard and the narrator, and never trusts what a client sends.

- **`DeviceMenu`** in the package `kern.api.menu` is the menu. Your block entity implements `DeviceMenu.Device`, and your menu says how many of an item fit into the slot. The rules of your item handler for taking something out are for hoppers. Players may always take out everything.
- **`DeviceScreen`** in the package `kern.api.client` is the screen. You say what the target, the state and the room are, and add your own pictures with `symbol`. Each of them has a `Hint`. Take `Hint.onlyForNarrator` for everything that one can see, as in the screens of the game.
- **A computer does not need the menu.** Everything that it can do is in `ClimateDevice` and your item handler.
- **Never name `kern.api.client` outside of your client code,** or a dedicated server crashes.

## Only the heat

If your machine has rules of its own, tell Kern itself what it gives to its surroundings:

| You want to | Use |
| --- | --- |
| Say what a device gives from now on | `ClimateApi.get().setSources(level, pos, sources…)`. It replaces what the device gave before |
| Say that it is off or gone | The same without sources |
| Something warm or cold | `ClimateSource.warm(range)` and `ClimateSource.cold(range)`, from 1 to 16 blocks |
| Only on one side | `.toward(direction)`, for all that is in front of that side |
| A device of several blocks | `.length(blocks)`, so that it is not a wall for its own heat |
| Something that may be too weak | `.reaching(celsius, watts)`. Without it, it is always warm or cold enough |
| Nothing for now, but keep an eye on the room | `.inactive()` |
| Know whether it has any effect | `ClimateApi.get().isDeviceAllowed(level, pos)`. False if the server has left out your mod. `ClimateDevice` asks by itself |
| Know the room around it | `ClimateApi.get().room(level, pos)`, about a second after the device has come |
| Know how much power a room needs | `RoomPower`, in watts, by the size, the walls and the temperature outside |
| Know whether something keeps the cold away from a place | `ClimateApi.get().isWarmed(level, pos)`, for blocks and devices |
| Know whether something keeps the heat away | `ClimateApi.get().isCooled(level, pos)` |
| Know how many degrees it is at least or at most because of that | `ClimateApi.get().warmth(level, pos)` and `coolness(level, pos)`, infinite beside a campfire |
| Know whether the roof is greenhouse glass | `ClimateApi.get().hasGreenhouseRoof(level, pos)` |

- **Call `setSources` when the block entity is loaded, when something changes, and when it is removed.** Kern saves nothing, and forgets the devices of a chunk that is unloaded. Calling it every second does no harm.
- **The range is a sphere** around the block. In a closed room, only places in this room count. Without one, walls do not matter.
- **Kern finds the rooms by itself,** a few blocks in each tick, and again about a second after a wall has changed. Until then, the old answer counts. Devices in the same room share one.
- **Warm and cold do not cancel each other out.** Each only helps against one of them, and neither changes the temperature in numbers. To do that, use a [climate modifier](heat-and-cold.md).
- **A system of several units,** such as one outside and three inside, is a device for each unit. Your system decides what each of them gives, for example less on a very hot day.
- **Servers can leave out your mod** with the setting [`heat.ignoredMods`](../packs/settings-kern.md).
- Everything is on the server only, and nothing of it loads a chunk.
