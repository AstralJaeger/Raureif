# Seasons and temperature

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.1 on Minecraft 1.21.1

**A season has 36 days and takes 12 hours of play. A year takes 48 hours,** because one day lasts 20 minutes. Sleeping skips the night, but not the calendar. The calendar pauses while nobody is online. A server can choose [another length](../packs/settings-kern.md).

A new world begins on the first day of spring, and spring starts cold. [Your first year](your-first-year.md) tells you what to do then.

The temperature follows a smooth curve over the year. It is warmest in the middle of summer and coldest in the middle of winter. These are the values in °C by day and at night, at y = 80 or below:

| Biome | Spring starts | Mid spring | Summer starts | Mid summer | Fall starts | Mid fall | Winter starts | Mid winter |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Plains | 2 / -4 | 11 / 5 | 20 / 14 | 24 / 18 | 20 / 14 | 11 / 5 | 2 / -4 | -2 / -8 |
| Taiga | -9 / -15 | 0 / -6 | 9 / 3 | 13 / 7 | 9 / 3 | 0 / -6 | -9 / -15 | -13 / -19 |
| Snowy plains | -14 / -20 | -5 / -11 | 4 / -2 | 8 / 2 | 4 / -2 | -5 / -11 | -14 / -20 | -18 / -24 |
| Desert | 26 / 20 | 35 / 29 | 44 / 38 | 48 / 42 | 44 / 38 | 35 / 29 | 26 / 20 | 22 / 16 |
| Frozen peaks | -28 / -34 | -19 / -25 | -10 / -16 | -6 / -12 | -10 / -16 | -19 / -25 | -28 / -34 | -32 / -38 |

The first nine nights of spring have frost in plains, and frost returns on day 28 of fall. Higher up it gets colder, by 1 °C per 16 blocks. Dimensions without seasons, such as the Nether, keep the same temperature all year.

With Hitze, the temperature right now decides whether [you feel comfortable](heat-and-cold.md). With Wetter, the temperature by day decides how fast [crops and trees grow](farming.md) and when [bees rest](bees.md). The temperature right now, which is lower at night, decides whether it [rains or snows](rain-and-snow.md). Every player sees the temperature by day with `/raureif growth`, and operators see the one right now with `/raureif climate`.

**`/raureif` alone** lists all commands that you can use, with a word about each.

## The season on the screen

The season and day are shown at the top left of the screen, in every dimension. To hide or move the line, open Mods in the pause menu, select Raureif: Kern and click Config. You can also edit `config/raureif_kern-client.toml`:

| Setting | Meaning | Default |
| --- | --- | --- |
| `hud.showSeason` | Shows the season and day | `true` |
| `hud.position` | `TOP_LEFT`, `TOP_RIGHT` (below the effect icons) or `BOTTOM_LEFT` (below the chat) | `TOP_LEFT` |

In a narrow window, `BOTTOM_LEFT` has no room next to the hearts, so the line moves to the top left. A long scoreboard, several boss bars or a long boss name can cover the line at the top.

Other mods, such as Dunst, Hitze, Wasser and Wetter, can show lines of their own below the season, in this order. With `BOTTOM_LEFT` there is only room for the season, so theirs are at the top left.
