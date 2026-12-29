# Raureif

Small NeoForge mods that make the environment matter in large modpacks. The name is German for hoarfrost.

| Mod | Purpose | Status |
| --- | --- | --- |
| Raureif: Kern | Calendar and local climate, used by all other mods | In development |
| Raureif: Wetter | Crops, trees and bees that follow the temperature, and rain, snow and ice that follow season and temperature. Hail, frosts, heatwaves and blizzards need some preparation. Needs Kern. | In development |
| Raureif: Hitze | Players feel heat and cold, and find shelter from them. Linings for armour help. Animals grow up sooner in a comfortable barn. Needs Kern. | In development |

Wetter and Hitze work without each other. Target: Minecraft 1.21.1 on NeoForge.

Install the mods on both the server and every client. This is true for each of them: a client with Wetter or Hitze can only join servers with the same mod, and such a server only accepts clients that have it too.

## For players

The season and day are shown at the top left of the screen, in every dimension. To hide or move the line, open Mods in the pause menu, select Raureif: Kern and click Config. You can also edit `config/raureif_kern-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `hud.showSeason` | Shows the season and day | `true` |
| `hud.position` | `TOP_LEFT`, `TOP_RIGHT` (below the effect icons) or `BOTTOM_LEFT` (below the chat) | `TOP_LEFT` |

In a narrow window, `BOTTOM_LEFT` has no room next to the hearts, so the line moves to the top left. A long scoreboard, several boss bars or a long boss name can cover the line at the top.

Other mods, such as Hitze and Wetter, can show lines of their own below the season, in this order. With `BOTTOM_LEFT` there is only room for the season, so theirs are at the top left.

### The year

The temperature follows a smooth curve over the year. It is warmest in the middle of summer and coldest in the middle of winter. These are the values in °C by day and at night, at y = 80 or below:

| Biome | Spring starts | Mid spring | Summer starts | Mid summer | Fall starts | Mid fall | Winter starts | Mid winter |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Plains | 2 / -4 | 11 / 5 | 20 / 14 | 24 / 18 | 20 / 14 | 11 / 5 | 2 / -4 | -2 / -8 |
| Taiga | -9 / -15 | 0 / -6 | 9 / 3 | 13 / 7 | 9 / 3 | 0 / -6 | -9 / -15 | -13 / -19 |
| Snowy plains | -14 / -20 | -5 / -11 | 4 / -2 | 8 / 2 | 4 / -2 | -5 / -11 | -14 / -20 | -18 / -24 |
| Desert | 26 / 20 | 35 / 29 | 44 / 38 | 48 / 42 | 44 / 38 | 35 / 29 | 26 / 20 | 22 / 16 |
| Frozen peaks | -28 / -34 | -19 / -25 | -10 / -16 | -6 / -12 | -10 / -16 | -19 / -25 | -28 / -34 | -32 / -38 |

Spring starts cold: the first nine nights in plains have frost. A new world begins with them, unless the [server](#server-settings) has chosen another first day. With the default of 36 days per season, frost returns on day 28 of fall. Higher up it gets colder, by 1 °C per 16 blocks. Dimensions without seasons, such as the Nether, keep the same temperature all year.

With Hitze, the temperature right now decides whether [you feel comfortable](#heat-and-cold-with-hitze). With Wetter, the temperature by day decides how fast [crops and trees grow](#farming-with-wetter) and when [bees rest](#bees-in-winter). The temperature right now, which is lower at night, decides whether it [rains or snows](#rain-snow-and-thunderstorms). Operators can see it with `/raureif climate`, and every player sees the temperature by day with `/raureif growth`. While it rains or thunders, a second line says so.

### Farming with Wetter

Crops grow more slowly than in vanilla, where wheat in rows takes 24 minutes, and **the temperature by day decides how fast**. So a farm depends on where it is and on the time of the year. To check a place, stand there and run `/raureif growth`. Every player can use it, and it tells you what would help.

| Temperature by day | Speed | Wheat in rows takes |
| --- | --- | --- |
| 6 °C or less | 0 | Does not grow |
| 8 °C | 0.75× | 1 hour 36 minutes |
| 10 to 14 °C | 1.5×, the best | 48 minutes |
| 24 °C | 1.0× | 72 minutes |
| 34 °C | 0.5× | 2 hours 24 minutes |
| 44 °C or more | 0 | Does not grow |

In between, the speed changes evenly. The season adds a little: up to 20% more in the middle of spring and up to 20% less in the middle of fall. Nights do not count, so crops do not stop when it gets dark, and sleeping changes nothing.

This is how many harvests of wheat in rows you get per season of 36 days, on wet farmland, under the open sky and without rain:

| Place | Spring | Summer | Fall | Winter | Year | Grows outdoors |
| --- | --- | --- | --- | --- | --- | --- |
| Jungle | 12.9 | 9.1 | 8.9 | 0 | 31 | Spring, day 3 to fall, day 34 |
| Plains | 10.9 | 10.6 | 7.5 | 0 | 29 | Spring, day 10 to fall, day 28 |
| Forest | 9.4 | 11.6 | 6.5 | 0 | 28 | Spring, day 13 to fall, day 24 |
| Plains at y = 160 | 7.0 | 13.2 | 4.9 | 0 | 25 | Spring, day 19 to fall, day 19 |
| River, ocean | 6.2 | 13.7 | 4.4 | 0 | 24 | Spring, day 20 to fall, day 17 |
| Desert, savanna | 5.3 | 0 | 3.7 | 10.4 | 19 | Always except in summer |
| Taiga | 1.4 | 14.8 | 1.0 | 0 | 17 | Spring, day 29 to fall, day 8 |
| Snowy plains | 0 | 3.6 | 0 | 0 | 4 | Summer, day 6 to day 31 |

**In a new world,** it is usually day 1 of spring, and in plains nothing grows outdoors before day 10. The first wheat is ripe on day 15. To eat earlier, you can:

- **Build a roof** above the field, for example of glass or with torches below it. In plains, the first wheat is then ripe on day 4.
- **Settle where it is warm.** In a desert or savanna, wheat grows from day 1 and is ripe on day 4, but it needs water.

**A roof** helps against cold and heat. It brings the temperature halfway to 15 °C, and glass lets the light in:

| Outside | Under the open sky | Below a roof | Below a roof with a heat source |
| --- | --- | --- | --- |
| -13 °C, taiga in the middle of winter | 0 | 0 | 1.0× |
| -2 °C, plains in the middle of winter | 0 | 0.2× | 1.0× |
| 2 °C, plains at the start of spring | 0 | 0.9× | 1.0× |
| 12 °C | 1.5× | 1.5× | 1.5× |
| 24 °C | 1.0× | 1.0× | 1.0× |
| 48 °C, desert in the middle of summer | 0 | 0.6× | 0.6× |

- **With a heat source** within 8 blocks, such as a lit campfire, crops below a roof grow at 1.0× or faster in any cold, also in the coldest biome. That gives at least 10 harvests in every winter. Heat without a roof does not help.
- **Against heat,** only the roof helps, as shade. A heat source changes nothing then, but does no harm.
- **A roof never slows crops down,** but it keeps off the rain and its bonus. Water counts as a roof too, for example for kelp in deeper water.

And some more tips:

- **Plant in rows.** Leave every other row empty, or plant a different crop there. As in vanilla, a crop with the same crop on all sides grows only half as fast.
- **Hail and frosts** cost you part of a harvest if a field has no protection. See [Hail and frosts](#hail-and-frosts).
- **A heatwave** is good for watered fields and bad for dry ones. See [Heatwaves](#heatwaves).
- **A blizzard** stops all crops outdoors in plains and colder places, where nothing grows in winter anyway. Below a roof alone, they stop too. In dry biomes such as deserts, crops do not notice it. See [Blizzards](#blizzards).
- **Rain helps.** While it rains on a crop, it grows 1.25 times as fast. Snow does not help. See [Rain, snow and thunderstorms](#rain-snow-and-thunderstorms).
- **In dimensions without seasons,** such as the Nether and the End, all crops and saplings grow at 1.0×, whatever the temperature is.
- **Not only food:** sugar cane, cactus, bamboo, cocoa, berries, nether wart, kelp, chorus and most vines follow the same rules.
- **Not affected:** pitcher plants (except for bone meal, see below), mushrooms, normal vines, bamboo shoots until they become a stalk, propagules that still hang on a mangrove, and grass.
- **Other mods:** their crops and saplings follow the temperature if they grow like vanilla ones. Machines that grow plants on their own keep their full speed.

**Trees** follow the same temperatures, but never stop. Where it is too cold or too hot for crops, they still grow at 0.25×:

| Speed | Single sapling takes | Four saplings for a large tree take |
| --- | --- | --- |
| Without Raureif | 16 minutes | 6 minutes |
| 1.5×, at 10 to 14 °C | 32 minutes | 12 minutes |
| 1.0×, at 24 °C | 48 minutes | 16 minutes |
| 0.25×, in cold and heat | 3 hours 10 minutes | 53 minutes |

- These are averages, and only time with enough light counts. As in vanilla, most saplings pause at night unless a torch or another light is close.
- A roof or a heat source makes no difference for saplings.

**Bone meal** works as in vanilla, with one exception: crops refuse it where they cannot grow because it is too cold or too hot. You keep the bone meal, and a line above the hotbar tells you what the crop needs: a roof, or a roof and a heat source. Dispensers and villagers keep theirs too. Saplings, grass, flowers, moss, mushrooms, kelp and bamboo always accept bone meal.

### Bees in winter

With Wetter, bees stay in their hive or nest while the nights freeze, from the first frost to the last one. That is when it is below 6 °C by day at the hive.

| Biome | Bees rest from | until |
| --- | --- | --- |
| Plains | Fall, day 28 | Spring, day 9 |
| Taiga | Fall, day 8 | Spring, day 29 |
| Snowy plains | Summer, day 31 | Summer, day 6 of the next year |
| Desert | Never | |

These dates are for 36 days per season, at y = 80 or below. Higher up, bees rest longer.

- **Resting bees** do not pollinate flowers, grow crops or make honey. Bees that are outside when it gets cold fly home. You can still take honey that is already there, but use a campfire: without smoke the bees come out and are angry, as always.
- **A heated hive stays active all year.** It needs a roof above it and a heat source within 8 blocks, such as a lit campfire. A roof alone is not enough.
- **Bees without a free hive** stay outside and do nothing until it gets warmer. The cold does not harm them.
- **A heatwave** never wakes them up, for example if an operator starts one in winter.
- **A late or early frost** sends bees home for a day where it then is too cold for them, for example in plains. It does not harm them.
- **A blizzard** in a warm place does the same. In dry biomes such as deserts it does not get cold, but bees stay in while it lasts, as in any [rain](#rain-snow-and-thunderstorms).
- **In dimensions without seasons,** bees never rest.

### Rain, snow and thunderstorms

With Wetter, the season decides when rain or snow falls, and the temperature decides which of the two. Over a year, that is 24% of the time, more than the 16% of vanilla. These numbers are for 36 days per season:

| Season | How often | Each time | Share of the time, all together |
| --- | --- | --- | --- |
| Spring | 15 to 21 times, and up to 6 hailstorms | 6 to 12 minutes, hail 2 to 4 minutes | 24% |
| Summer | 3 to 9 times, 3 to 9 thunderstorms, and up to 6 hailstorms | 3 to 7 minutes, storms 5 to 10 minutes, hail 2 to 4 minutes | 12% |
| Fall | 9 to 12 times, and up to 9 thunderstorms | 12 to 20 minutes, storms 5 to 10 minutes | 28% |
| Winter | 9 to 15 times, and 3 to 9 blizzards | 8 to 16 minutes, blizzards 10 to 20 minutes | 32% |

**It snows where it is 0 °C or colder,** and rains where it is warmer. This is when it can snow, at y = 80 or below unless the table says otherwise:

| Biome | By day | At night |
| --- | --- | --- |
| Plains | Winter, day 6 to day 31 | Fall, day 28 to spring, day 9 |
| Plains at y = 160 | Fall, day 30 to spring, day 7 | Fall, day 19 to spring, day 18 |
| Forest | All winter | Fall, day 24 to spring, day 13 |
| River, ocean | Fall, day 28 to spring, day 9 | Fall, day 17 to spring, day 20 |
| Taiga | Fall, day 19 to spring, day 18 | Fall, day 8 to spring, day 29 |
| Snowy plains | Fall, day 10 to spring, day 27 | Summer, day 32 to summer, day 5 of the next year |
| Jungle | Never | Fall, day 34 to spring, day 3 |
| Desert | Never, and no rain either | |

- **Up a mountain,** rain turns into snow at some height, and that height moves with the season and the time of day.
- **On the screen,** rain and snow mix where it is close to 0 °C. When the temperature changes, for example at nightfall, it takes up to 10 seconds until you see it.
- **On the ground,** snow builds up and melts. See [Snow on the ground](#snow-on-the-ground). [Water freezes](#ice) too.
- **Cauldrons** fill with powder snow while it snows on them, and with water while it rains.
- **Where it snows, nothing gets wet:** farmland dries out without water nearby, fires keep burning, and Endermen, blazes and striders are not hurt. A trident with Riptide needs rain or water, and fish do not bite faster. Lightning strikes by itself only where it rains, but a trident with Channeling works in snow too.
- **Snow golems** are hurt by rain, also in snowy plains in summer.
- **Crops grow 1.25 times as fast** while rain or a thunderstorm falls on them. Below a roof, in dry biomes such as deserts, and where it snows, there is no bonus. Saplings do not get it either.
- **Farmland gets wet** in the rain, as in vanilla. It dries again after about 8 minutes, or 4.5 in a [heatwave](#heatwaves), so a farm still needs water.
- **Thunderstorms** have the same lightning as in vanilla, but come more often in summer and fall. A lightning rod protects an area of 128 blocks around it, if nothing is above it.
- **Sleeping** ends the current rain, thunderstorm, hail or blizzard, as in vanilla. The next one comes as planned.
- **Hail** comes with rain, and a [blizzard](#blizzards) with snow. Frosts and heatwaves are dry.
- **Bees** stay in their hive while it rains or snows anywhere in the dimension, as in vanilla.
- **Servers** can go back to vanilla's rule for snow with the setting `snow.enabled`. See [Server settings](#server-settings).

### Snow on the ground

With Wetter, snow builds up layer by layer while it snows, up to 4 layers. After one snowfall of 12 minutes, nearly all of the ground is white. It takes about four snowfalls until the snow is 4 layers deep, but often only one [blizzard](#blizzards). This is how the year looks with 36 days per season. The days differ from world to world and from year to year:

| Biome | Stays white from | 4 layers nearly everywhere from | Half clear again | Clear |
| --- | --- | --- | --- | --- |
| Plains | Winter, around day 3 | Winter, around day 6 | Spring, around day 3 | Spring, around day 8 |
| Taiga | Fall, around day 17 | Fall, around day 28 | Spring, around day 24 | Spring, around day 30 |
| Snowy plains | Fall, around day 8 | Fall, around day 17 | Spring, around day 34 | Summer, around day 2 |

**Snow melts above 0 °C,** the faster the warmer it is. Before winter and in early spring, it can snow in a cold night and melt again on the next day.

| Temperature | 4 layers take, on average |
| --- | --- |
| 1 °C | 91 minutes |
| 5 °C | 18 minutes |
| 10 °C or more | 14 minutes |

- **Where it is always freezing,** such as on frozen peaks, the snow stays all year, also in a heatwave.
- **Near lights** there is no snow, as in vanilla. Heat sources without light do not matter.
- **Your builds are safe.** Snow only fills empty space. It never replaces crops, saplings, flowers, rails or redstone, and does not disturb what is next to it. It does not lie on chests, machines, pistons, glass, farmland, paths, lower slabs, or leaves that a player has placed. So a greenhouse keeps its light.
- **Grass blocks** stay alive below the snow. Short grass and flowers stick out of it.
- **Placed snow melts too** if it lies outdoors and is not deeper than 4 layers. That is also true for the trail of a snow golem. It stays for ever below a roof, on a snow block, in dry biomes such as deserts, or if something lies on it. Snow blocks and powder snow never melt.
- **To build or use a hoe** where the snow is 2 or more layers deep, shovel it away first.
- **Animals and monsters** walk over 4 layers, and spawn there as on bare ground.
- **Before you uninstall Wetter,** wait for summer. What is left of snow and ice stays as ordinary snow, ice and packed ice. Vanilla turns grass blocks into dirt below 2 or more layers of snow, and frozen streams never thaw again.

### Ice

With Wetter, water under the open sky freezes, also in farms and next to machines. **Still water** freezes when it is 0 °C or colder by day, from the shore inwards. **Flowing water** needs 3 days with -5 °C or colder by day. These dates are for 36 days per season, at y = 80 or below unless the table says otherwise:

| Place | Still water is frozen | Flowing water is frozen |
| --- | --- | --- |
| Plains | Winter, day 6 to day 31 | Never |
| Plains at y = 160 | Fall, day 30 to spring, day 7 | Winter, day 9 to day 31 |
| River | Fall, day 28 to spring, day 9 | Winter, day 6 to day 34 |
| Taiga | Fall, day 19 to spring, day 18 | Fall, day 31 to spring, day 9 |
| Snowy plains | Fall, day 10 to spring, day 27 | Fall, day 22 to spring, day 18 |
| Frozen peaks | All year | All year |
| Ocean | Never, except in frozen oceans | Never, except in frozen oceans |

To check a place, stand there and run `/raureif water`. Every player can use it, and it tells you what would help. If you use an empty bucket on frozen water, a message reminds you too.

**To keep water liquid,** put a heat source within 8 blocks, such as a lit campfire or a magma block. It needs no roof, and it also thaws ice that is already there.

- **Pumps, water wheels and other machines** are never damaged, but they get no water from ice. Heat the place where they take it. A dispenser with an empty bucket throws the bucket out.
- **A channel or a stream** freezes from its beginning, so it is enough to heat the source on open ground: all of the stream then stays liquid. In a channel with walls, the water beyond the 8 blocks can still freeze, so put more heat sources along it.
- **Fields:** crops that are planted survive, but farmland dries out when its water is frozen. Empty farmland then turns into dirt. Heat the water, build a roof above it, or till the soil again in spring.
- **Below a roof,** water never freezes. Glass is enough.
- **A heatwave** thaws nothing that would not thaw anyway. It is too short for that. `/raureif water` therefore shows the temperature without it.
- **Near light** it does not freeze either, as in vanilla.

**Still or flowing?** A source that feeds a stream counts as flowing water, so the stream does not run dry at 0 °C. Still water becomes ice. Flowing water becomes packed ice, so that nobody gets new sources out of it: broken by hand it leaves nothing, and with Silk Touch you get packed ice. In spring, the stream comes back as it was. If you break the ice at its beginning earlier, the whole stream runs again, until it freezes once more.

**In a blizzard, lakes close faster.** Still water usually freezes from the shore inwards. In a blizzard, all of it freezes at once wherever it is 0 °C or colder by day: 95% of a lake in 10 minutes. Boats then slide over it. Where nothing ever falls, such as in the void, water still freezes from the shore. Oceans stay open, and streams still need their three days.

Some water stays liquid: next to sugar cane, below lily pads and frogspawn, and around boats, swimmers and animals that have to breathe, also above divers. Bubble columns never freeze.

**Ice never harms animals.** Near ice that Wetter has made, in the same chunk or one beside it, animals and villagers neither drown nor dry out, for example a dolphin that swims on below the ice, or an axolotl that finds no water. Players and monsters drown as always. So do not swim below a closed lake: while you float, it takes about 19 seconds to break ice by hand, longer than your air lasts. An iron pickaxe needs about 3 seconds.

**Your own ice is safe.** Wetter remembers which ice it has made, and only thaws that. The ice on the water of new places counts too, except near buildings such as igloos and villages. Ice that you or the world have placed only thaws where it is part of the surface of deeper water, such as a frozen lake. So roads and bridges of ice stay. Packed ice and blue ice of your own never thaw. If something stands on frozen water, such as a rail or a carpet, it stays frozen until you take that away.

### Places you leave

When you come back to a place, its snow and ice are as if you had never left. If you leave a white village in winter and return in summer, the snow is gone and the streams run again. If you were away for the first snow, everything is white. New places that you explore fit the season too.

- **Everything else just pauses,** as in vanilla. In places that are not loaded, crops do not grow, farmland does not dry out, machines stand still, and animals and bees wait. Nothing is lost or harmed because you were away.
- **You should not see it happen.** The ground is made ready before the place appears. A place at the edge of your view can appear up to 2 seconds later than usual because of that.
- **Far away,** more than 128 blocks from every player, snow and ice change about every 5 minutes and not little by little.
- **Rules stay the same.** All that protects your builds, water and ice from snow and frost also counts while you are away. [Weather events](#weather-events) are not made up for: hail does not hit crops while nobody is near, and water in distant places does not freeze in a late or early frost or in a blizzard. Only the deep snow of a blizzard lies there too.

### Weather events

When a season starts, Wetter plans its weather: rain, hail, late and early frosts, heatwaves, blizzards and thunderstorms. The same world always gets the same weather.

- Harmful events never follow each other directly. There is at least one calm day between them. Thunderstorms do not count as harmful.
- In the first four days of a new world, nothing harmful happens, whatever season it starts in.
- With 36 days per season, a late frost can come until the end of day 18 of spring, and an early frost from day 16 of fall. Outside of these days, only the season brings frost.
- Only dimensions with seasons and a sky have weather events, so there are none in the Nether and the End.

**Warnings** come at least 2 minutes before an event starts:

- **On the screen,** an icon with the name of the event and the time until it starts appears below the season. While the event lasts, it shows how much is left. The same text also appears once above the hotbar. For a heatwave and a blizzard, it also says what helps.
- **A sound** tells you once per event, wherever you are in the dimension, also underground. It has a subtitle and follows the volume for weather.
- **The sky and the horizon** slowly change their colour, and stay that way until the event is over. At night you hardly see it. With night vision, blindness or darkness, under water and in some boss fights, the colours stay as they are.
- **If you join or come back** in the middle of a warning or an event, you see it too. Sleeping does not shorten a warning, a frost or a heatwave, but it ends a running thunderstorm, hail or blizzard. If an event is cancelled, its icon disappears at once.

You can turn off each part. Open Mods in the pause menu, select Raureif: Wetter and click Config, or edit `config/raureif_wetter-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `warnings.hud` | Icon and time left, and the text above the hotbar, which the narrator also reads | `true` |
| `warnings.sound` | A sound once per event | `true` |
| `warnings.sky` | Another colour for the sky and the fog | `true` |
| `blizzard.fog` | How thick the fog of a blizzard is, from 0 to 100. With 100, you see 32 blocks far, and with 50 about 80 blocks if you usually see 192. 0 turns it off. | `100` |

