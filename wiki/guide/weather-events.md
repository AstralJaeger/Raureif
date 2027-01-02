# Weather events

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.2, Raureif: Hitze 0.1.0-alpha.2 on Minecraft 1.21.1

When a season starts, Wetter plans its weather: rain, hail, late and early frosts, heatwaves, blizzards and thunderstorms. The same world always gets the same weather.

- Harmful events never follow each other directly. There is at least one calm day between them. Thunderstorms do not count as harmful.
- In the first four days of a new world, nothing harmful happens, whatever season it starts in.
- With 36 days per season, a late frost can come until the end of day 18 of spring, and an early frost from day 16 of fall. Cold nights can still have frost at other times.
- Only dimensions with seasons and a sky have weather events, so there are none in the Nether and the End.

## What helps

| Event | What it does | What helps |
| --- | --- | --- |
| [Hail](hail-and-frosts.md) | Crops under the open sky lose a stage | A roof |
| [Late and early frosts](hail-and-frosts.md) | Crops pause in most places | A roof and a heat source |
| [Heatwave](heatwaves.md) | Dry fields suffer where it is warm. With Hitze, it can kill you. | Water for your fields, in a desert also a roof. For you a roof, and in a desert, savanna or badlands also two cool linings, or else water or a cellar |
| [Blizzard](blizzards.md) | Crops outdoors stop, except in dry biomes. With Hitze, it can kill you. | A heat source, for crops also a roof |
| [Thunderstorm](rain-and-snow.md) | Lightning, as in vanilla | A lightning rod |

## Warnings

Warnings come before an event starts. There is time to go home, but not to finish the tunnel first. [Exact times and damage](../packs/danger-times.md) has the numbers, if you really want to know.

- **On the screen,** an icon with the name of the event and the time until it starts appears below the season. While the event lasts, it shows how much is left. The same text also appears once above the hotbar. For a heatwave and a blizzard, it also says what helps.
- **A sound** tells you once per event, wherever you are in the dimension, also underground. It has a subtitle and follows the volume for weather.
- **The sky and the horizon** slowly change their colour until the event is over. At night you hardly see it. With night vision, blindness or darkness, under water and in some boss fights, the colours stay as they are.
- **Earlier than that,** only a [weather station](weather-station.md) knows something, and it can ring a bell.
- **If you join or come back** in the middle of a warning or an event, you see it too. Sleeping does not shorten a warning, a frost or a heatwave, but it ends a running thunderstorm, hail or blizzard. If an event is cancelled, its icon disappears at once.

You can turn off each part. Open Mods in the pause menu, select Raureif: Wetter and click Config, or edit `config/raureif_wetter-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `warnings.hud` | Icon and time left, and the text above the hotbar, which the narrator also reads | `true` |
| `warnings.sound` | A sound once per event | `true` |
| `warnings.sky` | Another colour for the sky and the fog | `true` |
| `blizzard.fog` | How thick the fog of a blizzard is, from 0 to 100. With 100, you see 21 blocks far, and with 50 about 63 blocks if you usually see 192. 0 turns it off. | `100` |

Shader packs that draw their own sky or fog may ignore the colour and the fog. Falling grains of hail are only drawn with the video setting Particles at All.

## What it costs a farm

With 36 days per season, wheat in rows without a roof in plains loses this share of its harvests in a year to all weather events together:

| Field | On average | In a bad year |
| --- | --- | --- |
| Rows, with water | 2% | 7% |
| Rows, without water | 7% | 12% |
| Without gaps between the rows, with water | 5% | 12% |
| Without gaps, without water | 9% | 17% |
