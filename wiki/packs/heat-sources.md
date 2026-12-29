# Heat sources

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.1 on Minecraft 1.21.1

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_kern:heat_sources` | Blocks that warm their surroundings | Campfires, furnace, blast furnace, smoker, fire, lava, magma block |

A block with a `lit` state only gives heat while it is lit. All other blocks in the tag always give heat, including machines that show their activity in another way. To add blocks, put a file at `data/raureif_kern/tags/block/heat_sources.json` in a datapack:

```json
{
  "values": ["minecraft:lava_cauldron"]
}
```
