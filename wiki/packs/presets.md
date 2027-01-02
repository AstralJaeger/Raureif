# Presets for packs

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2, Raureif: Wetter 0.1.0-alpha.2, Raureif: Hitze 0.1.0-alpha.2, Raureif: Wasser 0.1.0-alpha.2, Raureif: Dunst 0.1.0-alpha.2, Raureif: Zeit 0.1.0-alpha.2 on Minecraft 1.21.1

A usual pack needs no settings files, because the defaults are made for it. For other kinds of packs, there are short files with only what differs. They are in the folder [`presets`](../../presets) and, as a zip, in each release of Kern on GitHub.

- **New pack:** copy the files of one preset into the folder `defaultconfigs` of the pack. The game copies them into `config` when a world is loaded for the first time, and adds all other settings with their defaults. The file of Weite is copied when the game starts.
- **Existing pack:** if `config` already has a file with the same name, the game does not look into `defaultconfigs` any more. Change the lines below in that file.

**Skyblock:** islands float high up, where it would be up to 15 °C colder. A new world starts in the middle of spring, because on a small island nobody can look for a warmer place in the first cold days. `startDay` counts when a world gets its calendar, so also if Raureif is new in an old world. In a world that already has a calendar, it changes nothing. An operator can use `/raureif season set spring 19` there.

`presets/skyblock/raureif_kern-server.toml`:

```toml
[calendar]
startDay = 19

[climate]
altitudeCooling = false
```

- **With another season length,** change `startDay` too: the middle of spring is half of `seasonLengthDays`, plus 1.
- **Many skyblock worlds consist of the biome `minecraft:the_void`.** It is as warm as plains in Raureif, but as in vanilla, nothing ever falls there. So farms get no bonus from rain and are never hit by hail, no snow lies on the islands, and a [blizzard](../guide/blizzards.md) brings no cold. Water still freezes in winter, and frosts and heatwaves come as in plains.
- **If your islands have other biomes,** such as plains, all weather is as usual there.

`presets/skyblock/raureif_wasser-server.toml`:

```toml
[drought]
enabled = false

[water]
smallestPool = 4
```

- **A pool of 2 x 2 is as in vanilla,** so a new player with two buckets of water can never lose their last water. Larger ponds are [limited](../guide/water.md) until no more than four sources are connected.
- **There are no droughts,** because rain does not reach many islands.
- **Dunst needs no file.** In the void, nothing ever falls, so rain is never acid, and smoke only clears by itself and with trees.

`presets/skyblock/raureif_weite-common.toml`:

```toml
[size]
climate = 1.0
mountains = 1.0
continents = 1.0

[start]
mild = false
```

There is no land that could be larger, and the pack chooses the start.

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

`presets/underground/raureif_wasser-server.toml`:

```toml
[drought]
enabled = false
```

Without a view of the sky, nobody could know when a drought ends.

`presets/underground/raureif_dunst-server.toml`:

```toml
[smoke]
enabled = false
```

Nobody could see the smoke there, and no rain reaches the crops.

`presets/underground/raureif_zeit-server.toml`:

```toml
[aging]
moss = false
cracks = false
```

Below a roof nothing ages anyway. This is for caves that are open to the sky.

`presets/underground/raureif_weite-common.toml`:

```toml
[start]
mild = false
```

A mild place on the surface helps nobody there. Climate zones stay larger, so it is also farther between different caves.

**Strict:** for packs in which water should be precious, and factories should cost something. A chunk has a third of the usual water, it comes back slowly, only very large lakes are endless, and in a drought, small water does not renew at all. On an island in the sky, this can leave players without water, so do not combine it with the first preset.

`presets/strict/raureif_wasser-server.toml`:

```toml
[water]
reserve = 64
refillPerMinute = 0.25
rainPerMinute = 4.0
largeFrom = 2048

[drought]
stopsNewSources = true
```

`presets/strict/raureif_dunst-server.toml`:

```toml
[smoke]
amount = 2.0

[acidRain]
growthInSmog = 0.25
growthInHeavySmog = 0.0
```

Everything gives off twice as much smoke, so ten furnaces that never stop are enough for haze. Crops hardly grow in acid rain, and not at all in heavy smog.

**Evening:** a whole year in about 4 hours, for a world in which a few people want to try everything. It is not made for a world that should last. For a single world, put the files into its folder `serverconfig`, and not into `defaultconfigs`. The [Public Test](https://raureif.astraljaeger.dev/rpt/#a-whole-year-in-one-evening) has a pack with them, and a zip with the files alone.

`presets/evening/raureif_kern-server.toml`:

```toml
[calendar]
seasonLengthDays = 3
```

A day stays 20 minutes long, so there are 12 nights in a year. The temperature goes from the coldest to the warmest day in 2 hours.

`presets/evening/raureif_wetter-server.toml`:

```toml
[growth]
slowdown = 1.5

[events]
maxHeatwaves = 30
maxBlizzards = 30
maxHail = 30
maxThunderstorms = 12
```

- **Crops take half as long as usual.** A field of wheat in rows gives about 1.6 harvests in spring, 1.8 in summer and 1.2 in fall. With the usual speed, it would be less than one in each season.
- **The limits are for 36 days,** so the plan divides them by 12. With the usual ones, a season of 3 days has no heatwave, no blizzard, no hail and no thunderstorm. With these, seven of eight summers have a heatwave, and seven of eight winters a blizzard. There is at most one or two of each, because a calm day has to follow.
- **No event takes more than an eighth of its season,** so heatwaves, blizzards and the early frost last seven and a half minutes. That is still enough to freeze to death.
- **The first four days of a new world are calm,** as always. Here, these are all of spring and the first day of summer. So a late frost and hail in spring only come from the second year on.
- **Snow** lies in plains for a good hour, mostly two or three layers deep. Bees rest for an hour and a half.

`presets/evening/raureif_wasser-server.toml`:

```toml
[drought]
dryDays = 1
```

A summer has only 3 days. With the usual 4 dry days, a drought without a heatwave would need a dry time that already begins in spring.

`presets/evening/raureif_zeit-server.toml`:

```toml
[aging]
speed = 12.0
```

Moss and cracks would take years otherwise.

Smoke, water, animals, and heat and cold of players keep their usual speed. So young animals grow up within a season, and a factory needs as many hours for smog as always.

Leave out the files of mods that the pack does not have.
