# Bone meal in cold and heat

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.3 on Minecraft 1.21.1

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_wetter:crops` | Crops that refuse bone meal where it is too cold or too hot for them | `#minecraft:bee_growables` (all vanilla crops, sweet berries and glow berries), cocoa |

Blocks that extend the vanilla crop class count as well, even if they are not in the tag. To add others, put a file at `data/raureif_wetter/tags/block/crops.json` in a datapack.

A crop refuses bone meal where it would not grow because of the temperature: outside of its range `grows`, unless a roof or a heat source makes up for it. Glow berries consist of two blocks, `minecraft:cave_vines` and `minecraft:cave_vines_plant`, which need an entry each.

The tag has no influence on how fast a plant grows. Fertilisers from other mods follow the rule if they fire NeoForge's `BonemealEvent`, as bone meal does. Bees grow crops without asking for this rule, but they rest while nights freeze. In hot biomes and from heated hives, they can still grow crops where it is too cold or too hot.
