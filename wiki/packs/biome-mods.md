# Weite and other biome mods

[Wiki](../README.md) | Applies to Raureif: Weite 0.1.0-alpha.1 on Minecraft 1.21.1

Weite finds out by itself which noises a world uses for its climate and its mountains, and makes those larger. So it works with mods and datapacks that it does not know, as long as they use the biome system of the game. Their biomes keep their share, only over larger areas.

| Mod | Next to Weite |
| --- | --- |
| Terralith | Works without setup. Kern and Wasser correct the [temperature](biome-temperature.md#biomes-that-kern-corrects) and the [water](limited-water.md#biomes-of-terralith) of some of its biomes. |
| Tectonic | Works without setup. Leave its own scales alone, see below. |
| Lithostitched | Works. Biomes that other mods place in regions of Lithostitched keep the size of these regions. |
| TerraBlender, and biome mods that need it | Works better with larger regions, see below |
| C2ME | Works without setup |
| Mods with a biome system of their own | Their biomes keep their usual size |

Very rare biomes are left to chance: there are fewer, but larger areas, so a rare biome of Terralith may be far away in one world and close in another.

## Tectonic

Tectonic has scales of its own in `config/tectonic.json`: `temperature_scale`, `vegetation_scale`, `erosion_scale`, `continents_scale` and `ridge_scale`. A smaller number means larger areas.

- **With Weite,** leave them at their defaults. Otherwise both multiply.
- **Without Weite,** you can get almost the same with them. For climate zones that are three times as large, set the first two to a third of their defaults before you create a world, and for mountain areas and continents that are twice as large, the next two to half of theirs. But the file counts for all worlds, and if somebody changes it later, new land does not fit to the old.
- Its preset `large_biomes` makes climate zones about four times as large.

## TerraBlender

TerraBlender divides the world into regions of about 500 blocks, and in each one, one biome mod decides. These regions stay small, so they cut large climate zones into pieces. Make them larger in `config/terrablender.toml` before you create a world:

```toml
[general]
overworld_region_size = 5
```

The default is 3. Each step doubles the length of a region, so 5 fits to a factor of 3 or 4, and 4 to a factor of 2.

Like the scales of Tectonic, this counts for all worlds. Do not change it in a world that exists.
