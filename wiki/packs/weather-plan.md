# Weather events by season

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.3 on Minecraft 1.21.1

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
- **Very short seasons** have less weather. With the default settings, there is no hail and no heatwave below 6 days, only frosts with 3 days, only the early frost with 2 days, and nothing at all with 1 day. No event takes more than an eighth of its season, so below 12 days heatwaves are shorter, and below 8 days also frosts and blizzards. The [preset for an evening](presets.md) has higher limits for 3 days.
- Events follow the calendar. They stand still while it is paused, and sleeping does not shorten them, except for a running thunderstorm, hail or blizzard.
- If you change the date or the season length, events whose warning was missed are skipped.
- With the default limits, a field of wheat in rows without a roof is planned to lose at most a fifth of its harvests in a year. Water makes that less. The exception is places as cold as snowy plains or colder. A farm there has fewer than 4 harvests a year, so a few hailstorms can take a quarter of them, and more in short seasons. The warm days of heatwaves usually make up for more than that.
- If you raise the limits, events that do not fit are left out, and farms can lose more than intended.

Rain and snow are planned around the events, with the numbers in [Rain, snow and thunderstorms](../guide/rain-and-snow.md). The plan only knows rain. Whether it falls as snow depends on the temperature at each place and moment.

- It stops before the warning of an event, and the sky stays dry for at least 5 minutes after an event or other rain. Hail and blizzards bring rain or snow of their own.
- In longer or shorter seasons it rains more or less often, so its share of the time stays about the same. With 1 or 2 days per season, some of the long rains are cut short or find no room.
- A season that was planned by a version without rain keeps its events and gets its rain when the world is loaded.
- **`/weather` works as in vanilla.** It lasts for the time you give, or for a random time without one. The plan goes on in the background and takes over again afterwards. The same is true for other mods that set the weather. If a mod sets it all the time, it always wins.
- **While the game rule `doWeatherCycle` is off,** the sky stays as it is. The plan goes on without it, but there are no blizzards, because nobody could be warned of them.
- **Dimensions with their own seasons,** which a pack can add, have the rain, snow and thunderstorms of the Overworld, as in vanilla. Blizzards only bring them their snow. All other events are planned for each of them.
- Without Wetter, or with `rain.enabled` off, vanilla continues from the current weather. Nothing else is left behind.