Shader packs that draw their own sky or fog may ignore the colour and the fog. Falling grains of hail are only drawn with the video setting Particles at All.

### Hail and frosts

Both are announced, and both only slow your farm down. **They never harm players, animals or buildings.** This is what protects your crops:

| Protection | Hail | Late or early frost | Usual cold | Heat |
| --- | --- | --- | --- | --- |
| Open sky | No | No | No | No |
| Heat source alone | No | No | No | No |
| Roof, for example of glass | **Yes** | No | A little | A little |
| Roof and a heat source within 8 blocks | **Yes** | **Yes** | **Yes** | A little |

**Hail** lasts 2 to 4 minutes, in spring and summer.

- **Each crop under the open sky loses one growth stage,** once per storm. A crop in its first stage stays as it is, and none is ever uprooted. So harvest what is ripe when the warning comes.
- **Hit are** wheat, carrots, potatoes, beetroot, melon and pumpkin stems, torchflowers and pitcher plants while they grow, sweet berries, cocoa, and most crops from other mods. **Not hit are** melons, pumpkins and stems that carry one, saplings, sugar cane, cactus, bamboo and nether wart.
- **As a roof counts** everything that keeps off rain: glass, panes, leaves, slabs, trapdoors, also open ones, and water. Carpets, snow, rails and torches do not count. Glass never breaks.
- **It only falls where it would rain:** not in deserts, and not where it is 0 °C or colder.
- **It leaves ice,** about 12 pieces around each player per storm. They lie on firm ground, not on fields, in water or on machines, and vanish after 5 minutes like all items.
- **Only near you:** within 128 blocks of a player. Fields that nobody is near lose nothing, and nothing is made up for later.

