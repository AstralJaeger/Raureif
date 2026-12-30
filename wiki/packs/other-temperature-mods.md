# Hitze next to other temperature mods

[Wiki](../README.md) | Applies to Raureif: Hitze 0.1.0-alpha.1, Raureif: Brücke Cold Sweat 0.1.0-alpha.1 on Minecraft 1.21.1

With `exposure.mode` at `AUTO`, players do not feel the heat and cold of Hitze if one of these mods is installed on the server:

| Mod | ID |
| --- | --- |
| Cold Sweat | `cold_sweat` |
| Tough As Nails | `toughasnails` |
| Homeostatic | `homeostatic` |
| Legendary Survival Overhaul | `legendarysurvivaloverhaul` |
| Survive | `survive` |
| Frostiful, also without Scorchful | `frostiful` |
| Scorchful, also without Frostiful | `scorchful` |
| Frozify | `frozify` |
| TFC Ambiental | `tfcambiental` |
| Thermia for TerraFirmaCraft | `thermia` |

The log says so once at each start. What a player has installed makes no difference.

- **You want the heat and cold of Hitze anyway,** for example because you have turned off the temperature of Tough As Nails and only use its thirst: set `exposure.mode` to `ON`. Hitze then never looks at other mods. If the other mod still has its body temperature, both can harm players for the same reason, and the log warns you at the start.
- **Your temperature mod is not on the list:** Hitze does not know it, and players would feel both. Set `exposure.mode` to `OFF`, and please [report it](https://github.com/AstralJaeger/Raureif/issues) with its ID.
- **A change counts at once,** without a restart. When heat and cold begin, players who are online start at 0%. Others continue where they logged out.

## Raureif: Brücke Cold Sweat

With it, Cold Sweat takes the temperature of Raureif instead of its own for biomes, see [what changes for players](../guide/other-temperature-mods.md#with-cold-sweat). Its part for Serene Seasons does nothing then, so no season counts twice.

**What you set in Cold Sweat on purpose wins.** The Brücke recognises it like this:

| In Cold Sweat | What counts |
| --- | --- |
| A row in `Biome Temperatures` that is not one of its defaults | Your row, all year. This biome has no seasons for players then. |
| A data file for the temperature of a biome, also from another mod | The file, all year. If the biome also has a row in `Biome Temperatures`, remove that row, because Cold Sweat itself prefers it to the file. |
| A temperature for a structure or a whole dimension | That temperature |
| `Biome Temperature Offsets`, and offsets for structures and dimensions | They are added to the temperature of Raureif. |
| A default row that you have removed or left as it is | Raureif |
| Everything else, such as comfort limits, blocks, insulation, shade and depth | Cold Sweat, as always |

- **A default value that you want to keep** looks like one that nobody has touched. Change it a little, for example from 84 to 84.1.
- **Settings from an older version of Cold Sweat** can have defaults of that time, which then count as yours. If a biome has no seasons, look at its row.
- **To change how warm a biome is all year,** with seasons, use [Raureif's own data](biome-temperature.md).
- **If winter is too hard,** lower the comfort limit `Minimum Habitable Temperature` of Cold Sweat. Raureif's degrees stay as they are.

| Server setting | Meaning | Default |
| --- | --- | --- |
| `cold_sweat.temperature` | Cold Sweat takes the temperature of Raureif. If it is off, it uses its own. Players notice a change within seconds, ice within a minute. | `true` |

It is in `raureif_bruecke_cold_sweat-server.toml`. [Server settings](settings.md) explains where that is.

- **A thermometer in an item frame** still shows Cold Sweat's own temperature, without seasons, because each client calculates it alone. The thermometer in your hand or inventory is right.
- **In spring,** ice can melt a little faster than without Cold Sweat.
- **At the border of two biomes,** the temperature changes at once. Cold Sweat alone blends it.
- **High towers cool twice:** by their height above sea level in Raureif, and above the ground in Cold Sweat.
- **Snow in biomes that Cold Sweat thinks are warm,** such as plains, counts as rain for it. In the open, you get wet, which takes away up to 5 °C more.
- **If an update of Cold Sweat 2.4 does not fit,** the Brücke switches itself off, the log says so in one line, and Cold Sweat uses its own temperature. With 2.5 or later, the game does not start and says that the Brücke needs another version.
