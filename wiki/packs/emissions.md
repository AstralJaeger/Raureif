# Machines that give off smoke

[Wiki](../README.md) | Applies to Raureif: Dunst 0.1.0-alpha.2 on Minecraft 1.21.1

Dunst looks once a minute at the block entities of each loaded chunk. Whether one burns depends on its block, on the state of the block and, if an entry asks for them, on its saved data. [Machines of other mods](machines.md) lists all entries that Raureif brings. To add or change one, put a file at `data/raureif_dunst/data_maps/block/emissions.json` in a datapack:

```json
{
  "values": {
    "yourmod:coal_generator": { "smoke": 2, "state": { "active": "true" } },
    "yourmod:electric_furnace": { "smoke": 0 },
    "othermod:burner": {
      "neoforge:conditions": [ { "type": "neoforge:mod_loaded", "modid": "othermod" } ],
      "smoke": 4,
      "state": { "heat": ["high", "very_high"] }
    }
  }
}
```

| Field | Meaning | If you leave it out |
| --- | --- | --- |
| `smoke` | Smoke per minute while it burns, from 0 to 1000. A furnace gives off 1. | Must be there |
| `state` | States that the block must have to burn. All values are texts, also `"true"`. With a list, one of them is enough. | Any state will do |
| `data` | What the machine must have in its saved data, [see below](#saved-data) | Dunst does not ask for them |

- **To find out what is missing,** let the machines run and use `/raureif air sources` as an operator. It lists machines in the chunk that seem to run and have no entry. Not all of them burn something: many electric machines have the state `lit` or `active` too.
- **Without an entry,** a machine of another mod gives off 1 if its block entity extends the furnace of the game and its state `lit` is true. If it runs on electricity, give it `"smoke": 0`. All others give off nothing.
- **To switch off all machines of a mod,** use the setting [`smoke.ignoredMods`](settings-dunst.md).
- **Less than about 0.8 per minute** in a whole chunk makes no difference.
- **Only blocks with a block entity count.** An entry for any other block, such as magma, has no effect.
- **For mods that may be missing,** add the condition as above. Otherwise the log has an error for each entry.
- Keys are blocks or block tags. If several entries match a block, only the last one counts. `/reload` applies changes. If a value is invalid or a field is misspelled, the log shows an error and the whole file is skipped. If a block does not have such a state, the log says so once, and the block gives off nothing at all.

## Several cases

A machine that gives off more or less smoke needs several cases. Dunst takes the first one that fits, and nothing if none does:

```json
{
  "values": {
    "yourmod:boiler": {
      "cases": [
        { "smoke": 4, "state": { "heat": "high" } },
        { "smoke": 1, "state": { "heat": ["low", "medium"] } }
      ]
    }
  }
}
```

## Saved data

Some machines do not show by their block that they burn. Then an entry can ask for what the machine saves with the world:

```json
{
  "values": {
    "yourmod:generator": {
      "smoke": 2,
      "state": { "lit": "true" },
      "data": { "BurnTime": true, "tank.id": "yourmod:oil" }
    }
  }
}
```

- **To see what a machine saves,** look at it while it runs, and once more while it does not, with `/data get block <pos>`. The names in `data` are paths as in that command, such as `Items[{Slot:1b}].id`.
- **`true`** means that the value is there and is not 0, empty or false. **`false`** is the opposite. **A text** must be exactly the same, without the quotes. All of them must fit.
- **Each machine is asked at most once a minute,** and only if its state fits to a case that asks for data. So `/raureif air` can show such a machine up to a minute late. Always name the states that you know: a machine that is not `lit` is then never asked.
- **Dunst only reads.** It never changes a machine. For 500 machines of the mods in our list, this takes about 3 thousandths of a second per minute.
- **If the data do not have the name,** the log says so once for the block, and the machine gives off nothing until it is there. This only counts for a plain name such as `BurnTime`, as mods often leave out what is empty. A longer path that is not there counts as `false`.
- **If a machine fails to save,** the log says so once and names the block. Dunst then skips all of its kind until the game is restarted. The same is true if its block cannot be read.

A mod can also give off smoke by itself with the [API](../api/air.md).

## Furnaces that electricity heats

Blocks in the block tag `raureif_dunst:electric_heaters` keep a furnace beside them lit without fuel. While such a block runs, the furnaces of the game that touch it give off nothing, also if there is fuel in them. The tag contains the External Heater of Immersive Engineering. A heater runs while its state `active`, `lit` or a similar one is true, or always if it has none.

## Crops that do not mind acid rain

Put them into the block tag `raureif_dunst:acid_resistant`. It is empty at first.
