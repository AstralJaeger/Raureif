# Advancements and quests

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2, Raureif: Wetter 0.1.0-alpha.3, Raureif: Hitze 0.1.0-alpha.2, Raureif: Wasser 0.1.0-alpha.2, Raureif: Dunst 0.1.0-alpha.2, Raureif: Zeit 0.1.0-alpha.2, Raureif: Warte 0.1.0-alpha.1 on Minecraft 1.21.1

Quest mods can use these advancements, and your own ones can use the same triggers. All IDs begin with the mod, such as `raureif_kern:raureif/spring`:

| Mod | Advancements |
| --- | --- |
| `raureif_kern` | `raureif/root`, `raureif/spring`, `raureif/summer`, `raureif/fall`, `raureif/winter` |
| `raureif_wetter` | `raureif/hail`, `raureif/late_frost`, `raureif/early_frost`, `raureif/heatwave`, `raureif/blizzard`, `raureif/thunderstorm`, `raureif/greenhouse` |
| `raureif_hitze` | `raureif/animals`, `raureif/linings`, and `raureif/campfire` together with Wetter |
| `raureif_glut` | `raureif/heater`, `raureif/cooler`, `raureif/greenhouse_glass`, `raureif/rain_reservoir` |
| `raureif_strom` | `raureif/electric_heater`, `raureif/air_conditioner` |
| `raureif_warte` | `raureif/weather_station`, `raureif/barometer` |
| `raureif_wasser` | `raureif/last_drop`, `raureif/rain_at_last` |
| `raureif_dunst` | `raureif/sour_weather`, `raureif/breathe_again` |
| `raureif_zeit` | `raureif/tooth_of_time`, `raureif/forever_young` |
| `raureif_bruecke_create` | `raureif/friction_heater`, `raureif/mechanical_cooler` |

- **Chat:** only greenhouse, animals, linings, campfire and those of Glut, Strom, Warte and Brücke Create are announced to everybody, because all players get a season at once. The game rule `announceAdvancements` turns that off too.
- **In a world that is older than these advancements,** players get the current season when they join, and the others when they come.
- **To have no tab,** use a datapack with only this `pack.mcmeta`. The triggers and the recipe book stay as they are:

```json
{
  "pack": {
    "description": "Raureif without a tab",
    "pack_format": 48
  },
  "filter": {
    "block": [
      {
        "namespace": "raureif_.*",
        "path": "advancement/raureif/.*"
      }
    ]
  }
}
```

It removes all of them. If you want to keep some, also keep `raureif_kern:raureif/root`, or the log shows an error with those that have lost their parent.

**The triggers** work in every advancement of a datapack. A condition that you leave out does not matter, so without any conditions, a trigger always counts. If a value inside `conditions` is wrong or a field is misspelled, the log shows an error and the advancement is skipped. All of them also take the condition `player` of vanilla, for example for a dimension. None of them fires while Raureif is [switched off](../guide/other-season-mods.md), and machines that act as a player never count.

**`raureif_kern:season`** fires right after a player has joined, and whenever the date changes.

| Condition | Meaning |
| --- | --- |
| `season` | `spring`, `summer`, `fall` or `winter` |
| `day` | Day of the season, from 1 on: a number, or an object with `min`, `max` or both |

This one is earned from day 5 of winter on:

```json
{
  "criteria": {
    "long_winter": {
      "trigger": "raureif_kern:season",
      "conditions": {
        "season": "winter",
        "day": {
          "min": 5
        }
      }
    }
  }
}
```

**`raureif_wetter:weather_event`** fires every 5 seconds while an event is running, for every player in its dimension who is alive, awake and no spectator. Warnings, previews, and events that an operator has started do not count. Hail only counts where it rains in that weather, a blizzard only where it snows, and a thunderstorm where one of the two falls.

| Condition | Meaning |
| --- | --- |
| `event` | `hail`, `late_frost`, `early_frost`, `heatwave`, `blizzard` or `thunderstorm` |
| `sheltered` | `true` below a roof, `false` under the open sky |

This one is for watching hail from a dry place:

