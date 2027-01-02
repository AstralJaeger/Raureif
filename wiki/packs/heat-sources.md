# Heat sources

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.3 on Minecraft 1.21.1

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_kern:heat_sources` | Blocks that warm their surroundings | Campfires, furnace, blast furnace, smoker, fire, lava, magma block |

A block with a `lit` state only gives heat while it is lit. All other blocks in the tag always give heat, including machines that show their activity in another way. To add blocks, put a file at `data/raureif_kern/tags/block/heat_sources.json` in a datapack:

```json
{
  "values": ["minecraft:lava_cauldron"]
}
```

## By state

If a machine shows in another way than with `lit` that it is hot, give it an entry in the data map `raureif_kern:heat_sources` instead. [Machines of other mods](machines.md) lists those that Kern brings. Put a file at `data/raureif_kern/data_maps/block/heat_sources.json` in a datapack:

```json
{
  "values": {
    "yourmod:heater": { "state": { "active": "true" } },
    "yourmod:stove": { "state": { "heat": ["low", "high"] } }
  }
}
```

- **All values are texts,** also `"true"`. With a list, one of them is enough. Several states must all fit. Without `state`, the block always gives heat.
- **It also counts on contraptions** of Create, if the [Brücke](../guide/with-create.md#trains-and-other-contraptions) is installed.
- **An entry wins against the tag:** a block with an entry only gives heat in these states.
- **To switch off all blocks of a mod,** use the setting [`heat.ignoredMods`](settings-kern.md). It counts for the tag too, and for [devices](../api/devices.md) that a mod adds with code.
- **For mods that may be missing,** add a load condition, as in the [example for smoke](emissions.md). Otherwise the log has an error for each entry.
- Keys are blocks or block tags. If several entries match a block, only the last one counts. `/reload` applies changes. If a field is misspelled, the log shows an error and the whole file is skipped. If a block does not have such a state, the log says so once, and the block gives no heat.
