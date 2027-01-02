# Weather station

[Wiki](../README.md) | Applies to Raureif: Warte 0.1.0-alpha.1 on Minecraft 1.21.1

The sky always warns you, but only a few minutes ahead. **Raureif: Warte** has a weather station that knows more, and sooner. Warte is German for a lookout. It needs Kern, and [Wetter](weather-events.md) for the weather: without Wetter, there is nothing to see.

**In short:** build a station, put it under the open sky, and put a bell beside it. Then let it watch for a day.

## What it shows

You can read it from afar, by the shape at its mast:

| At the mast | It means |
| --- | --- |
| **The mast lies flat** | It is blind: there is a roof above it, this dimension has no weather, or Wetter is missing or switched off |
| **Nothing** | Nothing in sight |
| **A yellow ball** | Something is coming. That can also be a thunderstorm. |
| **A red and white cone** | Danger. It is close or already here, and the station gives a redstone signal. |

Right-click it to see more:

![The window of a weather station with the numbers 1 to 5, which the list below explains](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/menu-station.png)

1. **The sky today.** A day begins in the morning.
2. **The sky tomorrow**
3. **The sky in two days**
4. **The barometer** says how far the station sees.
5. **The redstone torch** is lit while the station gives its signal.

Point at one of them, or go to it with Tab, and it tells you more.

| In the window | It means |
| --- | --- |
| **A green meadow** | Nothing in sight |
| **A snowflake, a sun or dark clouds** | More than a day away: something cold, something hot or a storm. Nobody knows more yet. |
| **A scene of its own,** such as a blizzard or a frozen flower | Within a day: this is what comes |
| **An arrow, and darker** | It does not come to this place, such as a blizzard to a desert |
| **A small plus** | There is more on this day. The hint has all of it. |
| **Fog** | The station does not see that far, or not all of this day |
| **Planks** | There is a roof above it |
| **Night with a line through it** | This dimension has no weather |
| **Night with a question mark** | Wetter is missing or switched off |

**A plan is not a promise.** An operator, another mod or a good night's sleep can still change it.

## It has to learn

A new station knows no more than everybody else. It sees as far ahead as it has watched the sky, up to a day.

- **With a barometer, it is up to three days,** once it has watched that long. Right-click the station with it.
- **Use a pickaxe** to take it down, and you get the station and the barometer back. Without one, both are lost.
- **A roof makes it blind, and it has to begin again.** Glass and leaves are roofs too. So put it on top of your house, not below a tree.
- **If you move it, it begins again too.**
- **In short seasons, it sees less far:** at most a sixth of a season, and a third with a barometer. This only matters if a season has fewer than nine days.

## The bell

Put a bell **right beside** the station, not on top of it. You cannot craft one: take it from a village, or buy it from an armourer, a toolsmith or a weaponsmith. It rings once, some minutes before everybody else is warned. Villagers then run to their houses.

- **The bell is a call, and no shelter.** Villagers come out again after about a quarter of a minute. The weather does not hurt them anyway.
- **They need beds within 32 blocks.** In the game, a villager without a bed who hears a bell hides for ever, and neither works nor sleeps. After its own signal, the station lets those within 48 blocks go on with their day, after 20 to 30 seconds. After a bell that you ring yourself, it does not help them.
- **Thunderstorms never ring it.** They only show as a ball and in the windows.

## Redstone

While the cone hangs at the mast, the station gives a full redstone signal to everything that touches it. It stays on until the danger is over. The station looks at the sky every 10 seconds, so it can be that much late.

- **[Heaters and coolers](heaters-and-coolers.md) go out** if they touch the station or its redstone, also the [electric ones](electric-heating.md). That is how redstone works for them. In a blizzard, this is the last thing that you want.
- **To switch a heater on for a danger,** lead redstone dust from the station into a block with a redstone torch on it, and put the heater beside the torch. That turns the signal around, so the heater is off at all other times. It must not touch the station or the dust itself.
- **Lamps, doors and note blocks** work too, if they touch the station or its redstone.

The rod on its roof does not catch lightning. You still need a real one, and not above the station, or it is blind.

## The calendar

Right-click with it to see the season and the day, or point at it in your inventory. That also works without the line on the screen. Each season has a picture of its own. You also need one for the station.

## How to make them

| Recipe | What you need |
| --- | --- |
| ![A crafting table that makes a calendar from 4 paper and a dye](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-warte-calendar.png) | **Calendar:** 4 paper and any dye |
| ![A crafting table that makes a Weather Station from a lightning rod, 2 glass, a calendar, 2 copper ingots and redstone](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-warte-weather-station.png) | **Weather Station:** a lightning rod above. Below it glass, a calendar and glass, and below that a copper ingot, redstone and a copper ingot |
| ![A crafting table that makes a barometer from a clock, 2 glass and 2 copper ingots](https://github.com/AstralJaeger/Raureif/releases/download/pictures-19/recipe-warte-barometer.png) | **Barometer:** a clock in the middle, glass on the left and right, and a copper ingot above and below |

If you remove Warte from a world, its stations, calendars and barometers are gone.
