# Climate

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2 on Minecraft 1.21.1

`ClimateApi.get().temperature(level, pos)` is the temperature right now. Use `dayTemperature` for anything that should not change twice a day, such as the growth of plants. It is the same without the colder nights. This method is experimental and can still change.

Which question to ask:

| You want to know | Ask |
| --- | --- |
| Does rain reach this place? | `level.isRainingAt(pos)`, as without Raureif. With Wetter, it is false where it snows. |
| Does rain or snow fall somewhere in the dimension? | `level.isRaining()` |
| How cold is it, for a rule of the game? | `ClimateApi.get().temperature(level, pos)`, on the server |
| Does something keep the cold away from a place? | `ClimateApi.get().isWarmed(level, pos)`, on the server. Knows hot blocks within 8 blocks and [devices](devices.md). Experimental. |
| Does something keep the heat away? | `ClimateApi.get().isCooled(level, pos)`, on the server. Experimental. |
| Is a hot block within another distance? | `ClimateApi.get().hasHeatSourceNearby(level, pos, radius)`, on the server. Does not know devices. |
| Does a block give heat that is not in the world, such as one in a vehicle? | `ClimateApi.get().isHeatSource(state)`, on the server. The same rules as for blocks in the world. Experimental. |
| How much of the temperature comes from one condition? | `ClimateApi.get().conditionOffset(level, pos, condition)`, on the server. Also from a climate modifier, which must not ask for the temperature. Experimental. |
| How cold is it usually by day on another date? | `ClimateApi.get().usualDayTemperature(level, pos, calendarTime)`, on the server. Without events and modifiers. Experimental. |
| How cold is it usually at night on another date? | `ClimateApi.get().usualNightTemperature(level, pos, calendarTime)`, on the server. Experimental. |
| Is it night for the temperature now? | `ClimateApi.get().isNight(level)`, on the server. Experimental. |
| How cold is it, for something the player sees or hears? | `ClimateApi.get().clientTemperature(level, pos)`, on the client |
| How warm is a place always, without season, night and weather? | `ClimateApi.get().clientBaseTemperature(level, biome, y)`, on any thread of the client. Experimental. |
| What do season, night and conditions add now, for all that the player sees? | `ClimateApi.get().clientGeneralOffset(level)`, on the client. Without modifiers such as smoke, which are only in one place. Experimental. |

- **Do not ask the biome** for rain or snow on the server. `Biome.getPrecipitationAt` still gives the answer of vanilla there. On a client, it matches what the player sees, but only on the client thread. Close to 0 °C, that is a mix of rain and snow.
- **`clientTemperature` is meant for the surroundings of the player.** Modifiers and conditions count at the position of the player, so far away it can be wrong if one of them depends on the place. It follows the server with a delay of up to 10 seconds, and is `NaN` while it is unknown, for example shortly after joining or while Raureif is switched off on the server. It is experimental and can still change.
- **If your climate modifier asks for rain,** `isRainingAt` gives it the answer of vanilla while Wetter is working out whether it rains or snows. Otherwise the two would ask each other for ever.
