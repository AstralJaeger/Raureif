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

By default, you are comfortable with Cold Sweat from 10 to 38 °C, so winter is harder than with Hitze, and summer is easier. In a heatwave in plains, you are fine. In a spring night there, you get fully cold after a while, and on a cold day in the mountains very soon.

**Here, everyday cold can kill you too.** Once you are fully cold, Cold Sweat takes health again and again until you warm up. [Your first year](your-first-year.md) says that cold nights never kill and that one campfire is enough in a blizzard. That is only true with Hitze.

**A blizzard can kill you,** and one campfire does not save you. In the middle of winter in plains, it is like this:

| Place | By day | At night |
| --- | --- | --- |
| Open sky | Fully cold almost at once | Even sooner |
| Below a roof | Hardly better | Hardly better |
| Below a roof, right beside a lit campfire | A little longer, but not safe | Not safe |
| Below a roof, between two lit campfires | Safe | Not safe |
| In a cellar, 25 blocks below the ground | **Safe** | **Safe** |

So use the time of the warning to get below ground, or to a hearth of Cold Sweat. Warm clothes give you more time. If you really want to know how much, see [Exact times and damage](../packs/danger-times.md#with-cold-sweat).

**A thermometer in an item frame** does not know the seasons and shows another temperature. Trust the one that you carry.
