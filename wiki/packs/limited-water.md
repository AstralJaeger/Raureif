# Water by biome

[Wiki](../README.md) | Applies to Raureif: Wasser 0.1.0-alpha.1 on Minecraft 1.21.1

The [settings](settings-wasser.md) say how much water a usual chunk has. A biome can have more or less of it. Put a file at `data/raureif_wasser/data_maps/worldgen/biome/water.json` in a datapack:

```json
{
  "values": {
    "#c:is_dry/overworld": { "reserve": 0.25, "refill": 0.25, "rain": 0 },
    "minecraft:meadow": { "reserve": 1.5 },
    "yourmod:great_lake": { "endless": true }
  }
}
```

| Field | Meaning | If you leave it out |
| --- | --- | --- |
| `reserve` | Times the usual reserve, from 0 to 100. A chunk always has at least 1. | 1 |
| `refill` | Times as much as usual comes back without rain, from 0 to 100 | 1 |
| `rain` | Times as much as usual comes back in rain, from 0 to 100. It is never less than without rain. | 1, or 0 where nothing ever falls |
| `endless` | `true` makes all water in this biome endless | `false` |

- **Wasser has these entries:** 0.25 for `#c:is_dry/overworld`, 2 for `#c:is_swamp` and `#c:is_jungle`, and endless for `#c:is_ocean` and `#c:is_river`. Biomes of other mods are included if they have these tags. Some [biomes of Terralith](#biomes-of-terralith) have entries of their own.
- Keys are biomes or biome tags. If several entries match a biome, only the last one counts, so put tags first. Packs that load later override earlier ones.
- **What a chunk has** depends on the biome in its middle at y = 64. Only `endless` is asked at the place of the water itself.
- `/reload` applies changes. If a value is invalid or a field is misspelled, the log shows an error and the whole file is skipped.

**Other fluids:** the fluid tag `raureif_wasser:limited` has the fluids that are limited. It only contains water. All others, such as lava, are as in the game. To limit one that forms sources by itself, add both its still and its flowing form. It then shares the reserve of the chunk with water.

## Biomes of Terralith

These biomes of Terralith 2.5.8 did not fit to what a player sees there. The table shows the sources in a full chunk, and how many come back per minute without and with rain, with the default settings. Your own entry for a biome replaces them.

| Biome | Before | Now | Why |
| --- | --- | --- | --- |
| `desert_oasis`, `red_oasis` | 50, 0.25 / 0.25 | 400, 2 / 2 | An oasis has water from the ground |
| `snowy_badlands` | 50, 0.25 / 0.25 | 200, 1 / 10 | It snows there |
| `painted_mountains` | 50, 0.25 / 0.25 | 50, 0.25 / 10 | Dry, but it rains there |
| `brushland`, `shrubland`, `warped_mesa` | 200, 1 / 1 | 50, 0.25 / 0.25 | It never rains there, as in a savanna |
| `siberian_taiga`, `rocky_mountains` | 200, 1 / 1 | 200, 3 / 3 | Nothing falls there, but snow lies there all year, and some of its water reaches the ground |
