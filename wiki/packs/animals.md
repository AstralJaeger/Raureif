# Comfortable animals

[Wiki](../README.md) | Applies to Raureif: Hitze 0.1.0-alpha.1 on Minecraft 1.21.1

Hitze lets every animal that extends the vanilla class `Animal` [grow up sooner in comfort](../guide/animals.md), so animals from other mods work without setup. To change one, put a file at `data/raureif_hitze/data_maps/entity_type/animal_comfort.json` in a datapack:

```json
{
  "values": {
    "minecraft:rabbit": { "comfortable": [-5, 20] },
    "minecraft:wolf": { "exempt": true }
  }
}
```

| Field | Meaning | If you leave it out |
| --- | --- | --- |
| `comfortable` | The animal is comfortable between these two temperatures in °C, by day and below a roof | 10 and 25 |
| `exempt` | `true` leaves the animal as in vanilla everywhere, whatever else the entry says | `false` |

- A roof brings the temperature outside halfway to 15 °C. A heat source brings it to at least 15 °C, but never above what the animal likes.
- Keys are entity types or entity type tags. If several entries match an animal, only the last one counts, so put tags first. Packs that load later override earlier ones.
- `/reload` applies changes. If a value is invalid or a field is misspelled, the log shows an error and the whole file is skipped.
- Bees, and all animals from other mods that extend them, are always left out.
- Animals that do not use the age of the vanilla class are not affected.
