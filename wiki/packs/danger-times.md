# Exact times and damage

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.2, Raureif: Hitze 0.1.0-alpha.2, Raureif: Warte 0.1.0-alpha.1, Raureif: Brücke Cold Sweat 0.1.0-alpha.1 on Minecraft 1.21.1

The guide for players says what is dangerous and what helps, but not how many minutes there are. Here are the numbers, for packs and for everybody who really wants to know.

All times are in minutes and seconds, at y = 80 or below, for the default settings and 36 days per season. Higher up it gets colder. The [settings of Hitze](settings-hitze.md) change them: with `exposure.rate` at 2, players get chilled and overheated in half the time. `exposure.damage` turns the damage off.

## Warnings and events

| Event | Warning before it | How long it lasts |
| --- | --- | --- |
| Blizzard | At least 2 minutes | 10 to 20 minutes, which is half a day to a day |
| Heatwave | At least 2 minutes | 20 to 30 minutes, which is 1 to 1.5 days |
| Late and early frost | At least 2 minutes | 20 minutes, which is one day |
| Hail | At least 2 minutes | 2 to 4 minutes |

A [weather station](../guide/weather-station.md) gives its signal 5 minutes before the warning, so usually 7 minutes before the event. One that has watched for less than 5 minutes is later, and each can be 10 seconds late.

`events.warningMinutes` in the [settings of Wetter](settings-wetter.md) makes the warning longer. The fog of a blizzard comes and goes within 5 seconds. [Weather events by season](weather-plan.md) says how many there are.

## Damage

From 100% on, in a blizzard or a heatwave, a player loses half a heart every 4 seconds: after 39 seconds, 5 hearts are left, and after 1:19 minutes, the player dies on Hard. If somebody is not hungry, healing slows that down.

| Difficulty | Where the damage stops |
| --- | --- |
| Peaceful | There is none |
| Easy | At 5 hearts |
| Normal | At half a heart |
| Hard, Hardcore | It does not stop |

**After joining a new world and after each respawn,** players feel nothing for 5 minutes. Only time in the game counts. In a comfortable place, they recover from 75% to 0 in 38 seconds.

## Blizzards

Until 100% in the middle of winter, by day and at night, without any gear:

| Place | Open sky | Below a roof | Within 8 blocks of a lit campfire |
| --- | --- | --- | --- |
| Plains | 2:47 / 1:52 | No limit / 22:14 | No limit |
| River, ocean (except lukewarm, warm and frozen ones) | 1:52 / 1:24 | 22:14 / 7:25 | No limit |
| Jungle | 3:43 / 2:14 | No limit | No limit |
| Taiga | 1:27 / 1:09 | 8:20 / 4:46 | No limit |
| Snowy plains | 1:12 / 0:59 | 5:08 / 3:31 | No limit |
| Frozen peaks | 0:48 / 0:42 | 2:29 / 2:02 | No limit |
| Desert, savanna, badlands | No limit | No limit | No limit |

## Heatwaves

Until 100% by day in the middle of summer, without any gear:

| Place | Open sky, until 100% | Below a roof |
| --- | --- | --- |
| Plains | 8:20 minutes | No limit |
| Jungle | 4:46 minutes | No limit |
| Desert, savanna, badlands | 1:12 minutes | 6:04 minutes |
| Taiga, snowy plains, snowy mountains | No limit | No limit |

## Clothes

Until 100% with [linings](../guide/clothes.md), by day and at night:

| Blizzard, middle of winter | No gear | Four warm linings | The same, below a roof |
| --- | --- | --- | --- |
| Plains | 2:47 / 1:52 | No limit / 5:34 | No limit |
| Taiga | 1:27 / 1:09 | 3:02 / 1:58 | No limit |
| Snowy plains | 1:12 / 0:59 | 2:05 / 1:31 | No limit |
| Frozen peaks | 0:48 / 0:42 | 1:07 / 0:56 | 22:14 / 7:25 |

| Heatwave, middle of summer | No gear | Four cool linings | The same, below a roof |
| --- | --- | --- | --- |
| Plains | 8:20 / no limit | No limit | No limit |
| Desert, savanna, badlands | 1:12 / 1:31 | 2:05 / 3:20 | No limit |

With four warm linings, 4:10 minutes are left in a heatwave in plains.

## Everyday heat and cold

Until a player notices something, which is at 25%. It takes twice as long until 50%, and three times as long until 75%, where it stops. Where a cell has two values, the first is by day and the second at night:

| Place | Day 1 of spring | Middle of spring and fall | Middle of summer | Middle of winter |
| --- | --- | --- | --- | --- |
| Plains | No limit / 2:05 | No limit | No limit | 4:10 / 1:03 |
| Taiga | 0:56 / 0:34 | No limit / 1:24 | No limit | 0:39 / 0:27 |
| Snowy plains | 0:36 / 0:25 | 1:40 / 0:46 | No limit | 0:28 / 0:21 |
| Desert | No limit | 2:47 / no limit | 0:32 / 0:50 | No limit |
| Jungle | No limit | No limit | No limit | No limit / 1:40 |
| Frozen peaks | 0:18 / 0:15 | 0:27 / 0:20 | 1:24 / 0:42 | 0:16 / 0:14 |
| Nether | 2:47 | 2:47 | 2:47 | 2:47 |

## Below the ice

While a player floats below a closed lake, it takes about 19 seconds to break ice by hand, longer than the air lasts. An iron pickaxe needs about 3 seconds.

## With Cold Sweat

With the [Brücke for Cold Sweat](other-temperature-mods.md#raureif-brücke-cold-sweat), Cold Sweat decides. This is how long it takes until a player is fully cold in the open, without weather and without warm clothes:

| Temperature | Time |
| --- | --- |
| 36 °C, such as a heatwave in plains | No limit |
| 5 °C, such as a spring night in plains | 3 minutes |
| -12 °C, such as a cold day in the mountains | 40 seconds |

In a blizzard in plains, in the middle of winter:

| Place | By day | At night |
| --- | --- | --- |
| Open sky | 27 seconds | 23 seconds |
| Below a roof | 32 seconds | 27 seconds |
| Below a roof, right beside a lit campfire | 65 seconds | 45 seconds |
| Below a roof, between two lit campfires | No limit | 2:28 minutes |
| In a cellar, 25 blocks below the ground | No limit | No limit |
