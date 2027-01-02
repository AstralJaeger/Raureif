# Measuring speed

[Developer wiki](README.md)

A server has 50 ms for each tick, and 300 mods that want a part of it. Raureif may have 0.5.

`./gradlew :benchmark:benchmark` measures how long the server takes with all Raureif mods and without them, always in the same world and situations: ten players far apart, 1,000 animals, 3,200 crops and 200 furnaces in snowfall, hail, a heatwave and so on. `:benchmark:benchmarkWithMods` does the same next to the real mods of `packtest`. It is not a part of `build` or of the CI, and should run before each release. All situations take more than an hour for each version of the code, so choose one or two with `-Pscenarios` while you work on something. The reports are in `benchmark/build/benchmark/`.

- **The goal** is at most 0.5 ms per tick for the whole suite on average.
- **Nothing else may run meanwhile,** and the server needs 5 GB of free memory. If the whole tick of the report is far longer than usual, the numbers are worth nothing. Only compare runs from the same computer that were made in turn, old and new code, and look first at how much two runs of the same code differ.
- `-Pscenarios=snowfall,Hail` only measures situations with these words in their name, and `-Prepeat=3` measures all of them three times. `-Pminutes=2` makes each of them shorter than the usual 5 minutes. `:benchmark:runSuite` leaves out the run without Raureif.
- An agent measures each method of Raureif that the game calls, such as a listener or a mixin. Of methods that are called very often, it only measures a random share, and it takes off the time of the clock itself. Work of Raureif between two ticks, such as for chunks that are loaded then, counts for the next one. The time of the whole tick is without it. Ticks with a garbage collection are left out and counted, because its time belongs to nobody.

Milliseconds of Raureif per tick on 31 December 2026 (Apple M3 with other programs open, 5 GB for the server), before and after the step that made it faster. The average is from the third minute on, because the old code was still busy with the new season before that. The slowest 1% are from all five minutes. Travelling is only measured for one minute. Each number is from one run. Two runs of nearly the same code differed by up to 0.11 ms on average.

| Situation | Average before | After | Slowest 1% before | After |
| --- | --- | --- | --- | --- |
| Summer, clear | 0.70 | 0.43 | 5.4 | 2.1 |
| Winter, snowfall | 1.50 | 1.16 | 13.3 | 4.1 |
| Blizzard | 1.83 | 1.24 | 6.8 | 3.6 |
| Thaw in spring | 1.10 | 0.67 | 11.1 | 2.5 |
| Heatwave and drought | 0.71 | 0.43 | 5.8 | 2.1 |
| Hail over crops | 1.21 | 0.84 | 7.4 | 3.1 |
| Factory with 500 machines, rain | 1.45 | 0.93 | 7.6 | 3.2 |
| 50 nearly large ponds | 0.78 | 0.46 | 5.8 | 2.2 |
| Travel in winter | 6.37 | 3.25 | 17.6 | 6.9 |
| Travel in summer | 6.96 | 3.00 | 19.4 | 6.8 |
| With real mods: winter, snowfall | 1.77 | 1.27 | 9.0 | 5.0 |
| With real mods: blizzard | 2.10 | 1.41 | 5.9 | 4.5 |
| With real mods: heatwave and drought | 0.81 | 0.54 | 9.8 | 2.7 |
| With real mods: factory, rain | 1.46 | 1.04 | 8.7 | 3.9 |

In dry weather, with players who stay where they are, the suite is about at the goal or below it. In rain, in snow and while players travel, it is above. That is accepted, because going lower would make snow slower to appear, or chunks arrive late.

**Heaters and coolers,** measured alone on 2 January 2027 with 3,000 devices, each in a closed hut of its own. Each device looks around every 10 seconds, and the search for rooms goes on by at most 600 blocks per tick.

| What happens | Average | Slowest |
| --- | --- | --- |
| Nothing changes | 0.05 | 0.4 |
| Each of 10 players opens or closes a wall once per second | 0.04 | 0.2 |
| 100 walls change per second | 0.11 | 3.6 |
| All 3,000 rooms are found for the first time, for 40 seconds | 0.14 | 3.9 |

The huts are also a situation of the benchmark, `-Pscenarios=3000`. There, in a world that is too large for the caches of the processor and with other programs open, they take 0.13 ms of a tick, and all of Kern 3.9 ms in its slowest tick.

**Weather stations,** measured on 2 January 2027 with 3,000 of them on the last day of winter, when each look also needs the plan of the next season: 0.08 ms per tick on average, and 7.8 ms in the slowest tick. That is from one run of two minutes, `-Pscenarios=stations`.

## Before you make something faster

1. **Measure first.** What looks slow is often not what is slow.
2. **Look at the slowest 1%.** Players do not feel an average.
3. **The best work is none.** Ask the cheap question first, and remember an answer only if it is asked again and again. `PerLevel` of Wetter does that for the last dimension, because nearly all questions in a row are about the same one.
4. **Share it out over the ticks.** [The life of a tick](life-of-a-tick.md#nobody-gets-everything-in-one-tick) has four ways.
5. **Do not create objects** in something that is asked for each block. They are cheap one by one, but the garbage collector has to clean them up, and players feel that as a hiccup.
