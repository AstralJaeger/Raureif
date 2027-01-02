# Heaters and coolers

[Wiki](../README.md) | Applies to Raureif: Glut 0.1.0-alpha.1 on Minecraft 1.21.1

A campfire keeps you alive. **Raureif: Glut** keeps the whole house warm, the barn comfortable and the greenhouse growing all year. Glut is German for embers. It needs Kern, and makes sense with [Wetter](farming.md) or [Hitze](heat-and-cold.md).

| Block | What it does |
| --- | --- |
| **Brick Heater**, two blocks high | Keeps the cold away in all directions, up to 10 blocks far |
| **Swamp Cooler**, two blocks long | Keeps the heat away in front of its cold side, up to 8 blocks far, or 10 without a closed room. Its other half is hot while it runs. |
| **Greenhouse Glass** | A roof for crops, with which they grow at 1.5× in every season, if they also have heat or cooling |

**In short:** put the heater anywhere in the room, or the cooler into the wall with its cold side inside. Close the room, put in some coal, done.

## Rooms

**The heat fills the room and stops at its walls.** Everything that you cannot walk through is a wall: stone, glass, fences, slabs. Doors, trapdoors and gates are walls too, even while they are open, so you can go in and out.

- **A room needs walls and a roof on all sides.** If there is a hole to the open sky, if it has more than 8,192 blocks of air, or if it goes on for more than 62 blocks from the device, it is no room. The heat then goes through all walls, as from a campfire, and **fuel burns three times as fast**.
- **The button with the house in its [menu](#the-menu)** shows the room with green particles. If it is open somewhere, it shows you where. Right-click with an empty hand while sneaking to get the same without the menu.
- **Several devices in one room** do not get in each other's way, and each of them reaches as far as its range.
- **After you have changed a wall,** it takes about a second until the heat follows.
- Campfires, furnaces, lava and machines of other mods need no room. They warm everything within 8 blocks, through walls, as always.

## Fuel and thermostat

Everything that burns in a furnace will do. There are three ways to put it in:

- **In the [menu](#the-menu),** as into a furnace, also with Shift and a click.
- **Right-click with fuel in your hand.** If nothing more fits, the menu opens instead.
- **With a hopper** on any side, also above the chimney.

Lava leaves an empty bucket, which a hopper below can take out. It never takes out fuel.

| Fuel | Runs for | Without a closed room |
| --- | --- | --- |
| A piece of coal or charcoal | 11 minutes | 4 minutes |
| A log or plank | 2 minutes | 42 seconds |
| A block of coal | 1 hour 53 minutes | 38 minutes |
| A stack of coal | 12 hours, a whole season | 4 hours |

**It only burns while it has to.** Inside is a thermostat that looks at the temperature outside by day:

- A heater runs while it is colder than 10 °C, and a cooler while it is hotter than 30 °C. That is what crops and animals need.
- **The buttons − and + in the menu** set another temperature: 0, 5, 10 or 15 °C for the heater, and 25, 30, 35 or 40 °C for the cooler. The small lever on the front shows it. For a house where only you live, 0 °C is often enough by day, but nights are colder.
- **The weather changes, and it notices within 10 seconds.** New fuel and redstone count at once.
- **Redstone** switches it off, also that of a [weather station](weather-station.md). A comparator shows how much fuel there is.
- In mild weather, it costs nothing. Crops below greenhouse glass still count it as heat, as long as there is some fuel in it.

### The menu

Right-click a device with an empty hand. It works like a furnace:

![The menu of a Brick Heater with the numbers 1 to 6, which the list below explains](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/menu-heater.png)

1. **Fuel.** The flame above it burns while the device runs, and shows what is left of the piece in it.
2. **One step colder**
3. **The temperature outside** below which a heater runs, or above which a cooler runs
4. **One step warmer**
5. **The room:** click it to see it. With a warning sign, the room is open or too large.
6. **The temperature outside** by day

If it does not run, a picture on the right can say why:

| Picture | What it means |
| --- | --- |
| **Moon** | Nobody needs it now |
| **Dark torch** | Redstone has switched it off |
| **Red circle** | It does nothing in this world: the [settings of the server](../packs/settings-kern.md) leave it out, or Raureif is off |

Tab goes through the buttons and pictures, and the narrator of the game names them.

### How much it burns

In this time, one device in a closed room burns so much coal per year of 48 hours, as it is set at first:

| Place | Brick Heater | Swamp Cooler |
| --- | --- | --- |
| Plains | 121 pieces | None |
| Taiga | 198 pieces | None |
| Snowy plains | 254 pieces | None |
| Desert | None | 159 pieces |

## What it is good for

| You want to keep | A campfire | Glut |
| --- | --- | --- |
| **Yourself** warm in a small house, also in a [blizzard](blizzards.md) | One is enough | One heater, and the room can be larger |
| **A barn** of 16 x 10 blocks [comfortable](animals.md) | Two or more | One heater in the middle |
| **A field** of 9 x 9 blocks growing in winter | One in the middle, below a roof | One heater in the middle or at the edge |
| **A greenhouse** of 23 x 23 blocks | Nine | One heater in the middle, below greenhouse glass |
| **A house or a field** of 9 x 9 blocks cool in a desert | Cannot do it | Two coolers that look at each other |

So for your first winter, a campfire is right. A heater pays off for everything larger.

## Greenhouses

In a closed room with this glass above the heater, heat reaches 16 blocks instead of 10. And crops below it with a heat source grow at **1.5× or faster**, in every season. That is as fast as on the best days of spring. In plains, wheat gives about 61 harvests a year instead of 45 below ordinary glass with heat, and 29 outdoors.

- **Any heat source will do,** also a campfire within 8 blocks.
- **Where it is hotter than 33 °C outside,** crops need a cooler for that, and not a heater.
- **Only the highest block above a crop counts.** So the roof has to be of this glass, and nothing above it, not even a tree. Walls can be of anything.
- It also keeps out every [frost](hail-and-frosts.md), and it always drops when you break it.

## How to make them

| Recipe | What you need |
| --- | --- |
| ![A crafting table that makes a fan from 4 copper ingots around an iron ingot](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-glut-fan.png) | **Fan:** 4 copper ingots around an iron ingot |
| ![A crafting table that makes a Brick Heater from 5 blocks of bricks, iron bars and a fan](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-glut-heater.png) | **Brick Heater:** 5 blocks of bricks, iron bars in the middle, and a fan in the middle below |
| ![A crafting table that makes a Swamp Cooler from 6 iron ingots, a fan, a water bucket and a furnace](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-glut-cooler.png) | **Swamp Cooler:** a row of iron ingots above and below. Between them a fan, a water bucket and a furnace. You get the bucket back. |
| ![A crafting table that makes 4 Greenhouse Glass from 4 glass around a gold ingot](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-glut-greenhouse-glass.png) | **4 Greenhouse Glass:** 4 glass around a gold ingot |

**Is the glass worth its gold?** Only the roof has to be of it: above each crop, and above the heater for its larger range. For a field of 9 x 9 blocks with a heater in the middle, that is 21 gold ingots, once. In plains, it then gives about 16 harvests more each year. For 23 x 23 blocks, it is 133 ingots, and one heater does the work of nine campfires. If you have more land than gold, a second field below ordinary glass is cheaper.

If you have a tech mod, [Strom](electric-heating.md) does the same with its energy. With Create, a [Friction Heater](with-create.md#a-heater-and-a-cooler-that-run-on-rotation) does it with rotation.

With Dunst, a device that burns gives off a little [smoke](smoke.md), about a third of a furnace. If you remove Glut from a world, its blocks are gone.
