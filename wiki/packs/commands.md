# Commands

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.1, Raureif: Wetter 0.1.0-alpha.1, Raureif: Hitze 0.1.0-alpha.1, Raureif: Wasser 0.1.0-alpha.1 on Minecraft 1.21.1

Operators can use these commands, also from the console:

| Mod | Command | Effect |
| --- | --- | --- |
| Kern | `/raureif season` | Shows the date |
| Kern | `/raureif season set <season> [day]` | Changes the date to the start of a day, by default the first one of the season. The seasons are `spring`, `summer`, `fall` and `winter`. |
| Kern | `/raureif climate [pos]` | Shows the temperature right now, the value of the biome, and conditions such as rain while they are active |
| Wetter | `/raureif event` | Shows what is coming in the current dimension this season: the running or announced event, the next five, and the next rain or snow |
| Wetter | `/raureif event start <event>` | Starts an event at once, in any season and without a warning. It ends the running event, and removes planned events that would be too close. A blizzard cannot be started while `/weather clear` lasts or `doWeatherCycle` is off. |
| Wetter | `/raureif event stop` | Ends the running event, or cancels the announced one |
| Wetter | `/raureif event preview <event>` | Shows you 15 seconds of the warning and 15 seconds of the event, with icon, sound and sky, and for a blizzard also fog and wind where it is cold enough for snow. Nobody else notices it and the plan stays the same. It works for all events, but not from the console and not while a real event is shown. |

Every player can use these:

| Mod | Command | Effect |
| --- | --- | --- |
| Wetter | `/raureif growth` | Shows how fast crops grow where you stand: now, under the open sky, below a roof, and with a heat source. Rain is not counted. It also says what would help. |
| Hitze | `/raureif warmth` | Shows how warm it feels where you stand, what is comfortable, how cold or hot you are, and what would help first. The last line says whether ordinary animals are comfortable there. |
| Kern, with Wetter or Wasser | `/raureif water` | Shows what the mods know about the water where you stand, and what would help. Wasser: how much the chunk can still renew, and how fast it comes back. Wetter: whether still and flowing water freeze. |
