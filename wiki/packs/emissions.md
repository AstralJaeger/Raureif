# Machines that give off smoke

[Wiki](../README.md) | Applies to Raureif: Dunst 0.1.0-alpha.1 on Minecraft 1.21.1

Dunst looks once a minute at the block entities of each loaded chunk. Whether one burns depends on its block and on the state of the block. Put a file at `data/raureif_dunst/data_maps/block/emissions.json` in a datapack:

```json
{
  "values": {
    "yourmod:coal_generator": { "smoke": 2, "state": { "active": "true" } },
    "yourmod:electric_furnace": { "smoke": 0 },
    "othermod:burner": {
      "neoforge:conditions": [ { "type": "neoforge:mod_loaded", "modid": "othermod" } ],
      "smoke": 4,
      "state": { "heat": "high" }
    }
  }
}
```

| Field | Meaning | If you leave it out |
| --- | --- | --- |
| `smoke` | Smoke per minute while it burns, from 0 to 1000. A furnace gives off 1. | Must be there |
| `state` | States that the block must have to burn. All values are texts, also `"true"`. | It always burns |

- **Dunst has these entries:** `minecraft:furnace` 1, `minecraft:blast_furnace` and `minecraft:smoker` 2, `minecraft:campfire` and `minecraft:soul_campfire` 0.2, and `enderio:stirling_generator` 2.
- **Without an entry,** a machine of another mod gives off 1 if its block entity extends the furnace of the game and its state `lit` is true. If it runs on electricity, give it `"smoke": 0`. All others give off nothing.
- **To find out what is missing,** let the machines run and use `/raureif air sources` as an operator. It lists machines in the chunk that seem to run and have no entry. Not all of them burn something: many electric machines have the state `lit` or `active` too.
- **Machines that run on electricity** should give off nothing.
- **Some machines never show that they burn,** such as the Furnator of Powah. Others do not show whether they burn or use electricity, such as those of Iron Furnaces. Their mods need the [API](../api/air.md).
- **Less than about 0.8 per minute** in a whole chunk makes no difference.
- **Only blocks with a block entity count.** An entry for any other block, such as magma, has no effect.
- **For mods that may be missing,** add the condition as above. Otherwise the log has an error for each entry.
- Keys are blocks or block tags. If several entries match a block, only the last one counts. `/reload` applies changes. If a value is invalid or a field is misspelled, the log shows an error and the whole file is skipped. If a block does not have such a state, the log says so, and it gives off nothing.

**Crops that do not mind acid rain:** put them into the block tag `raureif_dunst:acid_resistant`. It is empty at first.

**Broken machines:** Dunst never calls code of a machine, it only reads its block. If even that fails, the log says so once and names the block, or its class if the block is unknown. Dunst then skips all of its kind until the game is restarted.
