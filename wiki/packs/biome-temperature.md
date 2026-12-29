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
- Kern itself has an entry for the biome `minecraft:the_void`, with 11, so that it is as warm as plains. Your own entry replaces it.
- Only Raureif uses this value. It also decides where [water freezes](../guide/ice.md), but not whether a biome has rain at all.
