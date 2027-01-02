# Crop and sapling growth

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.3 on Minecraft 1.21.1

Every plant that uses NeoForge's `CropGrowEvent` follows the temperature, so most crops from other mods work without setup. So does every sapling that extends the vanilla sapling or is in the block tag `#minecraft:saplings`, if it uses NeoForge's `BlockGrowFeatureEvent`. All of them, also those of vanilla, like the same temperatures. To change a plant, put a file at `data/raureif_wetter/data_maps/block/crop_growth.json` in a datapack:

```json
{
  "values": {
    "minecraft:spruce_sapling": { "grows": [-5, 35], "best": [4, 12] },
    "minecraft:melon_stem": { "grows": [12, 55], "best": [24, 34] },
    "minecraft:cactus": { "exempt": true }
  }
}
```

Here the spruce loves the cold, melons love the heat, and the cactus grows as in vanilla.

| Field | Meaning | If you leave it out |
| --- | --- | --- |
| `grows` | The plant only grows between these two temperatures in °C, by day | 6 and 44 |
| `best` | Between these two, it grows fastest. They must lie within `grows`. | 10 and 14 |
| `speed` | Multiplies its speed everywhere, from 0 to 100 | 1 |
| `exempt` | `true` makes the plant grow as in vanilla everywhere, whatever else the entry says | `false` |

- If you only set one of the two ranges and the usual values of the other do not fit, they move as little as possible.
- At its best temperatures, a plant grows at 1.5 times its `speed`. 1 is a third of vanilla speed. Nothing can grow faster than in vanilla.
- Below a roof, a crop never gets more than 1.0 times its `speed` from the milder temperature. With a heat source, it gets at least that much if it is colder than `best`, and with a [device that cools](../api/devices.md) if it is too hot. For cactus, chorus, kelp and vines, roof and heat are measured from the block above the plant, or below it for vines that hang down.
- Saplings never fall below 0.25 times their `speed`.
- In dimensions without seasons, only `speed` and `exempt` count.
- Keys are blocks or block tags, such as `#minecraft:crops`. If several entries match a block, only the last one counts, so put tags first. Packs that load later override earlier ones.
- `/reload` applies changes. If a value is invalid or a field is misspelled, the log shows an error and the whole file is skipped.
- To check an entry, stand in the plant and run `/raureif growth`. It then uses the temperatures of that plant. This does not work for saplings.
- If another mod forces a crop to grow or not to grow through the same event, that decision stays.

## Greenhouse glass

Blocks in the tag `raureif_kern:greenhouse_glass` are a better roof for crops. It contains the glass of [Raureif: Glut](../guide/heaters-and-coolers.md#greenhouses). To add another one, put a file at `data/raureif_kern/tags/block/greenhouse_glass.json` in a datapack:

```json
{
  "values": ["yourmod:greenhouse_glass"]
}
```

- **With what it needs, a crop grows at 1.5 times its `speed` or more,** in every season. In the cold and in mild weather, that is a heat source. Where it is so hot that shade is not enough, it is a [device that cools](../api/devices.md).
- **With nothing else, it is like any other roof,** but it also keeps out a frost.
- Only the highest block above a crop counts. So below a tree or a second roof, it is an ordinary roof.

## Growth accelerators

Blocks and items of other mods that speed up growth mostly give a plant more random ticks. Each of them then goes through the same rules: at 24 °C, only about one in three of these ticks lets the plant grow. So an accelerator still makes crops as many times faster as before, but from a slower start, and it does nothing where it is too cold or too hot. There is no setting for accelerators alone, because the game does not say where a tick comes from.

- **To make everything faster,** lower `growth.slowdown` in the [settings](settings-wetter.md). With 1.5 instead of 3, all crops and saplings take half as long, with and without an accelerator. With 1, they grow at vanilla speed at 24 °C.
- **To make one plant faster,** raise its `speed` in the data map above.
- **Accelerators that work like bone meal** are not slowed down. They only fail where a crop refuses [bone meal](bone-meal.md).
- **Machines that grow plants on their own,** such as a Garden Cloche, keep their full speed.
