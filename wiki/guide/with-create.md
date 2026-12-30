# Raureif with Create

[Wiki](../README.md) | Applies to Raureif: Dunst 0.1.0-alpha.1, Raureif: Brücke Create 0.1.0-alpha.1 on Minecraft 1.21.1

Create works next to all Raureif mods without setup. Only for [trains and other contraptions](#trains-and-other-contraptions), you need a small mod more. This is what changes for your machines:

| You use | What to know |
| --- | --- |
| **Water wheels** | [Droughts](droughts.md) never stop them. In a taiga and colder places, [flowing water freezes](ice.md) in winter, and the wheel stops until spring. A campfire, or a Blaze Burner with a blaze, within 8 blocks of the source prevents that. In plains near sea level, it never happens. |
| **Blaze Burners** | With a blaze in it, a burner is a heat source, also without fuel: players near it do not get cold, and water stays liquid. While it burns fuel, it gives off as much [smoke](smoke.md) as a furnace, and twice as much with a blaze cake. |
| **Steam engines** | Most smoke comes from the burners below the boiler: 9 burners give off 9 per minute. In one chunk, that gets close to haze, so a second boiler belongs into another chunk. |
| **Pipes in open water** | They cost no [water](water.md) as long as the chunk has some. Once it is used up, for example in a drought, a pipe takes the sources of a pool away. |
| **Hose Pulleys** | They are endless in water with 10,000 blocks or more. In smaller water, each source that comes back costs one. |

## Trains and other contraptions

For the game, a train is not made of blocks. So with [Hitze](heat-and-cold.md) alone, you sit under the open sky in every wagon, and in winter you get cold in it. **Raureif: Brücke Create** changes that. Brücke is German for bridge. It needs Create 6.0.10 or a later 6.0 version, Kern and Hitze. On a server, only the server needs it.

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
- **If an update of Create 6.0 does not fit,** the Brücke switches itself off, the log says so in one line, and the game goes on. Then roofs and heat in trains do not count until there is a new version. With Create 6.1 or later, the game does not start and says that the Brücke needs another version. Remove it or update it then.

| Server setting | Meaning | Default |
| --- | --- | --- |
| `contraptions.shelter` | Roofs and heat sources on contraptions count for players and animals. A change counts at once. | `true` |

It is in `raureif_bruecke_create-server.toml`. [Server settings](../packs/settings.md) explains where that is.

## Good to know

- **To see how the air is,** run `/raureif air` beside your boiler. For the water at a pump or a wheel, it is `/raureif water`.
- **Everything that only turns,** such as crushing wheels, fans and presses, gives off nothing.
- Pack makers can [change all numbers](../packs/machines.md) or switch them off.
