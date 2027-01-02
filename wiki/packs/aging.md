# Blocks that age

[Wiki](../README.md) | Applies to Raureif: Zeit 0.1.0-alpha.2 on Minecraft 1.21.1

Zeit only lets blocks age that have an entry. To add those of another mod, put a file at `data/raureif_zeit/data_maps/block/aging.json` in a datapack:

```json
{
  "values": {
    "yourmod:limestone_bricks": { "mossy": "yourmod:mossy_limestone_bricks" },
    "othermod:tiles": {
      "neoforge:conditions": [ { "type": "neoforge:mod_loaded", "modid": "othermod" } ],
      "mossy": "othermod:mossy_tiles",
      "cracked": "othermod:cracked_tiles"
    }
  }
}
```

| Field | Meaning | If you leave it out |
| --- | --- | --- |
| `mossy` | The block that it turns into where it is damp | It never turns mossy |
| `cracked` | The block that it turns into in frost and great heat | It never cracks |

- **Zeit has entries for all 13 mossy and cracked blocks of the game.** Stairs, slabs and walls have entries of their own.
- **Only the look may change.** Zeit compares both blocks in all their states: shape, light, redstone, hardness, resistance, properties such as facing and water, and more. If something is different, or if one of them has a block entity, the entry has no effect, and the log says why. Hardness and resistance may differ by a factor of 2. So facades, framed blocks and machines can never age. Blocks that fall and ores are never accepted. What a block drops and its tags are not compared, so make sure that both have the same tags for tools, and for walls also `minecraft:walls`.
- **Each block ages once.** A block that something turns into cannot have an entry of its own, and only one block can turn into it.
- **To stop a block from aging,** list it under `remove`: `{ "values": {}, "remove": ["minecraft:nether_bricks"] }`.
- `/reload` applies changes. If a field is misspelled, the log shows an error and the whole file is skipped.

## Damp blocks

Stones age more often beside blocks with the tag `raureif_zeit:damp`. It contains soil, leaves, flowers, grass, crops, vines and other plants. Water always counts.

## Machines

Nothing ages close to a block with a block entity that belongs to another mod, because its structure could need exactly these stones. If that is not so for a machine, add it to the tag `raureif_zeit:harmless_machines`. It contains the devices of Raureif: Glut, Raureif: Strom and Raureif: Brücke Create, and the station of Raureif: Warte.

## Blocks that keep others new

Nothing ages that touches a block with the tag `raureif_zeit:keeps_new`. It contains pistons, observers, dispensers and droppers. Lava always counts. Only the six blocks right beside it are kept, so this does not protect a larger structure. Honeycomb does.
