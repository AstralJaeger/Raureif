# Other temperature mods

[Wiki](../README.md) | Applies to Raureif: Hitze 0.1.0-alpha.1, Raureif: Brücke Cold Sweat 0.1.0-alpha.1 on Minecraft 1.21.1

If the server also has another mod with a body temperature, such as Cold Sweat or Tough As Nails, you only feel the heat and cold of that mod. So you never suffer twice for the same reason:

- **Off:** Hitze no longer makes you chilled or overheated, shows nothing about it, and linings and leather armour do not protect you. Linings stay in your armour, and work again if the other mod is gone.
- **Everything else goes on:** the seasons, the weather, crops, and [comfortable animals](animals.md). When Wetter warns of a heatwave or a blizzard, the other mod decides what that means for you.

`/raureif warmth` tells every player if this is the reason. If you host the world, see [which mods Hitze knows and how to change this](../packs/other-temperature-mods.md).

## With Cold Sweat

Alone, Cold Sweat knows nothing of the seasons: it is as warm in January as in July, and it melts the [ice](ice.md) of winter. **Raureif: Brücke Cold Sweat** changes that. Brücke is German for bridge. It needs Kern and Cold Sweat 2.4.5 or later, but not Hitze. On a server, only the server needs it.

| Part of the temperature | Where it comes from |
| --- | --- |
| Biome, season, night, height above sea level, heatwaves, blizzards and frosts | Raureif. A thermometer in the open shows the same as `/raureif growth` by day. |
| Shade, rain, water, fires, hearths, clothes, caves, height above the ground, and structures | Cold Sweat, as always |
| Nether, End and other dimensions without seasons | Cold Sweat |

By default, you are comfortable with Cold Sweat from 10 to 38 °C, so winter is harder than with Hitze, and summer is easier. This is how long it takes until you are fully cold in the open, without weather and without warm clothes:

| Temperature | Time |
| --- | --- |
| 36 °C, such as a heatwave in plains | No limit |
| 5 °C, such as a spring night in plains | 3 minutes |
| -12 °C, such as a cold day in the mountains | 40 seconds |

**A blizzard is dangerous.** In plains in the middle of winter, it is like this until you are fully cold, by day and at night:

| Place | By day | At night |
| --- | --- | --- |
| Open sky | 27 seconds | 23 seconds |
| Below a roof | 32 seconds | 27 seconds |
| Below a roof, right beside a lit campfire | 65 seconds | 45 seconds |
| Below a roof, between two lit campfires | No limit | 2:28 minutes |
| In a cellar, 25 blocks below the ground | No limit | No limit |

So use the two minutes of warning to get below ground, or to a hearth of Cold Sweat. Warm clothes give you more time.

**A thermometer in an item frame** does not know the seasons and shows another temperature. Trust the one that you carry.