```json
{
  "criteria": {
    "watching_hail": {
      "trigger": "raureif_wetter:weather_event",
      "conditions": {
        "event": "hail",
        "sheltered": true
      }
    }
  }
}
```

**`raureif_wetter:crop_planted`** fires when a player plants a crop by hand. Villagers, dispensers, machines and bone meal do not count. What is a crop is the same as for [bone meal](bone-meal.md).

| Condition | Meaning |
| --- | --- |
| `sheltered` | Whether the crop has a roof |
| `near_heat_source` | Whether a heat source is within 8 blocks |
| `too_cold_outdoors` | Whether it is too cold for this crop to grow here under the open sky. Always `false` in dimensions without seasons, for crops that do not follow the temperature, and with `growth.enabled` off. |

This one is for a crop that was planted outdoors too early:

```json
{
  "criteria": {
    "too_early": {
      "trigger": "raureif_wetter:crop_planted",
      "conditions": {
        "sheltered": false,
        "too_cold_outdoors": true
      }
    }
  }
}
```

**`raureif_hitze:exposure`** fires for each stage of cold or heat that a player reaches, upwards and downwards. It does not fire if death, Creative or a setting ends everything at once, or while Hitze leaves heat and cold to [another temperature mod](other-temperature-mods.md).

| Condition | Meaning |
| --- | --- |
| `stage` | The new stage: `comfortable`, `noticeable` (from 25%), `strong` (from 50%), `severe` (from 75%) or `harmful` (100%) |
| `from` | The stage right before, so it tells the direction |
| `kind` | `heat` or `cold`. For `comfortable`, it is what the player has recovered from. |
| `condition` | ID of a [condition](../api/conditions.md) that is active in the dimension, such as `raureif_wetter:blizzard`. An unknown ID never matches, without a message. |
| `sheltered` | Whether the player has a roof. Those that other mods add count too, such as in a [train](../guide/with-create.md#trains-and-other-contraptions). |
| `near_heat_source` | Whether a heat source is within 8 blocks, also on a train |

This one is for overheating to 75%:

```json
{
  "criteria": {
    "heatstroke": {
      "trigger": "raureif_hitze:exposure",
      "conditions": {
        "stage": "severe",
        "kind": "heat"
      }
    }
  }
}
```

**`raureif_hitze:animal_bred`** fires when animals have a baby, for the player who has fed them. Turtles, sniffers and frogs do not count, because they have eggs and no baby.

| Condition | Meaning |
| --- | --- |
| `comfortable` | Whether both parents are [comfortable](animals.md). Always `false` for bees, for animals that a datapack leaves out, and with `animals.enabled` off or `animals.speed` at 1. |

This one is for a baby in a place that does not suit its parents:

```json
{
  "criteria": {
    "draughty_barn": {
      "trigger": "raureif_hitze:animal_bred",
      "conditions": {
        "comfortable": false
      }
    }
  }
}
```

**`raureif_wasser:water_used_up`** fires when a player uses an empty bucket on small water of a chunk that has none left. **`raureif_wasser:rain_after_drought`** fires for players who stand in the rain in the first minute after it has ended a drought. Both have no conditions except `player`.

**`raureif_dunst:acid_rain`** fires once a second for players on whom acid rain falls. **`raureif_dunst:air_cleared`** fires for players in a chunk whose air is clear again for the first time after heavy smog. Both have no conditions except `player`.

**`raureif_zeit:block_aged`** fires for players within 16 blocks when a block turns mossy or cracks by itself. **`raureif_zeit:protected`** fires when a player protects a place with honeycomb. Both have no conditions except `player`.

**`raureif_warte:placed_outside`** fires when a player places a weather station under the open sky. Glass above it counts as a roof. It has no conditions except `player`.

**Linings need no trigger of their own,** because vanilla can look at the data component of an item. It must be exactly this lining. Raureif cannot stop this one while it is switched off. This one is for wearing a warm one on the chest:

```json
{
  "criteria": {
    "warm_chest": {
      "trigger": "minecraft:inventory_changed",
      "conditions": {
        "player": {
          "equipment": {
            "chest": {
              "components": {
                "raureif_hitze:lining": "raureif_hitze:warm_lining"
              }
            }
          }
        }
      }
    }
  }
}
```
