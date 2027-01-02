# Farming

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.3 on Minecraft 1.21.1

With Wetter, crops grow more slowly than in vanilla, and **the temperature by day decides how fast**. So a farm depends on where it is and on the time of the year.

**What to do**

- **Stand in your field and type `/raureif growth`.** It says how fast crops grow there, and what would help.
- **In spring and fall, sow outdoors.** In plains, that works from day 10 of spring to day 28 of fall.
- **In the cold, build a greenhouse:** a roof, for example of glass, and a lit campfire within 8 blocks. Crops then grow in every winter.
- **In great heat, a roof gives shade.** Even glass is enough.
- **Plant in rows,** with an empty row or another crop between them, and keep water within 4 blocks.
- **Harvest what is ripe when hail is announced,** or build a roof above the field.

The rest of this page has the numbers. In vanilla, wheat in rows takes 24 minutes.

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

| Place | Grows outdoors | Spring | Summer | Fall | Winter | Year |
| --- | --- | --- | --- | --- | --- | --- |
| Jungle | Spring, day 3 to fall, day 34 | 12.9 | 9.1 | 8.9 | 0 | 31 |
| Plains | Spring, day 10 to fall, day 28 | 10.9 | 10.6 | 7.5 | 0 | 29 |
| Forest | Spring, day 13 to fall, day 24 | 9.4 | 11.6 | 6.5 | 0 | 28 |
| Plains at y = 160 | Spring, day 19 to fall, day 19 | 7.0 | 13.2 | 4.9 | 0 | 25 |
| River, ocean (except lukewarm, warm and frozen ones) | Spring, day 20 to fall, day 17 | 6.2 | 13.7 | 4.4 | 0 | 24 |
| Desert, savanna | Always except in summer | 5.3 | 0 | 3.7 | 10.4 | 19 |
| Taiga | Spring, day 29 to fall, day 8 | 1.4 | 14.8 | 1.0 | 0 | 17 |
| Snowy plains | Summer, day 6 to day 31 | 0 | 3.6 | 0 | 0 | 4 |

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
- **Against heat,** the roof helps, as shade. A heat source changes nothing then, but does no harm. With a [cooler](heaters-and-coolers.md) too, crops grow at 1.0× or faster in any heat.
- **Below [greenhouse glass](heaters-and-coolers.md#greenhouses)** and with heat or cooling, crops grow at 1.5× or faster in every season.
- **A roof never slows crops down,** but it keeps off the rain and its bonus. Water counts as a roof too, for example for kelp in deeper water.

And some more tips:

- **Rows matter:** as in vanilla, a crop with the same crop on all sides grows only half as fast.
- **Hail and frosts** cost you part of a harvest if a field has no protection. See [Hail and frosts](hail-and-frosts.md).
- **A heatwave** is good for watered fields and bad for dry ones. See [Heatwaves](heatwaves.md).
- **A blizzard** stops all crops outdoors in plains and colder places, where nothing grows in winter anyway. A roof alone is not enough then. In dry biomes such as deserts, crops do not notice it. See [Blizzards](blizzards.md).
- **Rain helps.** While it rains on a crop, it grows 1.25 times as fast, but with Dunst not in [smog](acid-rain.md). Snow does not help. See [Rain, snow and thunderstorms](rain-and-snow.md).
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
