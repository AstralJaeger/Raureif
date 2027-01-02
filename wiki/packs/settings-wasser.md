# Server settings of Wasser

[Wiki](../README.md) | Applies to Raureif: Wasser 0.1.0-alpha.2 on Minecraft 1.21.1

[Server settings](settings.md) explains where they are and how to change them.

| Setting | Meaning | Default |
| --- | --- | --- |
| `water.limited` | Small water only renews as long as its chunk has water left. Off, all water is as in vanilla, and there are no droughts. | `true` |
| `water.reserve` | Sources that can form in a usual chunk before it needs rain or time, from 1 to 100000. [Biomes](limited-water.md) can have more or less. | `200` |
| `water.refillPerMinute` | Sources per chunk that come back in each minute without rain, from 0 to 10000 | `1.0` |
| `water.rainPerMinute` | The same while it rains or snows. Never less than without rain. | `10.0` |
| `water.largeFrom` | Water with this many connected sources is endless, from 16 to 4096 | `512` |
| `water.smallestPool` | Pools with at most this many connected sources always renew, from 0 to 16. With 4, a pool of 2 x 2 is as in vanilla, so nobody can lose their last water. | `0` |
| `drought.enabled` | There are [droughts](../guide/droughts.md) | `true` |
| `drought.dryDays` | In summer, a drought starts once it has not rained for this many days, from 1 to 1000 | `4` |
| `drought.heatConditions` | IDs of [conditions](../api/conditions.md) that start a drought at once. `/raureif climate` shows those that are active. | `["raureif_wetter:heatwave"]` |
| `drought.stopsNewSources` | In a drought, small water does not renew at all, even if its chunk has water left. Below y = 40, it still renews from what is left, and the smallest pools always do. | `false` |
| `messages.enabled` | Players who use an empty bucket are told when the water runs out | `true` |

- **You can change all numbers at any time.** A chunk only stores what is used, and a chunk that is full stores nothing.
- **Without rain,** for example with the game rule `doWeatherCycle` off, there is no drought because of dry days. A heatwave still starts one, and it ends with the heat.
- **In a world that is older than Wasser,** every chunk is full at first. Nothing in it is changed.
- **You can remove Wasser at any time.** It has no blocks, items or fluids, so an ordinary world is left, in which all water renews again. Holes fill as soon as something beside them changes. The log then says that it skips `raureif_wasser:water` in chunks that were used.
- **A chunk remembers 64 holes** that wait for water. Any more fill when the water beside them moves.
- The game rule `waterSourceConversion` comes first. If it is off, no source forms anywhere.
- Wasser never loads a chunk. Where water goes on into a chunk that is not loaded, it counts as large.
