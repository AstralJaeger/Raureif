# Dimensions with seasons

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.3, Raureif: Wetter 0.1.0-alpha.2 on Minecraft 1.21.1

By default, only the Overworld has seasons. To give them to a dimension of another mod or of your pack, add its dimension type to the tag `raureif_kern:has_seasons`, in a datapack at `data/raureif_kern/tags/dimension_type/has_seasons.json`:

```json
{
  "values": [
    "yourpack:sky_islands"
  ]
}
```

The dimension then has the same date as the Overworld, summers and winters, and colder nights. How warm it is depends on its [biomes](biome-temperature.md).

- **It is the type that counts,** not the dimension. All dimensions with the same type get seasons together, so use a type of your own if only one of them should. The type is the value of `type` in the file of the dimension.
- **To take the seasons away from the Overworld,** write the tag again with `"replace": true` and without `minecraft:overworld` and `minecraft:overworld_caves`.
- **`/raureif climate`** says whether the dimension where you stand has seasons.
- **Weather events need a sky:** a type with `has_skylight` and without `has_ceiling`. Most added dimensions also share the rain of the Overworld. They then get no thunderstorms and blizzards of their own, but hail, frosts and heatwaves.
- **Without seasons,** a dimension has the same temperature all year. All crops then grow at 1.0×, which is a third of vanilla speed by default. See [Crop and sapling growth](crop-growth.md#growth-accelerators) to change that.
