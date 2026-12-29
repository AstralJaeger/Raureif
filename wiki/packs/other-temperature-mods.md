# Hitze next to other temperature mods

[Wiki](../README.md) | Applies to Raureif: Hitze 0.1.0-alpha.1 on Minecraft 1.21.1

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
