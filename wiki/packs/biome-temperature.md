# Biome temperature

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.1 on Minecraft 1.21.1

Every biome has a yearly average temperature, and the seasons move it up and down by up to 13 °C. The average comes from the vanilla temperature of the biome (20 × that value - 5), so biomes from other mods work without setup. To change one, put a file at `data/raureif_kern/data_maps/worldgen/biome/climate.json` in a datapack:

```json
{
  "values": {
    "#minecraft:is_savanna": { "temperature": 30 },
    "minecraft:plains": { "temperature": 18 }
  }
}
```

- `temperature` is the yearly average by day in °C, from -100 to 100, at y = 80 or below. For example, 18 for plains means 31 °C in the middle of summer and 5 °C in the middle of winter. Nights are 6 °C colder.
- In dimensions without seasons, the value applies all year, by day and at night. Altitude cooling applies there too.
- Keys are biomes or biome tags. If several entries match a biome, the last one counts, so put tags first. Packs that load later override earlier ones.
- `/reload` applies changes. If a value is invalid, the log shows an error and the whole file is skipped. A misspelled biome logs an error and only skips that entry. A misspelled tag is ignored without a message.
- To check a value, stand in the biome, away from its border, and run `/raureif climate`. It shows the temperature right now, followed by the value of the biome. Date, time and height do not matter for the second number. The command needs operator rights or cheats.
- With Wetter, it also decides [how well crops grow](../guide/farming.md) there, and when it [snows instead of rains](../guide/rain-and-snow.md).
- Kern itself has entries for the biome `minecraft:the_void`, with 11, so that it is as warm as plains, and for [some odd biomes](#biomes-that-kern-corrects). Your own entry replaces them.
- Only Raureif uses this value. It also decides where [water freezes](../guide/ice.md), but not whether a biome has rain at all.

## Biomes that Kern corrects

The temperature of a few biomes does not fit to their name and look. In vanilla that hardly matters, but with Raureif it decides about snow, crops and how you feel. These are the yearly averages in °C. The values for Terralith are made for version 2.5.8, and do nothing if it is not installed.

| Biome | Without Kern's entry | With it | Why |
| --- | --- | --- | --- |
| `minecraft:warm_ocean`, `terralith:deep_warm_ocean`, `terralith:warm_river` | 5 | 20 | Corals and warm water, but it snowed there in winter |
| `minecraft:lukewarm_ocean`, `minecraft:deep_lukewarm_ocean` | 5 | 12 | Next to jungles and savannas |
| `minecraft:mangrove_swamp` | 11 | 20 | A tropical swamp, but it snowed there in winter |
| `minecraft:deep_frozen_ocean` | 5 | -5 | As cold as the frozen ocean around it |
| `terralith:basalt_cliffs` | 5 | 20 | A coast in warm regions |
| `terralith:granite_cliffs` | 3 | 20 | The same |
| `terralith:hot_shrubland` | 11 | 20 | It was colder than the usual shrubland |
| `terralith:ashen_savanna`, `savanna_badlands`, `savanna_slopes`, and only with Terralith `minecraft:savanna_plateau` | 15 | 19 | Frost without snow, see below |
| `terralith:fractured_savanna` | 17 | 19 | The same |
| `minecraft:windswept_savanna`, only with Terralith | 35 | 19 | Terralith makes all other savannas milder, but not this one |
| `terralith:skylands_spring`, `skylands_autumn` | 5 | 19 | These islands float at about y = 200 to 280, where it is 8 to 12 °C colder. Up there, it is now like in plains or a forest, and on the ground below it is warmer. |
| `terralith:skylands_summer` | 5 | 26 | The same at about y = 160 to 200, so about 19 on the islands |

**If Terralith is a datapack** and not in the `mods` folder, Kern does not see it, and the two savannas of vanilla keep 15 and 35. All other values still apply. To correct these two as well, add this to a datapack of your own:

```json
{
  "values": {
    "minecraft:savanna_plateau": { "temperature": 19 },
    "minecraft:windswept_savanna": { "temperature": 19 }
  }
}
```

All other biomes of Terralith keep the value from their own temperature. [Wasser also corrects how much water some of them have](limited-water.md#biomes-of-terralith).

**Cold, but it never snows:** in some biomes, nothing ever falls. Kern follows one rule there, so that nobody freezes without a sign:

- **Without snow on the ground,** such as in savannas and shrubland, the average is at least 19 in all Overworld biomes of vanilla and Terralith. Only the void is as cold as plains. So it is never below 0 °C at y = 80 or lower, except in a frost of Wetter, which has a warning.
- **Siberian taiga** (-2.4) and **rocky mountains** (1) stay cold. The world generator puts snow and ice there that never melts, so everybody can see it. [Blizzards](../guide/blizzards.md) have no effect there, so the cold never costs health.

**What these values cannot change:**

- **High mountains:** above y = 80, it gets 1 °C colder every 16 blocks. In vanilla, and also with Tectonic, the snow line depends on the biome, and with Tectonic it is 128 blocks higher. So with Raureif, high ground is colder than its look: at y = 240, plains have a yearly average of 1 °C. Snow falls there for half of the year and lies on the ground, so you can see it. But on a high savanna or desert mountain where nothing ever falls, there can be frost without snow. The setting `altitudeCooling` turns the cooling off.
- **Rivers and beaches:** vanilla has only one river for all regions without snow, with 5 °C. So a river through a desert is cool, and it can snow on it in winter. Terralith has its own river for hot regions.
