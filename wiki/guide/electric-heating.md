# Electric heating and cooling

[Wiki](../README.md) | Applies to Raureif: Strom 0.1.0-alpha.1 on Minecraft 1.21.1

Your first generator hums, and your house is still cold? **Raureif: Strom** has a heater and an air conditioner that run on the energy (FE) of any tech mod. Strom is German for electricity. It needs Kern, and makes sense with [Wetter](farming.md) or [Hitze](heat-and-cold.md). It does not need [Glut](heaters-and-coolers.md), whose heaters burn coal and wood. For rotation, there is a [heater for Create](with-create.md#a-heater-and-a-cooler-that-run-on-rotation).

| Block | What it does | Draws at most |
| --- | --- | --- |
| **Electric Heater** | Warms everything around it, up to 12 blocks far | 100 FE per tick |
| **Air Conditioner** | Cools what is in front of it, up to 12 blocks far. Its back gives off heat while it runs. | 20 FE per tick |

**In short:** put the heater anywhere in the room, or the air conditioner into the wall with its front inside. Connect a cable to any side, and close the room.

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

## If it is not enough

**Then the room does not get warm enough, and everybody in it notices.** A heater with half of the energy warms half of the way. At -20 °C outside and with 20 instead of 37 FE per tick, a small house has about -4 °C.

- **Crops, bees and water** need 10 °C. Below that, it is as if there were no heater.
- **You and your animals** feel the exact temperature. So a room with 2 °C is enough for you, but not for your cows.
- **Too hot** works the same: cooling down to 30 °C is enough for crops, and animals like it up to 25 °C.

It also notices when energy is running out, and draws less from then on. So it does not warm everything for a minute and then nothing at all. After you have connected a cable, it takes some seconds until it is at full power.

## The screen

Right-click a device to open it.

| Line | What it says |
| --- | --- |
| **Target** | The temperature in the room, in steps of one degree: 0 to 30 °C for the heater, 15 to 40 °C for the air conditioner. More costs more. |
| **Is it enough?** | The first line below, in words. If not, it says how much the room needs and what helps. |
| **Draws** | How much it takes now, and how much it could take |
| **Room** | The temperature that it reaches in there, and outside, both by day. Then whether the room is closed. |
| **Show the room** | Closes the screen and shows the room with green particles, or the place where it is open |

You need no mouse wheel. Tab goes through all buttons and lines, and the narrator of the game reads them.

**Redstone** switches a device off, also that of a [weather station](weather-station.md). A comparator shows how much energy is stored. A full heater lasts for about 20 seconds at full power, so it is no battery.

**If it says that the settings leave it out,** the server has switched off the devices of this mod with [`heat.ignoredMods`](../packs/settings-kern.md). It then draws nothing.

## How to make them

| | Recipe |
| --- | --- |
| **Electric Heater** | 4 iron ingots in the corners, iron bars in the middle, redstone below, and 3 copper ingots on the other sides |
| **Air Conditioner** | 4 iron ingots in the corners, iron bars in the middle, packed ice on the left and right, a copper ingot above, and a block of redstone below |

They make no [smoke](smoke.md) themselves, but your generator may. If you remove Strom from a world, its blocks are gone.
