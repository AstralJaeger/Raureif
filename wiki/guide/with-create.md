# Raureif with Create

[Wiki](../README.md) | Applies to Raureif: Dunst 0.1.0-alpha.2, Raureif: Brücke Create 0.1.0-alpha.2 on Minecraft 1.21.1

Create works next to all Raureif mods without setup. For a [heater and a cooler that run on rotation](#a-heater-and-a-cooler-that-run-on-rotation), and for [trains and other contraptions](#trains-and-other-contraptions), you need one more small mod: **Raureif: Brücke Create**. Brücke is German for bridge. It needs Kern and Create 6.0.10 or later, on the server and for every player.

This is what changes for your machines:

| You use | What to know |
| --- | --- |
| **Water wheels** | [Droughts](droughts.md) never stop them. In a taiga and colder places, [flowing water freezes](ice.md) in winter, and the wheel stops until spring. A campfire, or a Blaze Burner with a blaze, within 8 blocks of the source prevents that. In plains near sea level, it never happens. |
| **Blaze Burners** | With a blaze in it, a burner is a heat source, also without fuel: players near it do not get cold, and water stays liquid. While it burns fuel, it gives off as much [smoke](smoke.md) as a furnace, and twice as much with a blaze cake. |
| **Steam engines** | Most smoke comes from the burners below the boiler: 9 burners give off 9 per minute. In one chunk, that gets close to haze, so build a second boiler in another chunk. |
| **Pipes in open water** | They cost no [water](water.md) as long as the chunk has some. Once it is used up, for example in a drought, a pipe takes the sources of a pool away. |
| **Hose Pulleys** | They are endless in water with 10,000 blocks or more. In smaller water, each source that comes back costs one. |

## A heater and a cooler that run on rotation

Your water wheel turns all winter, and your house is still cold? Brücke Create has two machines for that. They make sense with [Wetter](farming.md) or [Hitze](heat-and-cold.md).

| Block | What it does | Stress |
| --- | --- | --- |
| **Friction Heater** | Two brake pads rub on its shaft. It warms everything around it, up to 12 blocks far. | 16 SU for each RPM |
| **Mechanical Cooler** | Cools what is in front of it, up to 12 blocks far. Its back gives off heat while it runs. | 4 SU for each RPM |

**In short:** put the heater anywhere in the room, or the cooler into the wall with its front inside. Lead a shaft to its left or right side, and close the room.

- **The shaft goes through both sides,** so several of them can stand in a row.
- **A shaft in a wall** keeps the room closed. So do a cogwheel and a gearbox.
- **Never put the heater into the wall itself.** It warms on all sides, so the room would count as open. Only the cooler belongs there.
- What counts as a room is the same as [for all other heaters](heaters-and-coolers.md#rooms). In the open, they only reach 8 blocks, and it takes three times as much or more.

### The faster, the warmer

**Stress is work, and friction turns all of it into heat.** The colder it is outside, the larger the room is and the more walls it has, the more it takes. So much stress it takes to keep a room at 10 °C in the middle of winter by day, and how fast the heater has to turn for that:

| Room | Plains | Taiga | Snowy plains |
| --- | --- | --- | --- |
| Small house, 7 x 7 and 4 high | 512 SU, 32 RPM | 956 SU, 60 RPM | 1,263 SU, 79 RPM |
| Barn, 16 x 10 and 5 high | 1,468 SU, 92 RPM | 2,833 SU, 178 RPM | 3,686 SU, 231 RPM |
| Hall, 32 x 32 and 8 high | 9,148 SU, 3 heaters at 191 RPM | 17,545 SU, 5 at 220 RPM | 22,869 SU, 6 at 239 RPM |

A cooler moves three times as much heat as it takes. To keep a room at 25 °C in a desert in summer, a small house needs 342 SU and 86 RPM, and a barn 956 SU and 239 RPM.

| Generator | Gives | Enough for |
| --- | --- | --- |
| Water wheel | 256 SU at 8 RPM | Half of the small house in plains, with the heater at 16 RPM |
| Two water wheels, or a large one | 512 SU | The small house in plains, with the heater at 32 RPM |
| Windmill with 8 sails | 512 SU at 1 RPM | The same |
| Windmill with 128 sails | 8,192 SU at 16 RPM | Two heaters at full speed |

**The speed counts, so you need cogwheels between them.** A heater that is connected to a large water wheel directly turns at 4 RPM and gives an eighth of the heat. It then takes only an eighth of the stress too. If it turns too fast for your generator, the network is overstressed and everything stops. Above 256 RPM, nothing more comes out.

In winter, water wheels in cold places [freeze](ice.md). Windmills do not.

### It always takes the same stress

As for every machine of Create, the stress only depends on the speed, and not on the weather. So a network that runs when you build it also runs in the next blizzard. What the room does not need is lost.

- **Redstone switches it off.** The brake pads lift, and it takes no stress at all, while the shaft still turns for the machines behind it. That is good for summer, and a [weather station](weather-station.md) can do it for you.
- **Several in one closed room help each other.** The first one does what it can, and the next one the rest. One that has nothing to do still takes its stress. Its goggles then say that it gives 0 kW.
- **If it is too slow,** the room gets a little warmer, and everybody in it notices. [How much that helps](electric-heating.md#if-it-is-not-enough)

### Goggles, wrench and value box

- **With Engineer's Goggles,** you see the temperature in the room and outside, and how much heat it gives. If something is wrong, there is one line more: the room is open or too large, it needs more RPM, one machine is not enough, or the [settings of the server](../packs/settings-kern.md) leave it out. An open room needs three times as much, so close that first. More machines do not help in it.
- **The value box on its top** sets the temperature in the room: 0 to 30 °C for the heater, 15 to 40 °C for the cooler. More takes more.
- **A right click with an empty hand** beside the value box shows the room with green particles, or the place where it is open.
- **A wrench** turns it if you click the top, and takes it away while you sneak.
- **On a contraption,** they do not work, so they stay where they are. If one is in the way, Create says so. To keep a train warm, take a [Blaze Burner](#trains-and-other-contraptions).

### How to make them

| Recipe | What you need |
| --- | --- |
| ![A crafting table that makes a Friction Heater from andesite casing, 2 shafts and 2 iron sheets](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-bruecke-create-friction-heater.png) | **Friction Heater:** andesite casing in the middle, a shaft on the left and right, and an iron sheet above and below |
| ![A crafting table that makes a Mechanical Cooler from andesite casing, 2 shafts, a propeller and a mechanical pump](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-bruecke-create-mechanical-cooler.png) | **Mechanical Cooler:** andesite casing in the middle, a shaft on the left and right, a propeller above, and a mechanical pump below |

They make no [smoke](smoke.md). If you remove Brücke Create from a world, these blocks are gone.

*How much is a stress unit?* We take the rate of [Create Crafts & Additions](https://github.com/mrh0/createaddition/blob/1.21.1/src/main/java/com/mrh0/createaddition/config/CommonConfig.java), whose motors and alternators many packs have: 16,384 SU are 480 FE per tick. [Strom](electric-heating.md) takes 200 W for 1 FE per tick, so 1 SU is about 5.9 W, and a heater at 256 RPM gives 24 kW. Its alternator loses a quarter on the way. So a shaft into a Friction Heater warms more than an alternator with an Electric Heater.

## Trains and other contraptions

For the game, a train is not made of blocks. So with [Hitze](heat-and-cold.md) alone, you sit under the open sky in every wagon, and in winter you get cold in it. Brücke Create changes that.

| On a contraption | What it does |
| --- | --- |
| **A roof** above you | Counts like a roof of blocks, also if it is glass, a slab or a trapdoor. Without one, rain, snow, cold and heat reach you as outside. |
| **Something hot** within 8 blocks, such as a Blaze Burner with a blaze or a lit campfire | Keeps the cold away, also through walls and from the next wagon. An empty burner does nothing. |
| **Water** in tanks, or in blocks with water in them | Does not cool you, because you cannot stand in it. Drink a [water bottle](heat-and-cold.md), or ride through a lake. |

- **It counts for everything that Create moves,** such as trains, elevators, platforms on a bearing or a piston, and carts with an assembler. You can sit or stand.
- **You must be on it.** A train that passes, a windmill above you or a crane beside you changes nothing.
- **`/raureif warmth`** and the icon on the screen are right in a train too.
- **Animals** in a wagon find its roof and heat as well, so they can be as [comfortable](animals.md) as in a barn. Plants, bees and water on it do not.
- **Hail and rain** can still be seen inside, as the rain of the game can. They harm nobody. Smoke of burners on a train does not count for the [air](smoke.md).
- **In a fast train,** the server knows where you stand a moment too late. So while you stand, a roof or a fire some blocks further ahead in the train can count too. In a seat, it is exact.
- **Burners that change** on a contraption count at once. If a block becomes another one there, that can take a minute.
- **With a newer version of Create** than 6.0.10, the log says at the start that nobody has tested it yet. If a part does not fit, it switches itself off, the log says so in one line, and the game goes on. Roofs and heat in trains then do not count until there is a new version of the Brücke. Heaters and coolers stay in the world and do nothing until then, and forget their target.

| Server setting | Meaning | Default |
| --- | --- | --- |
| `contraptions.shelter` | Roofs and heat sources on contraptions count for players and animals. A change counts at once. | `true` |

It is in `raureif_bruecke_create-server.toml`. [Server settings](../packs/settings.md) explains where that is.

## Good to know

- **To see how the air is,** run `/raureif air` beside your boiler. For the water at a pump or a wheel, it is `/raureif water`.
- **Everything that only turns,** such as crushing wheels, fans and presses, gives off nothing.
- Pack makers can [change all numbers](../packs/machines.md) or switch them off.
