# Other season mods

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2, Raureif: Wetter 0.1.0-alpha.1, Raureif: Hitze 0.1.0-alpha.1, Raureif: Wasser 0.1.0-alpha.1, Raureif: Dunst 0.1.0-alpha.2, Raureif: Zeit 0.1.0-alpha.1 on Minecraft 1.21.1

**Incompatible with Serene Seasons, Homeostatic Seasons and Ecliptic Seasons.** Running them side by side is not supported: next to one of them, all Raureif mods except Weite and Wege switch themselves off. Raureif knows them by these IDs:

- Serene Seasons (`sereneseasons`)
- Homeostatic Seasons (`homeostaticseasons`)
- Ecliptic Seasons (`eclipticseasons`)

**What to do:** uninstall the other season mod, or all Raureif mods except Weite and Wege. **Keep Weite** if your world was created with it: without it, new land would no longer [fit to the old](larger-biomes.md). Both stay on in any case, because they have nothing to do with seasons.

The game still starts, but Raureif has no effect. A warning before the main menu says so, unless NeoForge's load warnings are turned off. Operators and the owner of a singleplayer world also see it in the chat when they join, and servers write it to the log. Any player can type `/raureif` to see the reason.

Your worlds stay safe. Once the other mod is gone, the calendar continues from the date where it stopped. On a server, only the mods installed there count.

Raureif does not recognise any other season mod and would run alongside it, so you would have two kinds of seasons at once. If you find one, please [report it](https://github.com/AstralJaeger/Raureif/issues).
