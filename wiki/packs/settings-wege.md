# Settings of Wege

[Wiki](../README.md) | Applies to Raureif: Wege 0.1.0-alpha.1 on Minecraft 1.21.1

The settings are in `config/raureif_wege-common.toml`, not in a file that ends with `-server`. They only count for land that nobody has seen yet, so change them before you create a world. A file in the `serverconfig` folder of a world has no effect.

| Setting | Meaning | Default |
| --- | --- | --- |
| `remains.enabled` | New land has [remains of ancient roads](../guide/ancient-roads.md) | `true` |
| `signs.enabled` | Some of them have a sign | `true` |

Everything else is in datapacks. Remains are ordinary structures of the game.

## How many there are

The file `data/raureif_wege/worldgen/structure_set/remains.json` decides how often the game tries to place one. This is the default:

```json
{
  "structures": [
    { "structure": "raureif_wege:remain", "weight": 1 }
  ],
  "placement": {
    "type": "minecraft:random_spread",
    "spacing": 20,
    "separation": 8,
    "salt": 1938205517
  }
}
```

With `spacing` 20, there is one try for each 20 × 20 chunks. A bit more than half of those on land find a place, which is about 6 remains per 1,000 × 1,000 blocks. With 40, there are a quarter as many remains.

## Where they are, and how they look

| Tag | Meaning |
| --- | --- |
| `tags/worldgen/biome/has_remains` | Biomes with remains, all of the Overworld by default. A dimension of another mod can have them too if it is made of noises and has no roof as the Nether does. |
| `tags/worldgen/biome/sandstone_remains` | Biomes where they are made of sandstone |
| `tags/block/ground` | Blocks that a path can take the place of. On anything else, there is a gap. |

## What signs point to

Signs point to the nearest structure with the tag `raureif_wege:signposted`, up to 1,500 blocks away. By default, that is `#minecraft:village`, which many mods with villages add theirs to. To add the town of another mod, put this into `data/raureif_wege/tags/worldgen/structure/signposted.json`:

```json
{
  "values": [
    { "id": "yourmod:town", "required": false }
  ]
}
```

- **Its name:** only the villages of the game have names of their own, such as "Desert Village". For all others, the sign says "Village". Tell us if a common mod is missing.
- **Only structures with `minecraft:random_spread` count,** as those of the game. For other kinds of placement, nobody can say for sure where they will be, so no sign points to them. The same is true for one with an exclusion zone around such a set.
- **Signs are only as right as your datapacks.** If you change villages later, old signs still point to where they would have been.

## Good to know

- **Performance:** the server plans a remain on the threads that make chunks, not on its main one. That takes about 4 ms of computing time for each, and about 13 ms next to Terralith and Tectonic, where single ones take up to 60 ms. Spread over all new chunks, it is less than 0.02 ms for each.
- **Wege works alone.** It does not need Kern, and works next to other season mods.
- **Weite, Terralith and Tectonic** need no setup. Remains follow the land as it is.
- **If you remove Wege,** the log names its structures as unknown when old chunks are loaded. That does no harm.
