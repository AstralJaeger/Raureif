# Server settings of Wetter

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.3 on Minecraft 1.21.1

[Server settings](settings.md) explains where they are and how to change them.

| Setting | Meaning | Default |
| --- | --- | --- |
| `growth.enabled` | Crops, saplings and bone meal follow the temperature. **Turn it off to restore vanilla growth** everywhere. | `true` |
| `growth.slowdown` | How many times as long crops and single saplings take at 24 °C, as in plains in the middle of summer, from 1 to 100. Other temperatures and the season change this further. Nothing grows faster than in vanilla. | `3.0` |
| `bees.restInWinter` | Bees rest while nights freeze. Turn it off to restore vanilla bees. | `true` |
| `cats.seekWarmth` | Cats curl up at a warm fire while a [blizzard](../guide/blizzards.md) is announced or running. Turn it off to restore vanilla cats. | `true` |
| `dogs.playInSnow` | Dogs and wolves run around in snow, and a tame one sometimes sits in it at night. Turn it off to restore vanilla dogs in winter. | `true` |
| `dogs.seekShade` | From 30 °C on, dogs and wolves go into shallow water or the shade. Turn it off to restore vanilla dogs in summer. | `true` |
| `villagers.gatherAtFires` | On evenings with 0 °C or less, villagers stand around a burning campfire or furnace within 24 blocks of their bell, except in a blizzard. Turn it off to restore vanilla villagers. | `true` |
| `rain.enabled` | The season decides when it rains and thunders. **Turn it off to restore vanilla weather** at once. There are no thunderstorms of Wetter and no blizzards then. | `true` |
| `snow.enabled` | It snows where it is 0 °C or colder, and rains where it is warmer. Snow on the ground builds up and melts with the temperature, and water freezes and thaws. Turn it off to restore vanilla's rule, where only the biome and the height count. Snow and ice that are there already then stay. | `true` |
| `snow.maxLayers` | Layers that snow builds up to, from 1 to 7. Mobs cannot walk over more than 4. Deeper snow never melts, so lower this in summer. | `4` |
| `snow.iceDistance` | Water stays liquid within this many blocks of a block entity, such as a machine or a chest, from 0 to 16. With 0, it freezes there too. | `0` |
| `events.warningMinutes` | Minutes between the warning and the start of an event, from 2 to 20 | `2` |
| `events.maxLateFrosts` | Late frosts per spring, 0 or 1 | `1` |
| `events.maxEarlyFrosts` | Early frosts per fall, 0 or 1 | `1` |
| `events.maxHeatwaves` | Heatwaves per summer of 36 days, at most, from 0 to 30 | `6` |
| `events.maxBlizzards` | Blizzards per winter of 36 days, at most, from 0 to 30 | `9` |
| `events.maxHail` | Hailstorms per spring and per summer of 36 days, at most, from 0 to 30 | `6` |
| `events.maxThunderstorms` | Thunderstorms per summer and per fall of 36 days, at most, from 0 to 30 | `9` |

A limit of 0 switches an event off at once. All other changes to `events` count from the next season.

The limits are for a season of 36 days. If you change `calendar.seasonLengthDays`, you do not have to change them: with 18 days, a limit of 6 allows 3 events per season, and with 72 days 12.

`rain.enabled` and `events.maxThunderstorms` work together: with the limit at 0, it rains without thunderstorms. With `rain.enabled` off, there are no planned thunderstorms either, whatever the limit is, only those of vanilla. The same is true for blizzards and `events.maxBlizzards`. If you turn it on again, both return with the next season. The rain bonus for crops belongs to `growth.enabled`, and also counts in vanilla rain. Hail does not depend on the rain: it also falls with `rain.enabled` off, while the game rule `doWeatherCycle` is off, and after `/weather clear`, only without rain around it. Sleeping does not end it then. To end it, use `/raureif event stop`.

**Cats** look for the same [heat sources](heat-sources.md) as everybody else. Other warm blocks for them belong into the block tag `raureif_wetter:cats_like`. If such a block has a `lit` state, it must be lit.

**Hail** costs a server little. It looks at about 21 columns of blocks per tick for each player who is far from the others, and never at more than 512 in a dimension. It loads no chunks. Its ice appears once every 15 seconds per player, but not where 16 pieces already lie, and not while the game rule `doMobLoot` is off.

**Heatwaves** need no rain settings and no weather cycle. If another mod has replaced how farmland dries, the log says so at the start, and heat makes no difference to it. Drying faster does not depend on `growth.enabled`. If you remove Wetter during a heatwave, it is over, and nothing of it stays.

**Blizzards** need the rain of Wetter and the game rule `doWeatherCycle`. If something keeps a blizzard or its warning out of the sky, even for a moment, it is called off, so that it never comes without a warning. Fast snow and closed lakes also need `snow.enabled`. Without it, there is only the cold and what vanilla makes of the rain, with fog where that is snow. If you remove Wetter during a blizzard, its cold and fog are gone at once, and vanilla ends the rain or snow when the blizzard would have ended.

The game rule `snowAccumulationHeight` does not count while `snow.enabled` is on, except that 0 stops new snow on the ground. How often snow and ice change depends on `randomTickSpeed`, as in vanilla. At most 64 blocks per tick change in a dimension. That is only reached when several players far apart see the first snow, which then builds up more slowly.

If another mod has changed the same parts of the game, the log says at the start what does not work: snow then lies as in vanilla, is only one layer deep, or keeps mobs from spawning on it, or water freezes as in vanilla.

**Chunks that were not loaded** are brought up to date when a player comes near, the nearest first. No chunk is loaded for it. This takes up to 2 ms per tick, up to 10 ms if the tick has time to spare, and less on a slow server, for all dimensions together. So a profiler shows short bursts when players join or travel fast. After 2 seconds at most, a chunk is sent to the player as it is, and changes later. The same happens after `/raureif season set`, for all chunks around players. With `randomTickSpeed` at 0, nothing changes.

If another mod has changed how chunks are sent, the log says so at the start, and players can see snow and ice change right after they arrive.

`snow.enabled` works on its own, also with vanilla weather. If another mod has changed the same parts of the game, Wetter leaves rain and snow to vanilla, so that players see what really falls. The log of the server then has a warning when the world is loaded. A dedicated server cannot see such a conflict on a client: that player may see rain where it snows, or the other way round.
