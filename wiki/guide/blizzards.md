# Blizzards

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.3, Raureif: Hitze 0.1.0-alpha.2 on Minecraft 1.21.1

A blizzard makes it **10 °C colder**, wherever rain or snow can fall, for half a day to a day. There are 3 to 9 each winter. You can hardly see anything, and the snow gets deep fast. **With Hitze, it can kill you.** Nobody has ever been sorry for going home too early.

**What to do when the warning comes**

- **Go home and light a fire.** Below a roof with a lit campfire, furnace or another heat source within 8 blocks, you can wait as long as you like, in every place.
- **On the way, a campfire is enough,** even without a roof. Snow does not put it out. So carry one in winter. If you cannot find your house, stop looking for it, put the campfire down and stay there. Without a campfire, dig into the ground and close the hole above you. That gives you more time, and below y = 40 it is enough.
- **A cellar below y = 40 helps too.** Water and Fire Resistance do not help against cold.
- **Warm clothes** give you more time, and below a roof you often need no fire then. See [Warm and cool clothes](clothes.md).
- **Sleeping** ends it, if you have a bed in a safe place and it is night. Light your fire first. The warning leaves you enough time for that.
- **Crops** need a heat source as well as a roof.
- **Watch the cats.** As soon as a blizzard is announced, they look for a warm fire, or a burning [heater](heaters-and-coolers.md), below a roof within 12 blocks and curl up there until it is over. A fire behind a wall is of no use to them. The fire does not hurt them meanwhile. Cats that you have told to sit stay where they are. Some say that two of them always get the best place.

**What happens where**

| Where | What happens |
| --- | --- |
| Plains, forests, jungles, swamps, beaches, mountains, and everything colder | It snows, with fog and wind. Lakes and rivers without a current close. |
| Oceans, except for frozen ones | It snows, with fog and wind, but the water stays open. |
| Deserts, savannas, badlands, the void, and all other biomes where nothing ever falls | **No harm:** no cold, no danger, no snow, no ice and no thicker fog. Only bees stay in, as while it rains anywhere. Players there still get the warning with its icon and the other colour of the sky, in case they travel. |
| Other places above 10 °C, such as warm biomes of other mods, or most places if an operator starts one in summer | Cold rain instead of snow, without fog, wind or ice. |
| Below a roof or underground | No fog, and the wind is quieter. |
| Nether, End, and dimensions with the rain of the Overworld | No blizzards. The latter get its snow, but not its cold. |

- **Fog** closes in to 21 blocks, and lifts again when you go below a roof. It never hides anything closer, and spectators have none. You can make it thinner with the setting `blizzard.fog`, see [Weather events](weather-events.md#warnings).
- **With a shader pack,** you may see much farther in a blizzard, because some packs draw their own fog. With Photon 1.4, for example, we could still see about 100 blocks far.
- **The snow** grows about twice as fast as usual, up to the same 4 layers. It does not drift, and it leaves out the same blocks as always:

| Average depth on bare ground after | 10 minutes | 15 minutes | 20 minutes |
| --- | --- | --- | --- |
| Usual snowfall | 1.4 layers | 1.8 layers | 2.2 layers |
| Blizzard | 2.6 layers | 3.4 layers | 3.7 layers |

- **Crops:** a roof alone is not enough, not even in plains. With a heat source too, they grow as usual.
- **If the sky clears early,** because players sleep or an operator uses `/weather clear`, this blizzard is over for good, with its cold, fog and danger.

**Where you are safe with Hitze.** Animals, villagers and monsters are never harmed. This is how it is in the middle of winter, without any gear:

| Place | Open sky | Below a roof, without a fire | Within 8 blocks of a lit campfire |
| --- | --- | --- | --- |
| Plains | Deadly, at night sooner | Safe by day. At night, light a fire. | Safe |
| Jungle | Deadly, at night sooner | Safe | Safe |
| River, ocean (except lukewarm, warm and frozen ones) | Deadly, at night sooner | Safe by day. At night, light a fire. | Safe |
| Taiga, snowy plains | Deadly, and faster than in plains | Only for a short time. Light a fire. | Safe |
| Frozen peaks | Deadly very soon | Only a little longer. Light a fire. | Safe |
| Desert, savanna, badlands | Safe | Safe | Safe |

This is for y = 80 or below. Higher up it is colder, and you have less time. When you are 100% chilled, you lose health until you warm up. What that means on each difficulty is in [Heat and cold](heat-and-cold.md).

**If you really want to know** how many minutes that is, see [Exact times and damage](../packs/danger-times.md#blizzards).
