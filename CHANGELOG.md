# Changelog

Each release has a heading `## <module> <version>`, which the release workflow uses for the release notes.

## kern 0.1.0-alpha.1

- The world has a calendar with four seasons of 12 days. It pauses while no player is online.
- Every position has a temperature based on biome, season, time of day and altitude. It has no effect on gameplay yet.
- Operators can use `/raureif season`, `/raureif season set <season> [day]` and `/raureif climate [pos]`.
- Kern can tell other mods whether a position is sheltered and whether a heat source is nearby. Glass counts as shelter. Fire, lava, magma blocks and lit campfires and furnaces count as heat sources. This has no effect on gameplay yet.
- Pack makers can choose the heat sources with the block tag `raureif_kern:heat_sources`.
- Pack makers can set the temperature of any biome in °C with the data map `raureif_kern:climate`. All other biomes keep their vanilla temperature.
- Servers can turn off the cooling at high altitude with the setting `altitudeCooling`, for example in skyblock worlds.
- The screen shows the season and day at the top left. To hide or move the line, open Mods in the pause menu, select Raureif: Kern and click Config.
- Raureif switches itself off if Serene Seasons, Homeostatic Seasons or Ecliptic Seasons is also installed, and asks you to uninstall one of the two. The game still starts and the date of the world is kept.
- Kern must be installed on both the server and every client. Players without it cannot join, and players with it cannot join servers without it.

## bom 0.1.0-alpha.1

- First version, with Kern and its API.
