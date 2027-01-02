# Electric heating and cooling

[Wiki](../README.md) | Applies to Raureif: Strom 0.1.0-alpha.1 on Minecraft 1.21.1

Your first generator hums, and your house is still cold? **Raureif: Strom** has a heater and an air conditioner that run on the energy (FE) of any tech mod. Strom is German for electricity. It needs Kern, and makes sense with [Wetter](farming.md) or [Hitze](heat-and-cold.md). It does not need [Glut](heaters-and-coolers.md), whose heaters burn coal and wood. For rotation, there is a [heater for Create](with-create.md#a-heater-and-a-cooler-that-run-on-rotation).

| Block | What it does | Draws at most |
| --- | --- | --- |
| **Electric Heater** | Warms everything around it, up to 12 blocks far | 100 FE per tick |
| **Air Conditioner** | Cools what is in front of it, up to 12 blocks far. Its back gives off heat while it runs. | 20 FE per tick |

**In short:** put the heater anywhere in the room, or the air conditioner into the wall with its front inside. Connect a cable to any side, or put in a battery, and close the room.

## They draw what the room needs

Glut burns the same in every room. These two look at it: **the colder it is outside, the larger the room is and the more walls it has, the more they draw.** Windows let through twice as much as stone. In mild weather, they draw nothing.

So much it takes to keep a room at 10 °C in the middle of winter by day, and at 25 °C in a desert in summer:

| Room | Plains | Taiga | Snowy plains | Desert, cooling |
| --- | --- | --- | --- | --- |
| Small house, 7 x 7 and 4 high | 15 FE per tick | 28 | 37 | 10 |
| Barn, 16 x 10 and 5 high | 43 | 83 | 108 | 28 |
| Hall, 32 x 32 and 8 high | 268 | 514 | 670 | 172 |
| The same hall with a hole in its roof | 804 | 1,541 | 2,010 | 514 |
| In the open, for 8 blocks around the device | 170 | 326 | 424 | 109 |

- **Without walls and a roof on all sides,** it needs three times as much as if it were closed, and never less than in the open. A device then only reaches 8 blocks, and others do not help it. So if there are walls all around, closing the roof makes it cheaper. If a wall has a gap too, close that first: until then, it counts as the open field behind it. What counts as a room is the same as [for the heaters of Glut](heaters-and-coolers.md#rooms).
- **Several devices in one closed room help each other.** The first one does what it can, and the next one the rest. A large hall needs several, also because each of them only reaches 12 blocks.

## What your generator can do

| Generator | Gives | Enough for |
| --- | --- | --- |
| Powah: Furnator or Magmator (Starter) | 20 FE per tick | A small house in plains |
| Mekanism: Solar Generator | 20 by day | The same, with two of them and a battery for the night |
| EnderIO: Stirling Generator | 40 | A small house everywhere |
| Mekanism: Heat Generator | 45 while it burns something | A small house everywhere. But a stack of coal only lasts half a minute. |
| Immersive Engineering: LV wire | 256 | Two heaters |
| Immersive Engineering: Diesel Generator | 4,096 | A whole village of halls |

## With a battery, before you have cables

The device has a slot for one item with energy, such as a battery or an energy tablet of another mod. It charges itself from that.

- **Any item will do that gives its energy to others.** It only gives: it is never charged in there.
- **How long it lasts:** a small house at -20 °C needs 37 FE per tick. So 1,000,000 FE are enough for about 22 minutes there, and for almost an hour in plains.
- **Hoppers and pipes** put in items that have energy, and take out those that are empty. So with two hoppers and something that charges them elsewhere, it never stops.
- **A cable and a battery** can both be there. The battery only fills the store up to half. So as long as the cable keeps it full, the battery keeps its energy.

## If it is not enough

**Then the room does not get warm enough, and everybody in it notices.** A heater with half of the energy warms half of the way. At -20 °C outside and with 20 instead of 37 FE per tick, a small house has about -4 °C.

- **Crops, bees and water** need 10 °C. Below that, it is as if there were no heater.
- **You and your animals** feel the exact temperature. So a room with 2 °C is enough for you, but not for your cows.
- **Too hot** works the same: cooling down to 30 °C is enough for crops, and animals like it up to 25 °C.

It also notices when energy is running out, and draws less from then on. So it does not warm everything for a minute and then nothing at all. After you have connected a cable, it takes some seconds until it is at full power.

## The screen

Right-click a device to open it.

![The menu of an Electric Heater with the numbers 1 to 10, which the list below explains](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/menu-electric.png)

1. **How much energy is stored**
2. **Room for a battery**
3. **One degree colder**
4. **The temperature in the room** that you want: 0 to 30 °C for the heater, 15 to 40 °C for the air conditioner. More costs more.
5. **One degree warmer**
6. **How much it draws now,** in FE per tick. A full bar is all that it can.
7. **The room:** click it to see it with green particles, or the place where it is open. With a warning sign, the room is open or too large, and needs three times as much.
8. **The temperature that it reaches in the room,** by day
9. **The temperature outside,** by day
10. **A check mark: it is enough.** If it draws nothing then, other devices do the work.

There can also be another picture in the place of the check mark:

| Picture | What it means |
| --- | --- |
| **Battery with a warning sign** | Not enough energy comes in. Point at it to see how much the room needs. |
| **Thermometer with a warning sign** | The room needs more than one device can give. Close it, make it smaller, or add devices. |
| **Moon** | Nobody needs it now |
| **Dark torch** | Redstone has switched it off |
| **Red circle** | It does nothing in this world, see below |

You need no mouse wheel. Tab goes through the buttons and pictures, and the narrator of the game names them.

**Redstone** switches a device off, also that of a [weather station](weather-station.md). A comparator shows how much energy is stored. A full heater lasts for about 20 seconds at full power, so it is no battery.

**If it is off in this world,** the server has switched off the devices of this mod with [`heat.ignoredMods`](../packs/settings-kern.md). It then draws nothing.

## How to make them

| Recipe | What you need |
| --- | --- |
| ![A crafting table that makes an Electric Heater from 4 iron ingots, 3 copper ingots, iron bars and redstone](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-strom-electric-heater.png) | **Electric Heater:** 4 iron ingots in the corners, iron bars in the middle, redstone below, and 3 copper ingots on the other sides |
| ![A crafting table that makes an Air Conditioner from 4 iron ingots, a copper ingot, 2 packed ice, iron bars and a block of redstone](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-strom-air-conditioner.png) | **Air Conditioner:** 4 iron ingots in the corners, iron bars in the middle, packed ice on the left and right, a copper ingot above, and a block of redstone below |

They make no [smoke](smoke.md) themselves, but your generator may. If you remove Strom from a world, its blocks are gone.
