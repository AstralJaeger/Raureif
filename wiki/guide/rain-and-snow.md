# Rain, snow and thunderstorms

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.3 on Minecraft 1.21.1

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
| River, ocean (except lukewarm, warm and frozen ones) | Fall, day 28 to spring, day 9 | Fall, day 17 to spring, day 20 |
| Taiga | Fall, day 19 to spring, day 18 | Fall, day 8 to spring, day 29 |
| Snowy plains | Fall, day 10 to spring, day 27 | Summer, day 32 to summer, day 5 of the next year |
| Jungle | Never | Fall, day 34 to spring, day 3 |
| Desert | Never, and no rain either | |

- **Up a mountain,** rain turns into snow at some height, and that height moves with the season and the time of day.
- **On the screen,** rain and snow mix where it is close to 0 °C. When the temperature changes, for example at nightfall, it takes up to 10 seconds until you see it.
- **On the ground,** snow builds up and melts. See [Snow on the ground](snow-on-the-ground.md). [Water freezes](ice.md) too.
- **Cauldrons** fill with powder snow while it snows on them, and with water while it rains.
- **Where it snows, nothing gets wet:** farmland dries out without water nearby, fires keep burning, and Endermen, blazes and striders are not hurt. A trident with Riptide needs rain or water, and fish do not bite faster. Lightning strikes by itself only where it rains, but a trident with Channeling works in snow too.
- **Snow golems** are hurt by rain, also in snowy plains in summer.
- **Crops grow 1.25 times as fast** while rain or a thunderstorm falls on them. Below a roof, in dry biomes such as deserts, and where it snows, there is no bonus. Saplings do not get it either. With Dunst, rain through smog is [acid](acid-rain.md) and slows them down.
- **Farmland gets wet** in the rain, as in vanilla. It dries again after about 8 minutes, or 4.5 in a [heatwave](heatwaves.md), so a farm still needs water.
- **Thunderstorms** have the same lightning as in vanilla, but come more often in summer and fall. A lightning rod protects an area of 128 blocks around it, if nothing is above it.
- **Sleeping** ends the current rain, thunderstorm, hail or blizzard, as in vanilla. The next one comes as planned.
- **Hail** comes with rain, and a [blizzard](blizzards.md) with snow. Frosts and heatwaves are dry.
- **Bees** stay in their hive while it rains or snows anywhere in the dimension, as in vanilla.
- **Servers** can go back to vanilla's rule for snow with the setting `snow.enabled`. See [Server settings](../packs/settings-wetter.md).

## Hoarfrost on trees

Leaves turn white where it is below 0 °C. This only changes what you see: leaves, sheep, bees and light do not notice it, and the server has nothing to do.

- **When:** in plains, you see it in cold nights of early spring and late fall until about sunrise, and all day in the middle of winter. It comes and goes within about a minute, in two steps.
- **Where:** on all kinds of leaves, also those of other mods. Higher up and in colder biomes, there is more of it. In dry biomes such as deserts, there is none.
- **A frost or a blizzard** brings it too, so white trees in spring are a warning for your crops. A [roof with a heat source](hail-and-frosts.md) protects them.
- **Smoke and heat sources** do not remove it from trees, even where they keep your crops warm.
- **With snow** on top of a tree, you still see it on the sides.

To turn it off, open Mods in the pause menu, select Raureif: Wetter and click Config, or edit `config/raureif_wetter-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `hoarfrost.enabled` | Hoarfrost on leaves. If it was off when the game started, turn it on and press F3 + T. | `true` |
