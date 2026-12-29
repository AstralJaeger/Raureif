# Water that stays liquid

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.1 on Minecraft 1.21.1

| Tag | Meaning | Default |
| --- | --- | --- |
| Block tag `raureif_wetter:keeps_water_liquid` | Water does not freeze next to these blocks, also diagonally | Sugar cane, frogspawn |
| Biome tag `raureif_wetter:water_stays_liquid` | Biomes where water never freezes | All oceans except frozen ones |

For example, this file at `data/raureif_wetter/tags/block/keeps_water_liquid.json` in a datapack protects the water at a pump:

```json
{
  "values": ["yourmod:pump"]
}
```

With the setting `snow.iceDistance`, water stays liquid around everything with a block entity. Heat sources come from the tag [`raureif_kern:heat_sources`](heat-sources.md).

Wetter stores in each chunk which ice it has made. It forgets ice that anything else replaces, and all ice of a chunk that was saved while Raureif was switched off. Forgotten ice stays until a player breaks it, except in the surface of deeper water.

Each chunk also stores until when its snow and ice are up to date, and each dimension stores when it was night and when it rained in the last 144 days. If this is missing or damaged, Wetter uses the weather that it would have planned from the seed.
