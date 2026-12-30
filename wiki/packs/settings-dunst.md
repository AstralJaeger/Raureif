# Server settings of Dunst

[Wiki](../README.md) | Applies to Raureif: Dunst 0.1.0-alpha.1 on Minecraft 1.21.1

[Server settings](settings.md) explains where they are and how to change them.

| Setting | Meaning | Default |
| --- | --- | --- |
| `smoke.enabled` | Burning fuel gives off [smoke](../guide/smoke.md). Off, there is no smoke, no haze and no acid rain. | `true` |
| `smoke.amount` | Times the usual smoke that everything gives off, from 0 to 100 | `1.0` |
| `smoke.spreadPercent` | Percent of the difference that moves to a neighbour chunk with cleaner air in each minute, from 0 to 20 | `10.0` |
| `smoke.hazeFrom` | Smoke in a chunk from which on there is haze, from 1 to 2000 | `40` |
| `smoke.smogFrom` | The same for smog, in which rain is acid. Never less than for haze. | `120` |
| `smoke.heavySmogFrom` | The same for heavy smog. Never less than for smog. | `360` |
| `smoke.ignoredMods` | IDs of mods whose machines give off no [smoke](emissions.md), such as `create`. A change counts at once. | None |
| `clearing.dryPercent` | Percent of the smoke that is gone after each minute without rain, from 0.1 to 100 | `1.0` |
| `clearing.coldPercent` | The same where it is 5 °C or colder by day | `0.5` |
| `clearing.rainPercent` | The same in rain | `8.0` |
| `clearing.snowPercent` | The same in snowfall | `4.0` |
| `clearing.forestFactor` | Times as fast below a closed forest, from 1 to 10. With fewer trees, it is less. | `3.0` |
| `acidRain.enabled` | Rain through smog is [acid](../guide/acid-rain.md) and slows down crops | `true` |
| `acidRain.growthInSmog` | Times the usual growth in acid rain, from 0 to 1 | `0.5` |
| `acidRain.growthInHeavySmog` | The same in heavy smog. Never more than in smog. | `0.25` |
| `frost.smokeProtects` | Smoke keeps out a frost | `true` |
| `frost.conditions` | IDs of [conditions](../api/conditions.md) that are such a frost. `/raureif climate` shows those that are active. | `["raureif_wetter:late_frost", "raureif_wetter:early_frost"]` |
| `messages.enabled` | Players are told when rain begins to fall through smog | `true` |

- **You can change all numbers at any time.** A chunk only stores how much smoke it has, and a chunk with clean air stores nothing.
- **There is a limit.** A chunk holds at most 2000 smoke. In the end, all chunks together have at most 100 times what is given off in a minute, because as much clears as is new. In the cold, it is 200 times. With other numbers for clearing, it is 100 divided by the percentage.
- **Chunks that are not loaded** are never loaded for smoke, and none moves into them. So a small area that is kept loaded alone gets thicker smog than one with other chunks around it. When a chunk is loaded again, Dunst works out how much has cleared, without the cold and the trees, and as if snow had been rain.
- **Without rain in a biome,** such as in a desert, smoke clears as in dry weather, also while it rains elsewhere.
- **Machines that stand still** give off nothing, for example in chunks that are loaded but too far away from players.
- **You can remove Dunst at any time.** It has no blocks or items, and changes none. The log then says that it skips `raureif_dunst:air` in chunks with smoke.
- **Next to Pollution of the Realms** (`adpother`), that mod decides about the air. Dunst then makes no smoke and says so in the log.
- **Performance:** each chunk is looked at once a minute, spread evenly over all ticks. Machines whose [entry](emissions.md#saved-data) asks for saved data are asked in the same turn, and never more than once a minute.