**Late and early frosts** last one day, which is 20 minutes of play, and make it 8 °C colder. What stops depends on the place:

| Place | By day during a frost | Crops under the open sky |
| --- | --- | --- |
| Plains | -2 to 5 °C | Stop |
| Jungle | 1 to 8 °C | Stop, or nearly so in early fall |
| Taiga | -13 to -6 °C | Have not started yet, or are done for the year |
| Desert | 22 to 29 °C | Grow even faster |

- **A roof alone does not keep out a frost.** It needs a heat source too, such as a lit campfire. In a desert, a roof still gives shade during a frost.
- **Crops only pause.** They lose no stage, and go on when the frost is over. They refuse bone meal while they stand still. To see how it is in a place, run `/raureif growth`.
- **Still water** can freeze from the shore inwards where it is 0 °C or colder by day, in plains in about four of ten frosts. Farmland without crops can then dry out. Flowing water stays liquid. A heat source helps here too. See [Ice](#ice).
- **Bees** fly home where it gets below 6 °C, unless their hive has a roof and a heat source.
- **Players** with Hitze feel the cold too, but it never costs them health, and any roof is enough in most places. See [Heat and cold with Hitze](#heat-and-cold-with-hitze).
- **Sleeping** does not make a frost shorter.

**How much does it cost?** Together with heatwaves, a watered field in plains loses about 2 to 5% of the harvests of a year. See [Heatwaves](#heatwaves). In places as cold as snowy plains, which have fewer than 4 harvests a year, hail can take more than a quarter in a bad year.

### Heatwaves

A heatwave makes it **12 °C warmer** for 1 to 1.5 days, which is 20 to 30 minutes of play. There are 3 to 6 each summer, and the sky stays dry. It is a trade: **good for fields with water, bad for dry ones.**

| Speed of wheat in the middle of summer | Usually | Heatwave, dry farmland | Heatwave, wet farmland |
| --- | --- | --- | --- |
| Plains, 24 °C, then 36 °C | 1.0× | 0.4×, below a roof 0.9× | **1.25×** |
| Desert, 48 °C, then 60 °C | 0, below a roof 0.6× | 0, below a roof 0.3× | 0, below a roof 0.8× |
| Snowy plains, 8 °C, then 20 °C | 0.75×, below a roof 1.0× | 1.2× | **1.5×** |

- **On wet farmland, the heat does no harm.** A crop grows as fast as in the usual or the current temperature, whichever is better, and 1.25 times as fast on top. Where it would not grow in either of them, it still does not. Rain adds nothing to that.
- **Wet farmland** has water within 4 blocks, or has been rained on a short time ago. The block right below the crop counts. Farmland of other mods works too if it is based on that of vanilla.
- **Everything else counts as dry:** sweet berries, glow berries, cocoa and saplings only follow the temperature, also above farmland.
- **Farmland without water dries almost twice as fast,** in about 4.5 minutes instead of 8. With water within 4 blocks, it always stays wet. A dry field in rows also grows at less than half the speed in vanilla, so water pays off twice.
- **Bone meal** works on wet farmland wherever the crop would grow without the heatwave.
- **Snow and ice** melt as if there were no heatwave, so mountains stay white. Bees that rest stay in their hive.
- **Sleeping** does not make it shorter.

**With Hitze, a heatwave can kill you.** Animals, villagers and monsters are never harmed. This is how long you can stay outside by day in the middle of summer, without any gear:

| Place | Open sky, until 100% | Below a roof |
| --- | --- | --- |
| Plains | 8:20 minutes | No limit |
| Jungle | 4:46 minutes | No limit |
| Desert, savanna, badlands | 1:12 minutes | 6:04 minutes |
| Taiga, snowy plains, snowy mountains | No limit | No limit |

From 100% on, you lose half a heart every 4 seconds. See [Heat and cold with Hitze](#heat-and-cold-with-hitze). So when the warning comes:

- **In most places, go below a roof.** A house, a cave or a tree is enough. At night, it is mild in plains.
- **In a desert, savanna or badlands, a house is only enough with two [cool linings](#warm-and-cool-clothes-with-hitze).** Without them, get into water, which stops all heat, or dig a cellar below y = 40, where it is always 12 °C.
- **On the way,** each water bottle takes away 25%, and Fire Resistance protects you as long as it lasts.

**How much does weather cost a farm?** With 36 days per season, wheat in rows without a roof in plains loses this share of its harvests in a year to all weather events together:

| Field | On average | In a bad year |
| --- | --- | --- |
| Rows, with water | 2% | 7% |
| Rows, without water | 7% | 12% |
| Without gaps between the rows, with water | 5% | 12% |
| Without gaps, without water | 9% | 17% |

### Blizzards

A blizzard makes it **10 °C colder**, wherever rain or snow can fall, for half a day to a day, which is 10 to 20 minutes of play. There are 3 to 9 each winter. It is hard to see, and the snow gets deep fast.

| Where | What happens |
| --- | --- |
| Plains, forests, jungles, swamps, beaches, mountains, and everything colder | It snows, with fog and wind. Lakes and rivers without a current close. |
| Oceans, except for frozen ones | It snows, with fog and wind, but the water stays open. |
| Deserts, savannas, badlands, the void, and all other biomes where nothing ever falls | **No harm:** no cold, no danger, no snow, no ice and no thicker fog. Only bees stay in, as while it rains anywhere. Players there still get the warning with its icon and the other colour of the sky, in case they travel. |
| Other places above 10 °C, such as warm biomes of other mods, or most places if an operator starts one in summer | Cold rain instead of snow, without fog, wind or ice. |
| Below a roof or underground | No fog, and the wind is quieter. |
| Nether, End, and dimensions with the rain of the Overworld | No blizzards. The latter get its snow, but not its cold. |

- **Fog** slowly closes in to 32 blocks, within 5 seconds, and lifts as slowly when you go below a roof. It never hides anything closer, and spectators have none. You can make it thinner with the setting `blizzard.fog`, see [Weather events](#weather-events).
- **The snow** grows about twice as fast as usual, up to the same 4 layers. It does not drift, and it leaves out the same blocks as always:

| Average depth on bare ground after | 10 minutes | 15 minutes | 20 minutes |
| --- | --- | --- | --- |
| Usual snowfall | 1.4 layers | 1.8 layers | 2.2 layers |
| Blizzard | 2.6 layers | 3.4 layers | 3.7 layers |

- **Crops** below a roof alone stop, also in plains. With a heat source, they grow as usual.
- **It only exists while it is in the sky.** If players sleep, or if an operator uses `/weather clear`, the cold, the fog and the danger are gone too, and this blizzard does not come back.

**With Hitze, a blizzard can kill you.** Animals, villagers and monsters are never harmed. This is how long it takes in the middle of winter until you are at 100%, by day and at night, without any gear:

| Place | Open sky | Below a roof | Within 8 blocks of a lit campfire |
| --- | --- | --- | --- |
| Plains | 2:47 / 1:52 | No limit / 22:14 | No limit |
| River, ocean | 1:52 / 1:24 | 22:14 / 7:25 | No limit |
| Jungle | 3:43 / 2:14 | No limit | No limit |
| Taiga | 1:27 / 1:09 | 8:20 / 4:46 | No limit |
| Snowy plains | 1:12 / 0:59 | 5:08 / 3:31 | No limit |
| Frozen peaks | 0:48 / 0:42 | 2:29 / 2:02 | No limit |
| Desert, savanna, badlands | No limit | No limit | No limit |

The times are in minutes and seconds, at y = 80 or below. From 100% on, you lose half a heart every 4 seconds: after 39 seconds you have 5 hearts left, and after 1:19 minutes it kills you on Hard. If you are not hungry, healing slows that down. So when the warning comes:

- **Go home and light a fire.** Below a roof with a lit campfire, furnace or another heat source within 8 blocks, you can wait as long as you like, in every place.
- **On the way, a campfire is enough,** also without a roof. Snow does not put it out. So carry one in winter.
- **Water and Fire Resistance do not help** against cold. A cellar below y = 40 does.
- **Warm clothes** give you more time, and below a roof you often need no fire then. See [Warm and cool clothes](#warm-and-cool-clothes-with-hitze).
- **Sleeping** ends it, if you have a bed in a safe place and it is night. Bring your fire: two minutes of warning are enough for that.

### Heat and cold with Hitze

Without any gear, you are comfortable from 0 to 32 °C. Where it is colder or hotter, your exposure rises from 0 to 100%, the faster the further it is from that range. Once you are comfortable, it falls again, from 75% to 0 in 38 seconds. **Everyday cold and heat are only a nuisance and stop at 75%.** To check a place, stand there and run `/raureif warmth`. Every player can use it, and it tells you what helps first.

| From | Too hot | Too cold |
| --- | --- | --- |
| 25% | The edge of the screen turns orange | Frost at the edge of the screen |
| 50% | You get hungry 1.5 times as fast from what you do | You walk 10% slower |
| 75% | You also mine 20% slower | You also mine 20% slower |
| 100%, only in dangerous weather | You also lose half a heart every 4 seconds | You also lose half a heart every 4 seconds |

The slower walking and mining and the hunger end when you are 5% below their start. The edge of the screen clears below 25%, and the damage ends below 100%.

**What helps**

| | Against cold | Against heat |
| --- | --- | --- |
| **A roof**, such as a house, glass or a tree | Brings the temperature halfway to 15 °C. Enough down to -15 °C outside. | The same. Enough up to 49 °C outside. |
| **Underground**, below y = 40 with a roof | Always 12 °C | Always 12 °C |
| **A heat source** within 8 blocks, such as a lit campfire or furnace, fire, lava or magma | Enough in any cold, also without a roof and through walls | No |
| **Touching water** | No, but it does not make you colder | Enough in any heat |
| **Drinking a water bottle** | No | Takes away 25% at once |
| **Fire Resistance** | No | Enough in any heat |
| **[Linings](#warm-and-cool-clothes-with-hitze)** in your armour | Warm ones, and leather armour | Cool ones |

So build a roof first, and light a fire where that is not enough. Torches and lava buckets in your hand do nothing. In a late or early frost, any roof is enough in plains and warmer places. In snowy plains, and at night in a taiga, light a fire too.

**How long you can stay outside**, by day and at night, until 25%. It takes twice as long until 50%, and three times as long until 75%:

| Place | Day 1 of spring | Middle of spring and fall | Middle of summer | Middle of winter |
| --- | --- | --- | --- | --- |
| Plains | No limit / 2:05 | No limit | No limit | 4:10 / 1:03 |
| Taiga | 0:56 / 0:34 | No limit / 1:24 | No limit | 0:39 / 0:27 |
| Snowy plains | 0:36 / 0:25 | 1:40 / 0:46 | No limit | 0:28 / 0:21 |
| Desert | No limit | 2:47 / no limit | 0:32 / 0:50 | No limit |
| Jungle | No limit | No limit | No limit | No limit / 1:40 |
| Frozen peaks | 0:18 / 0:15 | 0:27 / 0:20 | 1:24 / 0:42 | 0:16 / 0:14 |
| Nether | 2:47 | 2:47 | 2:47 | 2:47 |

The times are in minutes and seconds, at y = 80 or below. Higher up it gets colder.

- **The first 5 minutes** in a world and after each respawn, you feel nothing. Only time in the game counts.
- **In plains, jungles and deserts, any roof is enough all year** without special clothes, except in a desert, savanna or badlands during a [heatwave](#heatwaves), and in plains in the night of a [blizzard](#blizzards). In snowy plains, you also need a fire on most days in winter, and at night from late fall to early spring. In a taiga, you need one in winter nights, also by day during a blizzard. In frozen peaks, you need one for most of the year.
- **In the Nether,** it is too hot everywhere, and a roof does not help. Wear one [cool lining](#warm-and-cool-clothes-with-hitze), bring water bottles or Fire Resistance, or live with the effects: it never harms you there.
- **Dangerous weather** means [heatwaves](#heatwaves) and [blizzards](#blizzards). A heatwave only makes heat dangerous, and a blizzard only cold. Frosts and hail never cost you health.
- **Damage** follows the rules of hunger: it stops at 5 hearts on Easy and at half a heart on Normal, and can kill you on Hard and in Hardcore. There is none on Peaceful. The armour value and enchantments do not help against it, but a totem works. [Linings](#warm-and-cool-clothes-with-hitze) only delay or prevent that it comes so far.
- **In Creative and Spectator,** you feel nothing. Heat and cold never harm animals, villagers and monsters. Animals can only gain from a [comfortable barn](#comfortable-animals-with-hitze).
- **Powder snow** freezes you as in vanilla, and leather armour protects you from that as always. While that costs you health, Hitze does not take any in addition.

An icon below the season shows how cold or hot you are, and whether it gets worse. To change what you see, open Mods in the pause menu, select Raureif: Hitze and click Config, or edit `config/raureif_hitze-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `display.hud` | Shows the icon and the text | `true` |
| `display.screenEdge` | Strength of the frost and the orange edge, from 0 to 100. 0 turns it off. | `100` |
| `display.protectionTooltip` | Tooltips show the lining of armour, and how much an item protects | `true` |
| `display.inventoryRange` | The inventory shows the coldest and the hottest that you can stand | `true` |

The edge does not move or flicker, and it is below all texts and menus. The setting Distortion Effects of the game does not change it.

### Warm and cool clothes with Hitze

You can put a lining into any armour for players, one per piece. **It replaces the fire, not the house:** with four warm linings, a roof alone is enough in a blizzard nearly everywhere. But outside, where it is really cold, you only win a minute or two.

| Worn | Comfortable from | Up to |
| --- | --- | --- |
| Nothing, or most armour without linings | 0 °C | 32 °C |
| Each **warm lining**: 2 wool, and 1 rabbit hide or leather between them | 3 °C lower | 1 °C lower |
| Each **cool lining**: 2 string, and 1 paper between them | 1 °C higher | 3 °C higher |
| Each piece of leather armour | 1 °C lower | No change |
| Four warm linings | -12 °C | 28 °C |
| Four warm linings in leather armour | -16 °C | 28 °C |
| Four cool linings | 4 °C | 44 °C |
| Two of each | -4 °C | 36 °C |

**To put one in,** use a smithing table: the armour in the middle, the lining on the right, and nothing in the place for the template. A new lining replaces the old one, which is lost. You cannot take one out.

This is how long you can stay in dangerous weather until 100%, by day and at night, at y = 80 or below:

| Blizzard, middle of winter | No gear | Four warm linings | The same, below a roof |
| --- | --- | --- | --- |
| Plains | 2:47 / 1:52 | No limit / 5:34 | No limit |
| Taiga | 1:27 / 1:09 | 3:02 / 1:58 | No limit |
| Snowy plains | 1:12 / 0:59 | 2:05 / 1:31 | No limit |
| Frozen peaks | 0:48 / 0:42 | 1:07 / 0:56 | 22:14 / 7:25 |

| Heatwave, middle of summer | No gear | Four cool linings | The same, below a roof |
| --- | --- | --- | --- |
| Plains | 8:20 / no limit | No limit | No limit |
| Desert, savanna, badlands | 1:12 / 1:31 | 2:05 / 3:20 | No limit |

- **In a desert,** two cool linings and a roof are enough in every heatwave. **In the Nether,** one cool lining is enough everywhere.
- **Wear what fits the season.** Four warm linings halve your time in a heatwave in plains, to 4:10, and make a house in a desert too hot in summer.
- **The inventory shows** what you can stand, to the right of the button for the recipe book. Tooltips show what each piece does. Neither shows any degrees in Creative. Where players do not feel heat and cold, linings do nothing. Their tooltip then says so, and the smithing table does not use them up.
- **Elytra, pumpkins and heads** cannot have a lining. Animals and monsters gain nothing from one.

| What you do with the armour | The lining |
| --- | --- |
| Upgrade to netherite, trim, dye, enchant, repair with material or Mending, trade | Stays |
| Combine two pieces in an anvil or a grindstone | The one of the first piece stays |
| Combine two pieces in the crafting grid | Is lost, like enchantments and trims |

### Comfortable animals with Hitze

Below a roof and at a temperature that they like, animals grow up and can breed again **1.5 times as fast**. That is all it does: heat and cold never harm or slow down an animal, and outdoors everything is as in vanilla.

| | In vanilla and outdoors | In a comfortable barn |
| --- | --- | --- |
| A baby grows up | 20 minutes | About 13 minutes |
| A baby sniffer grows up | 40 minutes | About 27 minutes |
| Parents can breed again | 5 minutes | About 3 minutes 20 seconds |

**A barn needs a roof.** It brings the temperature by day halfway to 15 °C. If that is still too cold, add a heat source within 8 blocks, such as a lit campfire. Nights make no difference. This is what animals like, below the roof:

| Animals | Comfortable at | So the days outside can have |
| --- | --- | --- |
| Goats, foxes, polar bears | -15 to 12 °C | -45 to 9 °C |
| Camels, armadillos, striders, hoglins | 15 to 40 °C | 15 to 65 °C |
| All others, also from other mods | 10 to 25 °C | 5 to 35 °C |

For all others, such as cows, that means:

| Place | Barn | Barn with a heat source |
| --- | --- | --- |
| Plains | Comfortable for about two thirds of the year, not in winter | All year |
| Desert | Half of the year, too hot around summer | The same. There is no way to cool a barn yet. |
| Snowy plains | Around summer only | All year |
| Below y = 40, with a roof | All year, also for goats, foxes and polar bears | All year |
| Nether | Never. Its ceiling is not a roof that you have built. | Never |

- **Green particles** around an animal show that it has just gained some time, about every 40 seconds. Adults that can already breed have none.
- **To check a place,** stand there and run `/raureif warmth`. The last line is about ordinary animals such as cows, not about goats or camels.
- **Trees** count as a roof, and so does water above an animal that dives.
- **Bees** are left out, because they have [rules of their own](#bees-in-winter) with Wetter. Tadpoles, all eggs, wool and milk are as in vanilla, and so are villagers. Turtles drop their scute when they grow up, so also sooner.
- **A frost or a blizzard** never harms an animal. It can pause the gain, or start it for animals that like the cold.

### Advancements

Raureif has a tab of its own among the advancements, with one for each season. Wetter and Hitze add theirs to it:

- **Seasons** count for everybody who is online, wherever you are.
- **Weather events** count if you are under the open sky while one is running. You can also come out late. Hail, snow and thunderstorms must really fall where you stand, so go somewhere else than a desert. You only see these advancements once you have earned them.
- **A few others** are about a greenhouse in the cold, a comfortable barn, linings, and a campfire in a blizzard.

Weather events that an operator starts do not count, except for the campfire.

### Other season mods

Only one season mod can run at a time. If one of these is installed too, all Raureif mods switch themselves off:

- Serene Seasons (`sereneseasons`)
- Homeostatic Seasons (`homeostaticseasons`)
- Ecliptic Seasons (`eclipticseasons`)

The game still starts, but Raureif has no effect, and a warning asks you to uninstall one of the two. Players see it before the main menu, unless NeoForge's load warnings are turned off. Operators and the owner of a singleplayer world also see it in the chat when they join. Servers write it to the log. Any player can run `/raureif` to see the reason.

Your worlds stay safe. Once the other mod is gone, the calendar continues from the date where it stopped. On a server, only the mods installed there count.

Raureif does not recognise any other season mod and would run alongside it, so you would have two kinds of seasons at once. If you find one, please [report it](https://github.com/AstralJaeger/Raureif/issues).

### Other temperature mods

If the server also has another mod with a body temperature, such as Cold Sweat or Tough As Nails, you only feel the heat and cold of that mod. So you never suffer twice for the same reason:

- **Off** are the exposure of Hitze with all its effects, its display, and the protection of linings and leather armour. Linings stay in your armour, and work again if the other mod is gone.
- **Everything else goes on:** the seasons, the weather, crops, and [comfortable animals](#comfortable-animals-with-hitze). When Wetter warns of a heatwave or a blizzard, the other mod decides what that means for you.

`/raureif warmth` tells every player if this is the reason. If you host the world, see [which mods Hitze knows and how to change this](#hitze-next-to-other-temperature-mods).

## Use the API

The BOM keeps the versions of all Raureif artifacts aligned:

```kotlin
dependencies {
    compileOnly(platform("io.github.astraljaeger.raureif:raureif-bom:<version>"))
    compileOnly("io.github.astraljaeger.raureif:raureif_kern-api")
    compileOnly("io.github.astraljaeger.raureif:raureif_wetter-api") // only for weather events
    compileOnly("io.github.astraljaeger.raureif:raureif_hitze-api") // only for heat and cold that players feel
}
```

Alphas are on [GitHub Packages](https://github.com/AstralJaeger/Raureif/packages), which needs a GitHub token. Betas and releases go to Maven Central.

```java
if (ModList.get().isLoaded("raureif_kern")) {
    float celsius = ClimateApi.get().temperature(level, pos);
}
```

Use `dayTemperature` for anything that should not change twice a day, such as the growth of plants. It is the same without the colder nights. This method is experimental and can still change.

Which question to ask:

| You want to know | Ask |
| --- | --- |
| Does rain reach this place? | `level.isRainingAt(pos)`, as without Raureif. With Wetter, it is false where it snows. |
| Does rain or snow fall somewhere in the dimension? | `level.isRaining()` |
| How cold is it, for a rule of the game? | `ClimateApi.get().temperature(level, pos)`, on the server |
| How cold is it usually by day on another date? | `ClimateApi.get().usualDayTemperature(level, pos, calendarTime)`, on the server. Without events and modifiers. Experimental. |
| How cold is it usually at night on another date? | `ClimateApi.get().usualNightTemperature(level, pos, calendarTime)`, on the server. Experimental. |
| Is it night for the temperature now? | `ClimateApi.get().isNight(level)`, on the server. Experimental. |
| How cold is it, for something the player sees or hears? | `ClimateApi.get().clientTemperature(level, pos)`, on the client |

- **Do not ask the biome** for rain or snow on the server. `Biome.getPrecipitationAt` still gives the answer of vanilla there. On a client, it matches what the player sees, but only on the client thread. Close to 0 °C, that is a mix of rain and snow.
- **`clientTemperature` is meant for the surroundings of the player.** Modifiers and conditions count at the position of the player, so far away it can be wrong if one of them depends on the place. It follows the server with a delay of up to 10 seconds, and is `NaN` while it is unknown, for example shortly after joining or while Raureif is switched off on the server. It is experimental and can still change.
- **If your climate modifier asks for rain,** `isRainingAt` gives it the answer of vanilla while Wetter is working out whether it rains or snows. Otherwise the two would ask each other for ever.

Keep code that uses the API in its own class, so your mod still loads without Raureif.

Raureif is switched off next to [another season mod](#other-season-mods). All methods can still be called then: both temperatures are always 15 °C and `season` returns null. If your mod adds something to Raureif, check this on the server before anything it does there:

```java
if (!ClimateApi.get().isActive()) {
    return;
}
```

Client code does not need the check. It should only show what the server sends, because the server can have other mods than the client.

### Conditions

A condition is a named state of a dimension, such as rain or a heatwave. Kern reports the vanilla weather as `ClimateApi.RAIN` and `ClimateApi.THUNDER`. Several conditions can be active at the same time.

Your mod can add its own. Register it once during mod setup. Kern asks it in every tick whether it is active, and adds its temperature for as long as it is. This example makes the Overworld 5 °C warmer during the last two days of every summer:

```java
public final class LateHeat implements ClimateCondition {
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("yourmod", "late_heat");

    // Call this in the constructor of your mod, if Kern is loaded.
    static void register() {
        ClimateApi.get().registerCondition(ID, new LateHeat());
        NeoForge.EVENT_BUS.addListener(LateHeat::onConditionChanged);
    }

    @Override
    public boolean isActive(ServerLevel level) {
        SeasonInfo date = ClimateApi.get().season(level);
        return level.dimension() == Level.OVERWORLD
                && date != null
                && date.season() == Season.SUMMER
                && date.dayOfSeason() > date.seasonLength() - 2;
    }

    @Override
    public float offset(ServerLevel level, BlockPos pos) {
        return 5f;
    }

    private static void onConditionChanged(ConditionChangedEvent event) {
        if (event.isActive() && event.getCondition().equals(ID)) {
            event.getLevel().players().forEach(
                    player -> player.sendSystemMessage(Component.literal("Summer is not over yet.")));
        }
    }
}
```

- To ask instead of waiting for the event, use `ClimateApi.get().conditions(level).contains(ClimateApi.RAIN)`.
- `RAIN` means that rain or snow falls somewhere in the dimension. Deserts stay dry, and a roof still protects. For a single place, ask `level.isRainingAt(pos)`. With Wetter, the answer for the same place is remembered for up to a second. A condition that starts or ends counts at once, but a `ClimateModifier` that changes suddenly takes that long.
- There is no event for conditions that are already active when a world is loaded, and none when it is closed.
- Kern notices at the end of a tick that a condition has ended. Until then it can still ask for the temperature, so `offset` must return 0 then instead of failing.
- If your condition throws an error, Kern logs it and switches the condition off in that dimension until the world is loaded again.
- Do not ask for the temperature or the conditions inside your condition. The date is fine.
- `/raureif climate` shows the translation `condition.yourmod.late_heat`, or the ID if there is none.
- If your condition is a danger for players, such as a heatwave, also override `isDangerous()` and return true. With Hitze, they can then lose health in it, so warn them some minutes before. `ClimateApi.get().dangerousOffset(level, pos)` tells how many degrees come from such conditions. Both are experimental.

### HUD lines

Your mod can show a line with an icon below the season, without having to find a free place on the screen. Kern draws it in the corner that the player has chosen, and hides it with F1 and F3. This part of the API is experimental and can still change.

```java
@Mod(value = "yourmod", dist = Dist.CLIENT)
public final class YourModClient {
    // The file is assets/yourmod/textures/gui/sprites/thirst.png, with 16 x 16 pixels.
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath("yourmod", "thirst");

    private static int shownThirst = -1;
    private static HudLine line;

    public YourModClient() {
        ClimateApi.get()
                .registerHudLine(ResourceLocation.fromNamespaceAndPath("yourmod", "thirst"), YourModClient::line);
    }

    private static HudLine line() {
        int thirst = ClientThirst.percent(); // your own value
        if (thirst == 0) {
            return null; // nothing to show
        }
        if (thirst != shownThirst) {
            shownThirst = thirst;
            line = new HudLine(ICON, Component.translatable("hud.yourmod.thirst", thirst));
        }
        return line;
    }
}
```

- **Kern asks in every frame.** So keep the line and only build a new one when something has changed, as in the example.
- Keep the text short, because it is not wrapped. Lines of several mods are sorted by their ID, so those of one mod stay together.
- If your code throws an error, Kern logs it and hides the line until the game is started again.

### Weather events

Wetter has an API of its own, `raureif_wetter-api`. It tells you which weather event is announced or running, and lets you prevent it. It is experimental and can still change. Check that `raureif_wetter` is loaded before you use it.

| You want to | Use |
| --- | --- |
| Know what is announced or running | `WeatherApi.get().currentEvent(level)`, fast enough for every tick |
| Know what comes next this season | `WeatherApi.get().nextEvent(level)`. **Please do not show it to players for free:** in Raureif, a forecast has to be earned, for example with a weather station. |
| Hear of an event right before players are warned, or prevent it | `WeatherAnnouncedEvent`, which can be cancelled |
| Hear that it starts or ends | `WeatherStartedEvent`, `WeatherEndedEvent` |
| Protect a crop from hail | `HailDamageCropEvent`, which can be cancelled |
| Know how cold a frost makes a place | `ClimateApi.get().temperature(level, pos)` of Kern, which includes it |
| Know in Kern's terms that a frost is active | `ClimateApi.get().conditions(level)` contains `raureif_wetter:late_frost` or `raureif_wetter:early_frost` |

```java
// In the constructor of your mod, if Wetter is loaded: NeoForge.EVENT_BUS.register(WeatherExample.class);
public final class WeatherExample {
    /** No early frost in the first year of a world. */
    @SubscribeEvent
    public static void onAnnounced(WeatherAnnouncedEvent event) {
        if (event.getEvent().type() == WeatherEventType.EARLY_FROST
                && ClimateApi.get().season(event.getLevel()).year() == 1) {
            event.setCanceled(true);
        }
    }

    /** Moss below the soil keeps a crop safe from hail. */
    @SubscribeEvent
    public static void onHail(HailDamageCropEvent event) {
        if (event.getLevel().getBlockState(event.getPos().below(2)).is(Blocks.MOSS_BLOCK)) {
            event.setCanceled(true);
        }
    }

    /**
     * For a weather station that players have to build: the redstone signal while an event is announced or running, and a
     * weaker one if the next event starts within a day.
     */
    public static int signal(ServerLevel level) {
        if (WeatherApi.get().currentEvent(level) != null) {
            return 15;
        }
        WeatherEventInfo next = WeatherApi.get().nextEvent(level);
        long now = ClimateApi.get().calendarTime(level);
        return next != null && next.start() - now <= 24_000 ? 7 : 0;
    }
}
```

- **The order** is always announced, started, ended. If an event is called off after the warning, `WeatherEndedEvent` follows at once, and its `hasStarted()` is false. Only if an operator starts an event while another one runs, the new one is announced before the old one ends. Your listener may use these commands too. What it starts or stops then counts from the next tick on.
- **If you cancel `WeatherAnnouncedEvent`,** the event is removed from the saved plan. Nobody is warned, nothing takes its place, and the sky stays dry for that time. If an operator has started it with the command, the command says that a mod does not allow it, and nothing else changes.
- **After a restart,** nothing is announced or started twice. Ask `currentEvent` for an event that is already running.
- **`HailDamageCropEvent`** has the position and the crop before and after. You can only cancel it. To do something else, change the block yourself: Wetter then leaves it alone.
- All times are ticks of `ClimateApi.get().calendarTime(level)`.
- Thunderstorms and blizzards are only reported while they are in the sky. If `/weather clear` keeps a thunderstorm away, it ends, and it is announced again if it comes back. A blizzard does not come back.
- During a heatwave, `ClimateApi.get().conditions(level)` contains `raureif_wetter:heatwave`, and `dangerousOffset` returns 12. In a blizzard, it is `raureif_wetter:blizzard` and -10. The cold begins one tick after the snow. In biomes without rain and snow, such as deserts, `dangerousOffset` stays 0 in a blizzard, although the condition is active in the whole dimension.
- Everything is on the server only. While Raureif is [switched off](#other-season-mods), there are no events and both queries return null.

### Heat and cold

Hitze has an API of its own, `raureif_hitze-api`. It tells you how cold or hot a player is. It is experimental and can still change. Check that `raureif_hitze` is loaded before you use it.

| You want to | Use |
| --- | --- |
| Know how cold or hot a player is | `ExposureApi.get().exposure(player)`, from -100 for cold to 100 for heat |
| Know which effects a player has | `ExposureApi.get().stage(player)` |
| Know what a player can stand | `ExposureApi.get().comfortRange(player)` |
| Hear when a stage begins or ends | `ExposureStageChangedEvent` |
| Prevent a loss of health | `ExposureDamageEvent`, which can be cancelled |
| Protect a player from cold and heat | `ComfortRangeEvent`, or the data map [`raureif_hitze:protection`](#protection-of-armour) |
| Show it on a client | `ExposureApi.get().clientExposure()`, in steps of 5 |
| Make a place warmer or colder | `ClimateApi.get().registerModifier` of Kern, or the block tag `raureif_kern:heat_sources` |

```java
// In the constructor of your mod, if Hitze is loaded: NeoForge.EVENT_BUS.register(ExposureExample.class);
public final class ExposureExample {
    /** A hint above the hotbar when the cold begins to slow a player down. */
    @SubscribeEvent
    public static void onStageChanged(ExposureStageChangedEvent event) {
        if (!event.isHot()
                && event.getPrevious() == ExposureStage.NOTICEABLE
                && event.getCurrent() == ExposureStage.STRONG) {
            event.getPlayer().displayClientMessage(Component.literal("Find some warmth!"), true);
        }
    }

    /** Somebody who holds a blaze rod loses no health to the cold. */
    @SubscribeEvent
    public static void onDamage(ExposureDamageEvent event) {
        if (!event.isHot() && event.getPlayer().isHolding(Items.BLAZE_ROD)) {
            event.setCanceled(true);
        }
    }

    /** A suit that protects from cold and heat, but only while it has energy. */
    @SubscribeEvent
    public static void onComfortRange(ComfortRangeEvent event) {
        ItemStack suit = event.getPlayer().getItemBySlot(EquipmentSlot.CHEST);
        IEnergyStorage energy = suit.getCapability(Capabilities.EnergyStorage.ITEM);
        if (energy != null && energy.getEnergyStored() > 0) {
            event.addColdProtection(34);
            event.addHeatProtection(28);
        }
    }

    /** For a thermometer: how far a player is from comfort, from 0 to 15. */
    public static int needle(ServerPlayer player) {
        return Math.round(Math.abs(ExposureApi.get().exposure(player)) / 100 * 15);
    }
}
```

- **All methods are fast** enough for every tick. The exposure changes once per second.
- **`ExposureStageChangedEvent`** also comes when a player dies, changes to Creative, or a server switches Hitze off. It does not come when a player joins, so ask `stage` then.
- **`ExposureDamageEvent`** comes before each half heart, every 4 seconds. NeoForge's events for damage follow as usual, with the damage types `raureif_hitze:heat` and `raureif_hitze:cold`.
- **`ComfortRangeEvent`** comes once per second for each player who feels heat and cold, so a listener must be fast. It only comes on the server. All parts add up: your degrees, armour and linings. With it, a mod can also count what is worn in slots of other mods, such as those of Curios. Hitze itself only looks at the four usual ones. Degrees that are infinite or not a number are ignored.
- **The effects are attribute modifiers** with the IDs `raureif_hitze:cold` for walking and `raureif_hitze:exposure` for mining. They multiply the value, so yours and theirs add up. They are never saved.
- Everything except `clientExposure` is on the server only. While Raureif is [switched off](#other-season-mods), or Hitze leaves heat and cold to [another mod](#other-temperature-mods), there are no events, and everybody is comfortable.

## For pack makers

### Heat sources

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_kern:heat_sources` | Blocks that warm their surroundings | Campfires, furnace, blast furnace, smoker, fire, lava, magma block |

A block with a `lit` state only gives heat while it is lit. All other blocks in the tag always give heat, including machines that show their activity in another way. To add blocks, put a file at `data/raureif_kern/tags/block/heat_sources.json` in a datapack:

```json
{
  "values": ["minecraft:lava_cauldron"]
}
```

### Biome temperature

Every biome has a yearly average temperature, and the seasons move it up and down by up to 13 °C. The average comes from the vanilla temperature of the biome (20 × that value - 5), so biomes from other mods work without setup. To change one, put a file at `data/raureif_kern/data_maps/worldgen/biome/climate.json` in a datapack:

```json
{
  "values": {
    "#minecraft:is_savanna": { "temperature": 30 },
    "minecraft:plains": { "temperature": 18 }
  }
}
```

- `temperature` is the yearly average by day in °C, from -100 to 100, at y = 80 or below. For example, 18 for plains means 31 °C in the middle of summer and 5 °C in the middle of winter. Nights are 6 °C colder.
- In dimensions without seasons, the value applies all year, by day and at night. Altitude cooling applies there too.
- Keys are biomes or biome tags. If several entries match a biome, the last one counts, so put tags first. Packs that load later override earlier ones.
- `/reload` applies changes. If a value is invalid, the log shows an error and the whole file is skipped. A misspelled biome logs an error and only skips that entry. A misspelled tag is ignored without a message.
- To check a value, stand in the biome, away from its border, and run `/raureif climate`. It shows the temperature right now, followed by the value of the biome. Date, time and height do not matter for the second number. The command needs operator rights or cheats.
- With Wetter, it also decides [how well crops grow](#farming-with-wetter) there, and when it [snows instead of rains](#rain-snow-and-thunderstorms).
- Kern itself has an entry for the biome `minecraft:the_void`, with 11, so that it is as warm as plains. Your own entry replaces it.
- Only Raureif uses this value. It also decides where [water freezes](#ice), but not whether a biome has rain at all.

### Crop and sapling growth

Every plant that uses NeoForge's `CropGrowEvent` follows the temperature, so most crops from other mods work without setup. So does every sapling that extends the vanilla sapling or is in the block tag `#minecraft:saplings`, if it uses NeoForge's `BlockGrowFeatureEvent`. All of them, also those of vanilla, like the same temperatures. To change a plant, put a file at `data/raureif_wetter/data_maps/block/crop_growth.json` in a datapack:

```json
{
  "values": {
    "minecraft:spruce_sapling": { "grows": [-5, 35], "best": [4, 12] },
    "minecraft:melon_stem": { "grows": [12, 55], "best": [24, 34] },
    "minecraft:cactus": { "exempt": true }
  }
}
```

Here the spruce loves the cold, melons love the heat, and the cactus grows as in vanilla.

| Field | Meaning | If you leave it out |
| --- | --- | --- |
| `grows` | The plant only grows between these two temperatures in °C, by day | 6 and 44 |
| `best` | Between these two, it grows fastest. They must lie within `grows`. | 10 and 14 |
| `speed` | Multiplies its speed everywhere, from 0 to 100 | 1 |
| `exempt` | `true` makes the plant grow as in vanilla everywhere, whatever else the entry says | `false` |

- If you only set one of the two ranges and the usual values of the other do not fit, they move as little as possible.
- At its best temperatures, a plant grows at 1.5 times its `speed`. 1 is a third of vanilla speed. Nothing can grow faster than in vanilla.
- Below a roof, a crop never gets more than 1.0 times its `speed` from the milder temperature. With a heat source, it gets at least that much if it is colder than `best`. For cactus, chorus, kelp and vines, roof and heat are measured from the block above the plant, or below it for vines that hang down.
- Saplings never fall below 0.25 times their `speed`.
- In dimensions without seasons, only `speed` and `exempt` count.
- Keys are blocks or block tags, such as `#minecraft:crops`. If several entries match a block, only the last one counts, so put tags first. Packs that load later override earlier ones.
- `/reload` applies changes. If a value is invalid or a field is misspelled, the log shows an error and the whole file is skipped.
- To check an entry, stand in the plant and run `/raureif growth`. It then uses the temperatures of that plant. This does not work for saplings.
- If another mod forces a crop to grow or not to grow through the same event, that decision stays.

### Bone meal in cold and heat

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_wetter:crops` | Crops that refuse bone meal where it is too cold or too hot for them | `#minecraft:bee_growables` (all vanilla crops, sweet berries and glow berries), cocoa |

Blocks that extend the vanilla crop class count as well, even if they are not in the tag. To add others, put a file at `data/raureif_wetter/tags/block/crops.json` in a datapack.

A crop refuses bone meal where it would not grow because of the temperature: outside of its range `grows`, unless a roof or a heat source makes up for it. Glow berries consist of two blocks, `minecraft:cave_vines` and `minecraft:cave_vines_plant`, which need an entry each.

The tag has no influence on how fast a plant grows. Fertilisers from other mods follow the rule if they fire NeoForge's `BonemealEvent`, as bone meal does. Bees grow crops without asking for this rule, but they rest while nights freeze. In hot biomes and from heated hives, they can still grow crops where it is too cold or too hot.

### Hail

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_wetter:hail_proof` | Crops that hail does not harm | Glow berries |

Hail takes a stage from every crop that extends the vanilla crop class or is in the tag `raureif_wetter:crops`, and is not in `raureif_wetter:hail_proof`. To protect one, put a file at `data/raureif_wetter/tags/block/hail_proof.json` in a datapack. To add one, put it into `raureif_wetter:crops`, which also makes it refuse bone meal in the cold.

- The stage is the property `age` of the block, or whatever a crop of the vanilla class uses for it. Hail lowers it to the next value that exists, and never below the first. All other properties stay.
- **If in doubt, a crop is left alone:** without such a property, with a block entity, if it is two blocks high and not the vanilla pitcher plant, or if it counts its age in its own way. Mods can listen to an [event](#weather-events-1) to protect more crops.
- Nothing is dropped, and nothing next to the crop is updated, so observers do not notice it.

### Resting hives

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_wetter:resting_hives` | Hives whose bees rest while nights freeze | Bee nest, beehive |

To change it, put a file at `data/raureif_wetter/tags/block/resting_hives.json` in a datapack. Hives from other mods only work here if they release their bees with the code of the vanilla hive. Mods with their own hives, such as Productive Bees, keep working as before. Bees that belong to a hive outside the tag never rest.

When bees rest follows from the [biome temperature](#biome-temperature). For example, bees never rest in a biome with a yearly average of 19 or more.

### Water that stays liquid

| Tag | Meaning | Default |
| --- | --- | --- |
| Block tag `raureif_wetter:keeps_water_liquid` | Water does not freeze next to these blocks, also diagonally | Sugar cane, frogspawn |
| Biome tag `raureif_wetter:water_stays_liquid` | Biomes where water never freezes | All oceans except frozen ones |

For example, this file at `data/raureif_wetter/tags/block/keeps_water_liquid.json` in a datapack protects the water at a pump:

```json
{
  "values": ["yourmod:pump"]
}
```

With the setting `snow.iceDistance`, water stays liquid around everything with a block entity. Heat sources come from the tag [`raureif_kern:heat_sources`](#heat-sources).

Wetter stores in each chunk which ice it has made. It forgets ice that anything else replaces, and all ice of a chunk that was saved while Raureif was switched off. Forgotten ice stays until a player breaks it, except in the surface of deeper water.

Each chunk also stores until when its snow and ice are up to date, and each dimension stores when it was night and when it rained in the last 144 days. If this is missing or damaged, Wetter uses the weather that it would have planned from the seed.

### Comfortable animals

Hitze lets every animal that extends the vanilla class `Animal` [grow up sooner in comfort](#comfortable-animals-with-hitze), so animals from other mods work without setup. To change one, put a file at `data/raureif_hitze/data_maps/entity_type/animal_comfort.json` in a datapack:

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

### Protection of armour

Hitze lets players stand more cold or heat with [linings and leather armour](#warm-and-cool-clothes-with-hitze). To give any other armour protection of its own, put a file at `data/raureif_hitze/data_maps/item/protection.json` in a datapack. Four pieces like these are enough for a blizzard in snowy plains and a heatwave in a desert:

```json
{
  "values": {
    "yourmod:power_helmet": { "cold": 9, "heat": 7 }
  }
}
```

| Field | Meaning | If you leave it out |
| --- | --- | --- |
| `cold` | How many °C lower the temperatures are that the player can stand, from -100 to 100. Below 0, it makes cold worse. | 0 |
| `heat` | How many °C higher they are, from -100 to 100. Below 0, it makes heat worse. | 0 |

- It counts while the item is worn in one of the four usual armour slots. For other slots, or for armour that needs energy, a mod can use [`ComfortRangeEvent`](#heat-and-cold).
- Everything adds up. Without gear, a player stands 0 to 32 °C. Whatever you set, the lower end stays between -100 and 15 °C, and the upper one between 15 and 100 °C.
- To change the two linings or leather armour, use their IDs, such as `raureif_hitze:warm_lining`. That also counts for linings that are in armour already.
- Packs that load later override earlier ones. `/reload` applies changes. If a value is invalid or a field is misspelled, the log shows an error and the whole file is skipped.

**Which armour can have a lining** is in the item tag `raureif_hitze:can_be_lined`. It contains `#c:armors`, and with it all armour in the usual tags. To add an elytra, put a file at `data/raureif_hitze/tags/item/can_be_lined.json`:

```json
{
  "values": ["minecraft:elytra"]
}
```

**To add a lining of your own,** any item will do. Give it values with the data map:

```json
{
  "values": {
    "minecraft:phantom_membrane": { "cold": 2, "heat": 2 }
  }
}
```

Then add a recipe, for example at `data/yourpack/recipe/membrane_lining.json`:

```json
{
  "type": "raureif_hitze:lining",
  "base": { "tag": "raureif_hitze:can_be_lined" },
  "addition": { "item": "minecraft:phantom_membrane" }
}
```

Armour only remembers the ID of its lining, in the data component `raureif_hitze:lining`. If the item or its values are gone, the lining does nothing until they are back, and players can replace it.

### Snow and blocks

| Block tag | Meaning | Default |
| --- | --- | --- |
| `raureif_wetter:no_snow` | Blocks that snow never lies on | Pistons, observers, redstone lamps and other full redstone blocks, TNT, magma block |
| `raureif_wetter:snow_replaceable` | Blocks that snow may replace | None |

Without any tag, snow only lies on blocks with a full top that let no light through, and on the leaves of trees. It never lies on a block with a block entity, such as most machines, and never replaces one. So you only need `no_snow` for full, opaque blocks without a block entity, such as the casing of a large machine. Put a file at `data/raureif_wetter/tags/block/no_snow.json` in a datapack:

```json
{
  "values": ["yourmod:reactor_casing"]
}
```

What snow replaces is gone for good and does not come back in spring. If you add short grass to `snow_replaceable`, there is none left after the first winter.

**Snow! Real Magic!** has its own rules for snow. For Wetter's snow, turn on `forceVanillaIceSnowLogic` and turn off `naturalMelting` in its settings. This follows from its source code and is not tested yet.

### Advancements and quests

Quest mods can use these advancements, and your own ones can use the same triggers. All IDs begin with the mod, such as `raureif_kern:raureif/spring`:

| Mod | Advancements |
| --- | --- |
| `raureif_kern` | `raureif/root`, `raureif/spring`, `raureif/summer`, `raureif/fall`, `raureif/winter` |
| `raureif_wetter` | `raureif/hail`, `raureif/late_frost`, `raureif/early_frost`, `raureif/heatwave`, `raureif/blizzard`, `raureif/thunderstorm`, `raureif/greenhouse` |
| `raureif_hitze` | `raureif/animals`, `raureif/linings`, and `raureif/campfire` together with Wetter |

- **Chat:** only greenhouse, animals, linings and campfire are announced to everybody, because all players get a season at once. The game rule `announceAdvancements` turns that off too.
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

**The triggers** work in every advancement of a datapack. A condition that you leave out does not matter, so without any conditions, a trigger always counts. If a value inside `conditions` is wrong or a field is misspelled, the log shows an error and the advancement is skipped. All of them also take the condition `player` of vanilla, for example for a dimension. None of them fires while Raureif is [switched off](#other-season-mods), and machines that act as a player never count.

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

**`raureif_wetter:crop_planted`** fires when a player plants a crop by hand. Villagers, dispensers, machines and bone meal do not count. What is a crop is the same as for [bone meal](#bone-meal-in-cold-and-heat).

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

**`raureif_hitze:exposure`** fires for each stage of cold or heat that a player reaches, upwards and downwards. It does not fire if death, Creative or a setting ends everything at once, or while Hitze leaves heat and cold to [another temperature mod](#hitze-next-to-other-temperature-mods).

| Condition | Meaning |
| --- | --- |
| `stage` | The new stage: `comfortable`, `noticeable` (from 25%), `strong` (from 50%), `severe` (from 75%) or `harmful` (100%) |
| `from` | The stage right before, so it tells the direction |
| `kind` | `heat` or `cold`. For `comfortable`, it is what the player has recovered from. |
| `condition` | ID of a [condition](#conditions) that is active in the dimension, such as `raureif_wetter:blizzard`. An unknown ID never matches, without a message. |
| `sheltered` | Whether the player has a roof |
| `near_heat_source` | Whether a heat source is within 8 blocks |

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
| `comfortable` | Whether both parents are [comfortable](#comfortable-animals). Always `false` for bees, for animals that a datapack leaves out, and with `animals.enabled` off or `animals.speed` at 1. |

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

### Weather events by season

The plan is made when a season starts, and saved with the world. These numbers are for the default of 36 days per season:

| Event | Season | Days | Number per season | Duration |
| --- | --- | --- | --- | --- |
| Hail | Spring, summer | All | 0 to 6 in each | 2 to 4 minutes |
| Late frost | Spring | 10 to 18 | 1 in three of four years | 1 day |
| Early frost | Fall | 16 to 27 | 1 in three of four years | 1 day |
| Heatwave | Summer | All | 3 to 6 | 1 to 1.5 days |
| Blizzard | Winter | All | 3 to 9 | 0.5 to 1 day |
| Thunderstorm | Summer, fall | All | 3 to 9 in summer, 0 to 9 in fall | 5 to 10 minutes |

- A harmful event never starts on the first day of a season, and all events are over when it ends.
- **Longer or shorter seasons** have more or fewer events, so the weather per day stays about the same. Limits are rounded down for other lengths. With the default limits, that costs up to 7% of the events of a year with 12 to 35 days, up to 17% with 6 to 11 days, and at most 3% in longer seasons. With other limits, lower or higher, it can be up to half.
- **Frosts are different.** There is at most one late and one early frost per year, however long a season is, and their days move along with it.
- **Very short seasons** have less weather. With the default settings, there is no hail and no heatwave below 6 days, only frosts with 3 days, only the early frost with 2 days, and nothing at all with 1 day. No event takes more than an eighth of its season, so below 12 days heatwaves are shorter, and below 8 days also frosts and blizzards.
- Events follow the calendar. They stand still while it is paused, and sleeping does not shorten them, except for a running thunderstorm, hail or blizzard.
- If you change the date or the season length, events whose warning was missed are skipped.
- With the default limits, a field of wheat in rows without a roof is planned to lose at most a fifth of its harvests in a year. Water makes that less. The exception is places as cold as snowy plains or colder. A farm there has fewer than 4 harvests a year, so a few hailstorms can take a quarter of them, and more in short seasons. The warm days of heatwaves usually make up for more than that.
- If you raise the limits, events that do not fit are left out, and farms can lose more than intended.

Rain and snow are planned around the events, with the numbers in [Rain, snow and thunderstorms](#rain-snow-and-thunderstorms). The plan only knows rain. Whether it falls as snow depends on the temperature at each place and moment.

- It stops before the warning of an event, and the sky stays dry for at least 5 minutes after an event or other rain. Hail and blizzards bring rain or snow of their own.
- In longer or shorter seasons it rains more or less often, so its share of the time stays about the same. With 1 or 2 days per season, some of the long rains are cut short or find no room.
- A season that was planned by a version without rain keeps its events and gets its rain when the world is loaded.
- **`/weather` works as in vanilla.** It lasts for the time you give, or for a random time without one. The plan goes on in the background and takes over again afterwards. The same is true for other mods that set the weather. If a mod sets it all the time, it always wins.
- **While the game rule `doWeatherCycle` is off,** the sky stays as it is. The plan goes on without it, but there are no blizzards, because nobody could be warned of them.
- **Dimensions with their own seasons,** which a pack can add, have the rain, snow and thunderstorms of the Overworld, as in vanilla. Blizzards only bring them their snow. All other events are planned for each of them.
- Without Wetter, or with `rain.enabled` off, vanilla continues from the current weather. Nothing else is left behind.

Resource packs can replace what players see and hear. `<event>` is `hail`, `late_frost`, `early_frost`, `heatwave`, `blizzard` or `thunderstorm`:

| What | Where |
| --- | --- |
| Icon | `assets/raureif_wetter/textures/gui/sprites/event/<event>.png`. It is drawn with 16 × 16 pixels, but the file can be larger. |
| Sound | The sound event `warning.<event>` in `assets/raureif_wetter/sounds.json`, `weather.hail` for falling hail, and `weather.blizzard` for the wind, which is a loop |
| Subtitle | `subtitles.raureif_wetter.warning.<event>` in the language files |

For example, this `sounds.json` plays `assets/yourpack/sounds/siren.ogg` before hail:

```json
{
  "warning.hail": {
    "replace": true,
    "subtitle": "subtitles.raureif_wetter.warning.hail",
    "sounds": ["yourpack:siren"]
  }
}
```

Operators can use these commands, also from the console:

| Command | Effect |
| --- | --- |
| `/raureif event` | Shows what is coming in the current dimension this season: the running or announced event, the next five, and the next rain or snow |
| `/raureif event start <event>` | Starts an event at once, in any season and without a warning. It ends the running event, and removes planned events that would be too close. A blizzard cannot be started while `/weather clear` lasts or `doWeatherCycle` is off. |
| `/raureif event stop` | Ends the running event, or cancels the announced one |
| `/raureif event preview <event>` | Shows you 15 seconds of the warning and 15 seconds of the event, with icon, sound and sky, and for a blizzard also fog and wind where it is cold enough for snow. Nobody else notices it and the plan stays the same. It works for all events, but not from the console and not while a real event is shown. |

Every player can use these:

| Command | Effect |
| --- | --- |
| `/raureif growth` | Shows how fast crops grow where you stand: now, under the open sky, below a roof, and with a heat source. Rain is not counted. It also says what would help. |
| `/raureif warmth` | Shows how warm it feels where you stand, what is comfortable, how cold or hot you are, and what would help first. The last line says whether ordinary animals are comfortable there. |
| `/raureif water` | Shows whether still and flowing water freeze where you stand, and what would help. |

### Server settings

The settings are in `config/raureif_kern-server.toml`, `config/raureif_wetter-server.toml` and `config/raureif_hitze-server.toml`. The game creates the files when a world is loaded for the first time. In singleplayer, you can also change them in the game: open Mods in the pause menu, select the mod and click Config. This is not possible while the world is open to LAN.

To use other values in a single world, put a copy of the file into the `serverconfig` folder of that world. Then load the world again, or restart the server. From then on, only the copy counts for that world.

| Setting | Meaning | Default |
| --- | --- | --- |
| `calendar.seasonLengthDays` | Days per season, from 1 to 1000. Changing this in an existing world also changes its current date, and with it the temperature. A year has four seasons, so with 36 days it takes 48 hours of play. | `36` |
| `calendar.startDay` | Day on which a new world starts, from 1 to 4000, counted from day 1 of spring through all seasons. With 36 days per season, 19 is the middle of spring, and 37 is day 1 of summer. After a whole year it starts over, so 145 is day 1 of spring again. It counts when a world gets its calendar, which is when the first player joins with Raureif installed, or as soon as the server runs if `pauseWhenEmpty` is off. A world that already has one keeps its date. On a server that is running already, restart it before the first player joins. | `1` |
| `calendar.pauseWhenEmpty` | The calendar stops while no player is online. | `true` |
| `climate.altitudeCooling` | It gets 1 °C colder per 16 blocks above y = 80. Turn it off for skyblock worlds, see [Presets](#presets-for-skyblock-and-underground-packs). | `true` |

Wetter has these:

| Setting | Meaning | Default |
| --- | --- | --- |
| `growth.enabled` | Crops, saplings and bone meal follow the temperature. **Turn it off to restore vanilla growth** everywhere. | `true` |
| `growth.slowdown` | How many times as long crops and single saplings take at 24 °C, as in plains in the middle of summer, from 1 to 100. Other temperatures and the season change this further. Nothing grows faster than in vanilla. | `3.0` |
| `bees.restInWinter` | Bees rest while nights freeze. Turn it off to restore vanilla bees. | `true` |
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

**Hail** costs a server little. It looks at about 21 columns of blocks per tick for each player who is far from the others, and never at more than 512 in a dimension. It loads no chunks. Its ice appears once every 15 seconds per player, but not where 16 pieces already lie, and not while the game rule `doMobLoot` is off.

**Heatwaves** need no rain settings and no weather cycle. If another mod has replaced how farmland dries, the log says so at the start, and heat makes no difference to it. Drying faster does not depend on `growth.enabled`. If you remove Wetter during a heatwave, it is over, and nothing of it stays.

**Blizzards** need the rain of Wetter and the game rule `doWeatherCycle`. If something keeps a blizzard or its warning out of the sky, even for a moment, it is called off, so that it never comes without a warning. Fast snow and closed lakes also need `snow.enabled`. Without it, there is only the cold and what vanilla makes of the rain, with fog where that is snow. If you remove Wetter during a blizzard, its cold and fog are gone at once, and vanilla ends the rain or snow when the blizzard would have ended.

The game rule `snowAccumulationHeight` does not count while `snow.enabled` is on, except that 0 stops new snow on the ground. How often snow and ice change depends on `randomTickSpeed`, as in vanilla. At most 64 blocks per tick change in a dimension. That is only reached when several players far apart see the first snow, which then builds up more slowly.

If another mod has changed the same parts of the game, the log says at the start what does not work: snow then lies as in vanilla, is only one layer deep, or keeps mobs from spawning on it, or water freezes as in vanilla.

**Chunks that were not loaded** are brought up to date when a player comes near, the nearest first. No chunk is loaded for it. This takes up to 2 ms per tick, up to 10 ms if the tick has time to spare, and less on a slow server, for all dimensions together. So a profiler shows short bursts when players join or travel fast. After 2 seconds at most, a chunk is sent to the player as it is, and changes later. The same happens after `/raureif season set`, for all chunks around players. With `randomTickSpeed` at 0, nothing changes.

If another mod has changed how chunks are sent, the log says so at the start, and players can see snow and ice change right after they arrive.

`snow.enabled` works on its own, also with vanilla weather. If another mod has changed the same parts of the game, Wetter leaves rain and snow to vanilla, so that players see what really falls. The log of the server then has a warning when the world is loaded. A dedicated server cannot see such a conflict on a client: that player may see rain where it snows, or the other way round.

Hitze has these:

| Setting | Meaning | Default |
| --- | --- | --- |
| `exposure.mode` | Whether players feel heat and cold: `AUTO`, `ON` or `OFF`. **`OFF` removes all effects** on players. With `AUTO`, they feel them except next to [another temperature mod](#hitze-next-to-other-temperature-mods). | `AUTO` |
| `exposure.rate` | How many times as fast as usual players cool down and overheat, from 0.1 to 10. They recover as usual. | `1.0` |
| `exposure.damage` | Heat and cold cost health in dangerous weather. Without it, only the other effects stay. | `true` |
| `animals.enabled` | Comfortable animals grow up and can breed again sooner. Does not depend on `exposure.mode`. | `true` |
| `animals.speed` | About how many times as fast as usual they do so, from 1 to 4. With 1, nothing changes. | `1.5` |

Hitze looks at each player once per second. It searches for a heat source only where it is too cold. If another mod has changed how players get hungry, the log says so at the start, and heat does not make them hungrier. It looks at each animal every 40 seconds, and only if it is growing up or waiting to breed. You can remove Hitze from a world at any time, and nothing of its effects stays. Armour stays as it is, only without its lining, and loose linings are gone.

### Presets for skyblock and underground packs

A usual pack needs no settings files, because the defaults are made for it. For two other kinds of packs, there are short files with only what differs. They are in the folder [`presets`](presets) and, as a zip, in each release of Kern on GitHub.

- **New pack:** copy the files of one preset into the folder `defaultconfigs` of the pack. The game copies them into `config` when a world is loaded for the first time, and adds all other settings with their defaults.
- **Existing pack:** if `config` already has a file with the same name, the game does not look into `defaultconfigs` any more. Change the lines below in that file.

**Skyblock:** islands float high up, where it would be up to 15 °C colder. A new world starts in the middle of spring, because on a small island nobody can look for a warmer place in the first cold days. In an existing world, `startDay` changes nothing. An operator can use `/raureif season set spring 19` there.

`presets/skyblock/raureif_kern-server.toml`:

```toml
[calendar]
startDay = 19

[climate]
altitudeCooling = false
```

- **With another season length,** change `startDay` too: the middle of spring is half of `seasonLengthDays`, plus 1.
- **Many skyblock worlds consist of the biome `minecraft:the_void`.** It is as warm as plains in Raureif, but as in vanilla, nothing ever falls there. So farms get no bonus from rain and are never hit by hail, no snow lies on the islands, and a [blizzard](#blizzards) brings no cold. Water still freezes in winter, and frosts and heatwaves come as in plains.
- **If your islands have other biomes,** such as plains, all weather is as usual there.

**Underground:** for packs without a surface, such as caves or bunkers. Snow and ice follow the rule of vanilla again, and there are no weather events, because nobody could see them coming. The seasons go on, and so does the rain. Below y = 40 and below a roof, it is always comfortable with Hitze.

`presets/underground/raureif_kern-server.toml`:

```toml
[climate]
altitudeCooling = false
```

`presets/underground/raureif_wetter-server.toml`:

```toml
[snow]
enabled = false

[events]
maxLateFrosts = 0
maxEarlyFrosts = 0
maxHeatwaves = 0
maxBlizzards = 0
maxHail = 0
maxThunderstorms = 0
```

Leave out the second file if the pack does not have Wetter.

### Hitze next to other temperature mods

With `exposure.mode` at `AUTO`, players do not feel the heat and cold of Hitze if one of these mods is installed on the server:

| Mod | ID |
| --- | --- |
| Cold Sweat | `cold_sweat` |
| Tough As Nails | `toughasnails` |
| Homeostatic | `homeostatic` |
| Legendary Survival Overhaul | `legendarysurvivaloverhaul` |
| Survive | `survive` |
| Frostiful, also without Scorchful | `frostiful` |
| Scorchful, also without Frostiful | `scorchful` |
| Frozify | `frozify` |
| TFC Ambiental | `tfcambiental` |
| Thermia for TerraFirmaCraft | `thermia` |

The log says so once at each start. What a player has installed makes no difference.

- **You want the heat and cold of Hitze anyway,** for example because you have turned off the temperature of Tough As Nails and only use its thirst: set `exposure.mode` to `ON`. Hitze then never looks at other mods. If the other mod still has its body temperature, both can harm players for the same reason, and the log warns you at the start.
- **Your temperature mod is not on the list:** Hitze does not know it, and players would feel both. Set `exposure.mode` to `OFF`, and please [report it](https://github.com/AstralJaeger/Raureif/issues) with its ID.
- **A change counts at once,** without a restart. When heat and cold begin, players who are online start at 0%. Others continue where they logged out.

## Build

You need a Java 21 JDK.

```sh
./gradlew build                     # all mods and unit tests
./gradlew runGameTestServer         # tests inside the game
./gradlew :kern:runClient           # start the game with Kern only
./gradlew :wetter:runClient         # start the game with Kern and Wetter
./gradlew :hitze:runClient          # start the game with Kern and Hitze
```

## License

[Apache 2.0](LICENSE)
