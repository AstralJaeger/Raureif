# Server settings of Kern

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2 on Minecraft 1.21.1

[Server settings](settings.md) explains where they are and how to change them.

| Setting | Meaning | Default |
| --- | --- | --- |
| `calendar.seasonLengthDays` | Days per season, from 1 to 1000. Changing this in an existing world also changes its current date, and with it the temperature. A year has four seasons, so with 36 days it takes 48 hours of play. | `36` |
| `calendar.startDay` | Day on which a new world starts, from 1 to 4000, counted from day 1 of spring through all seasons. With 36 days per season, 19 is the middle of spring, and 37 is day 1 of summer. After a whole year it starts over, so 145 is day 1 of spring again. It counts when a world gets its calendar, which is when the first player joins with Raureif installed, or as soon as the server runs if `pauseWhenEmpty` is off. A world that already has one keeps its date. On a server that is running already, restart it before the first player joins. | `1` |
| `calendar.pauseWhenEmpty` | The calendar stops while no player is online. | `true` |
| `climate.altitudeCooling` | It gets 1 °C colder per 16 blocks above y = 80. Turn it off for skyblock worlds, see [Presets](presets.md). | `true` |
| `heat.ignoredMods` | IDs of mods whose blocks give no [heat](heat-sources.md), such as `create`. Devices of these mods, such as `raureif_strom`, do not cool either. They use neither fuel nor energy then. Only those of `raureif_bruecke_create` still take their stress. A change counts at once. | None |
