# Settings of Weite

[Wiki](../README.md) | Applies to Raureif: Weite 0.1.0-alpha.1 on Minecraft 1.21.1

The settings are in `config/raureif_weite-common.toml`, not in a file that ends with `-server`. The game creates it when it starts for the first time, so in the main menu, you can change it before there is a world. A server creates its world at the same start, with the defaults. So put the file into `config` before you start a new server for the first time, or delete the new world after you have changed the file. A file in the `serverconfig` folder of a world has no effect.

**`size` and `start` only count when a world is created.** The world then remembers them in `data/raureif_weite.dat`. Afterwards, no setting changes its land.

| Setting | Meaning | Default |
| --- | --- | --- |
| `size.climate` | How many times as long and wide as usual [climate zones](../guide/larger-biomes.md) are, from 1 to 4 | `3.0` |
| `size.mountains` | The same for areas with mountains and for plains | `2.0` |
| `size.continents` | The same for continents and oceans | `2.0` |
| `size.dimensions` | IDs of the dimensions in which this is so. All others stay as usual. | `["minecraft:overworld"]` |
| `start.mild` | A new world that would begin in the sea, on a small island, or with too little mild land within 500 blocks begins at the nearest place on mild land | `true` |
| `search.limit` | Where the game gives up long searches: `LARGER_WORLDS` is only in dimensions that are larger, `ALWAYS` is everywhere, and `NEVER` is as in the normal game | `"LARGER_WORLDS"` |
| `search.maxSeconds` | After how many seconds, from 1 to 600. Searches soon after each other share the time: after a long one, the next ones only get a tenth of it each, and together they take at most twice the time. Every two seconds give back one. A villager or a chest whose search ends too early has no map for good. Keep it below 30, or a server can stop itself. | `20` |

## Which size fits

| You want | `climate` | `mountains` | `continents` |
| --- | --- | --- | --- |
| **Large continents.** Long journeys on wide land, and wide oceans that take long to cross. The default. | 3 | 2 | 2 |
| **Familiar coasts.** Large climate zones and wide mountain areas, but the sea stays close. | 3 | 3 | 1 |
| **Only the climate.** Land and sea are exactly as with the same seed without Weite, but it is farther to the desert and the snow. Single biomes grow less than with the default. | 3 | 1 | 1 |
| **A world for aircraft and ships.** Everything is far away, also across the sea. | 3 | 3 | 3 |
| **As in the world type Large Biomes** | 4 | 4 | 4 |
| **A little more room** | 2 | 2 | 1 |

Numbers in between are possible, such as `2.5`. With the default, the area of a single biome is about six times as large. It is not nine times, because rivers, coasts and valleys still divide it.

## Good to know

- **Structures** are as frequent as usual in their biome. Those of rare biomes are farther away: with a climate of 3, a desert temple is about 9,000 blocks from the start instead of 4,000. If a pack needs one early, for example for a quest, choose a smaller factor.
- **Long searches:** the server stands still while the game looks for a structure, also when a villager offers a map. Without a limit, that took more than a minute in tests, and a dedicated server stops itself after 60 seconds (`max-tick-time` in `server.properties`). In packs with many biome mods, this also happens in worlds of usual size, where `ALWAYS` helps.
- **The start** is never moved if another mod or the pack has chosen one. To keep the start away from some biomes, add them to the biome tag `raureif_weite:no_start`.
- **Superflat worlds** have no climate zones, so nothing changes. The world type Large Biomes is already larger and stays as it is.
- **The Nether and dimensions of other mods** stay as usual. You can add their ID to `size.dimensions`. This works if the dimension is made of noises like the Overworld. The Nether has no mountain areas or continents, so only its climate zones grow. The End has no climate.
- **`/raureif biomes`** shows operators the size of the world, and whether something went wrong. If Weite cannot change what it needs, for example because another mod has changed the same place of the game, a new world gets the usual size for good. The log and the command say so, and operators see a message when they join.
- **If the log says that new land does not fit to the old,** stop the server and undo the last change of mods. The world itself is fine, and continues as before once the cause is gone.
- **If `raureif_weite.dat` cannot be read,** the server does not start, because it would make land that does not fit. Replace the file with a copy of `raureif_weite.dat_old` next to it, or take it from a backup of the world.
- **Next to another season mod,** Weite stays on, unlike most Raureif mods. Otherwise the land would change.
- **Weite works alone.** It does not need Kern.
- **Performance:** new chunks take as long as without Weite.

Other biome mods, Tectonic and TerraBlender have [their own page](biome-mods.md).
