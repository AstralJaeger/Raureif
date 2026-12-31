# Blizzards

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.1, Raureif: Hitze 0.1.0-alpha.1 on Minecraft 1.21.1

A blizzard makes it **10 °C colder**, wherever rain or snow can fall, for half a day to a day, which is 10 to 20 minutes of play. There are 3 to 9 each winter. You can hardly see anything, and the snow gets deep fast. **With Hitze, it can kill you.**

**What to do when the warning comes**

- **Go home and light a fire.** Below a roof with a lit campfire, furnace or another heat source within 8 blocks, you can wait as long as you like, in every place.
- **On the way, a campfire is enough,** even without a roof. Snow does not put it out. So carry one in winter.
- **A cellar below y = 40 helps too.** Water and Fire Resistance do not help against cold.
- **Warm clothes** give you more time, and below a roof you often need no fire then. See [Warm and cool clothes](clothes.md).
- **Sleeping** ends it, if you have a bed in a safe place and it is night. Light your fire first: two minutes of warning are enough for that.
- **Crops** need a heat source as well as a roof.

**What happens where**

| Where | What happens |
| --- | --- |
| Plains, forests, jungles, swamps, beaches, mountains, and everything colder | It snows, with fog and wind. Lakes and rivers without a current close. |
| Oceans, except for frozen ones | It snows, with fog and wind, but the water stays open. |
| Deserts, savannas, badlands, the void, and all other biomes where nothing ever falls | **No harm:** no cold, no danger, no snow, no ice and no thicker fog. Only bees stay in, as while it rains anywhere. Players there still get the warning with its icon and the other colour of the sky, in case they travel. |
| Other places above 10 °C, such as warm biomes of other mods, or most places if an operator starts one in summer | Cold rain instead of snow, without fog, wind or ice. |
| Below a roof or underground | No fog, and the wind is quieter. |
| Nether, End, and dimensions with the rain of the Overworld | No blizzards. The latter get its snow, but not its cold. |

- **Fog** slowly closes in to 21 blocks, within 5 seconds, and lifts as slowly when you go below a roof. It never hides anything closer, and spectators have none. You can make it thinner with the setting `blizzard.fog`, see [Weather events](weather-events.md#warnings).
- **With a shader pack,** you may see much farther in a blizzard, because some packs draw their own fog. With Photon 1.4, for example, we could still see about 100 blocks far.
- **The snow** grows about twice as fast as usual, up to the same 4 layers. It does not drift, and it leaves out the same blocks as always:

| Average depth on bare ground after | 10 minutes | 15 minutes | 20 minutes |
| --- | --- | --- | --- |
| Usual snowfall | 1.4 layers | 1.8 layers | 2.2 layers |
| Blizzard | 2.6 layers | 3.4 layers | 3.7 layers |

- **Crops:** a roof alone is not enough, not even in plains. With a heat source too, they grow as usual.
- **If the sky clears early,** because players sleep or an operator uses `/weather clear`, this blizzard is over for good, with its cold, fog and danger.

**How much time you have with Hitze.** Animals, villagers and monsters are never harmed. This is how long it takes in the middle of winter until you are at 100%, by day and at night, without any gear:

| Place | Open sky | Below a roof | Within 8 blocks of a lit campfire |
| --- | --- | --- | --- |
| Plains | 2:47 / 1:52 | No limit / 22:14 | No limit |
| River, ocean (except lukewarm, warm and frozen ones) | 1:52 / 1:24 | 22:14 / 7:25 | No limit |
| Jungle | 3:43 / 2:14 | No limit | No limit |
| Taiga | 1:27 / 1:09 | 8:20 / 4:46 | No limit |
| Snowy plains | 1:12 / 0:59 | 5:08 / 3:31 | No limit |
| Frozen peaks | 0:48 / 0:42 | 2:29 / 2:02 | No limit |
| Desert, savanna, badlands | No limit | No limit | No limit |

The times are in minutes and seconds, at y = 80 or below. From 100% on, you lose half a heart every 4 seconds: after 39 seconds you have 5 hearts left, and after 1:19 minutes it kills you on Hard. If you are not hungry, healing slows that down.
