# Raureif with Create

[Wiki](../README.md) | Applies to Raureif: Dunst 0.1.0-alpha.1 on Minecraft 1.21.1

Create works next to all Raureif mods without setup. This is what changes for your machines:

| You use | What to know |
| --- | --- |
| **Water wheels** | [Droughts](droughts.md) never stop them. In a taiga and colder places, [flowing water freezes](ice.md) in winter, and the wheel stops until spring. A campfire, or a Blaze Burner with a blaze, within 8 blocks of the source prevents that. In plains near sea level, it never happens. |
| **Blaze Burners** | With a blaze in it, a burner is a heat source, also without fuel: players near it do not get cold, and water stays liquid. While it burns fuel, it gives off as much [smoke](smoke.md) as a furnace, and twice as much with a blaze cake. |
| **Steam engines** | Most smoke comes from the burners below the boiler: 9 burners give off 9 per minute. In one chunk, that gets close to haze, so a second boiler belongs into another chunk. |
| **Pipes in open water** | They cost no [water](water.md) as long as the chunk has some. Once it is used up, for example in a drought, a pipe takes the sources of a pool away. |
| **Hose Pulleys** | They are endless in water with 10,000 blocks or more. In smaller water, each source that comes back costs one. |

- **To see how the air is,** run `/raureif air` beside your boiler. For the water at a pump or a wheel, it is `/raureif water`.
- **Everything that only turns,** such as crushing wheels, fans and presses, gives off nothing.
- Pack makers can [change all numbers](../packs/machines.md) or switch them off.
