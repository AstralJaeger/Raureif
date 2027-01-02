# Protection of armour

[Wiki](../README.md) | Applies to Raureif: Hitze 0.1.0-alpha.2 on Minecraft 1.21.1

Hitze lets players stand more cold or heat with [linings and leather armour](../guide/clothes.md). To give any other armour protection of its own, put a file at `data/raureif_hitze/data_maps/item/protection.json` in a datapack. Four pieces like these are enough for a blizzard in snowy plains and a heatwave in a desert:

```json
{
  "values": {
    "yourmod:power_helmet": { "cold": 9, "heat": 7 }
  }
}
```

| Field | Meaning | If you leave it out |
| --- | --- | --- |
| `cold` | How many °C lower the temperatures are that the player can stand, from -100 to 100. Below 0, it makes cold worse. | 0 |
| `heat` | How many °C higher they are, from -100 to 100. Below 0, it makes heat worse. | 0 |
| `needs_energy` | With `true`, the piece only protects while it has energy | `false` |

- It counts while the item is worn in one of the four usual armour slots. For other slots, a mod can use [`ComfortRangeEvent`](../api/heat-and-cold.md).
- **Energy** is what the item stores for NeoForge, as most powered suits do. An item without such a store never protects with `needs_energy`. A lining in it needs no energy. The tooltip and `/raureif warmth` say so if a piece has none.
- **Hitze has entries** for the two linings, leather armour and the MekaSuit of Mekanism, whose four pieces have 9 and 7 each and need energy. To switch off all armour of a mod, use the setting [`exposure.ignoredMods`](settings-hitze.md).
- Everything adds up. Without gear, a player stands 0 to 32 °C. Whatever you set, the lower end stays between -100 and 15 °C, and the upper one between 15 and 100 °C.
- To change the two linings or leather armour, use their IDs, such as `raureif_hitze:warm_lining`. That also counts for linings that are in armour already.
- Packs that load later override earlier ones. `/reload` applies changes. If a value is invalid or a field is misspelled, the log shows an error and the whole file is skipped.

**Which armour can have a lining** is in the item tag `raureif_hitze:can_be_lined`. It contains `#c:armors`, and with it all armour in the usual tags. To add an elytra, put a file at `data/raureif_hitze/tags/item/can_be_lined.json`:

```json
{
  "values": ["minecraft:elytra"]
}
```

**To add a lining of your own,** any item will do. Give it values with the data map:

```json
{
  "values": {
    "minecraft:phantom_membrane": { "cold": 2, "heat": 2 }
  }
}
```

Then add a recipe, for example at `data/yourpack/recipe/membrane_lining.json`:

```json
{
  "type": "raureif_hitze:lining",
  "base": { "tag": "raureif_hitze:can_be_lined" },
  "addition": { "item": "minecraft:phantom_membrane" }
}
```

Armour only remembers the ID of its lining, in the data component `raureif_hitze:lining`. If the item or its values are gone, the lining does nothing until they are back, and players can replace it.
