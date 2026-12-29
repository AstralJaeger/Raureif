# Resting hives

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.1 on Minecraft 1.21.1

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_wetter:resting_hives` | Hives whose bees rest while nights freeze | Bee nest, beehive |

To change it, put a file at `data/raureif_wetter/tags/block/resting_hives.json` in a datapack. Hives from other mods only work here if they release their bees with the code of the vanilla hive. Mods with their own hives, such as Productive Bees, keep working as before. Bees that belong to a hive outside the tag never rest.

When bees rest follows from the [biome temperature](biome-temperature.md). For example, bees never rest in a biome with a yearly average of 19 or more.
