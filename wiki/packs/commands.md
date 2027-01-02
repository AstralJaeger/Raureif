# Commands

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.3, Raureif: Wetter 0.1.0-alpha.2, Raureif: Hitze 0.1.0-alpha.2, Raureif: Wasser 0.1.0-alpha.1, Raureif: Dunst 0.1.0-alpha.2, Raureif: Zeit 0.1.0-alpha.2 on Minecraft 1.21.1

`/raureif` alone lists the commands that somebody can use, with a word about each. A click on one writes it into the chat.

Operators can use these commands, also from the console:

| Mod | Command | Effect |
| --- | --- | --- |
| Kern | `/raureif season` | Shows the date |
| Kern | `/raureif season set <season> [day]` | Changes the date to the start of a day, by default the first one of the season. The seasons are `spring`, `summer`, `fall` and `winter`. |
| Kern | `/raureif climate [pos]` | Shows the temperature right now, the value of the biome, conditions such as rain while they are active with their IDs, which some settings ask for, and anything else that changes the temperature there, such as smoke in a frost |
| Wetter | `/raureif event` | Shows what is coming in the current dimension this season: the running or announced event, the next five, and the next rain or snow |
| Wetter | `/raureif event start <event>` | Starts an event at once, in any season and without a warning. It ends the running event, and removes planned events that would be too close. A blizzard cannot be started while `/weather clear` lasts or `doWeatherCycle` is off. |
| Wetter | `/raureif event stop` | Ends the running event, or cancels the announced one |
| Wetter | `/raureif event preview <event>` | Shows you 15 seconds of the warning and 15 seconds of the event, with icon, sound and sky, and for a blizzard also fog and wind where it is cold enough for snow. Nobody else notices it and the plan stays the same. It works for all events, but not from the console and not while a real event is shown. |
| Dunst | `/raureif air set <smoke>` | Sets the smoke in the chunk where you stand, from 0 to 2000 |
| Dunst | `/raureif air sources` | Lists machines in this chunk that seem to run but have no entry for [smoke](emissions.md) |
| Zeit | `/raureif aging finish <radius>` | Lets all blocks within 1 to 32 blocks that will [age](../guide/aging.md) do so at once |
| Zeit | `/raureif aging restore <radius>` | Makes mossy and cracked blocks new again where Zeit could have aged them. That can include some that a player has placed. What honeycomb, a mod or a machine nearby protects stays as it is. |
| Weite | `/raureif biomes` | Shows how large climate zones, mountain areas and continents are in this world, and whether something went wrong |

Every player can use these. Players without rights have to wait half a second between two of them.

| Mod | Command | Effect |
| --- | --- | --- |
| Wetter | `/raureif growth` | Shows how fast crops grow where you stand: now, under the open sky, below a roof, and with a heat source. Rain is not counted. It also says what would help. |
| Hitze | `/raureif warmth` | Shows how warm it feels where you stand, what is comfortable, how cold or hot you are, and what would help first. It also names armour that needs energy and has none. The last line says whether ordinary animals are comfortable there. |
| Kern, with Wetter or Wasser | `/raureif water` | Shows what the mods know about the water where you stand, and what would help. Wasser: how much the chunk can still renew, and how fast it comes back. Wetter: whether still and flowing water freeze. |
| Dunst | `/raureif air` | Shows how the air is in the chunk where you stand: how much smoke there is, how much burns within 16 blocks of you, how fast it clears, whether rain is acid, and what helps. |
| Zeit | `/raureif aging` | Shows what will become of the block that you look at, and why. If [honeycomb](../guide/aging.md#keep-it-as-it-is) protects it, particles show the area. |
| Zeit | `/raureif aging preview` | Shows you particles on the blocks within 16 blocks that will age some day, for 10 seconds and at most 128 of them. Nobody else sees them. |
