# Tests

[Developer wiki](README.md)

A suite in which cold, snow, smoke and water all meet can break in places that nobody looks at. So there are four kinds of tests, from fast to real:

| Kind | Where | It proves | Run it with |
| --- | --- | --- | --- |
| Unit tests | `src/test` | The rules are right, also in the year 40 | `./gradlew :<mod>:test` |
| Game tests | `src/gametest` | It works on a real server, with Kern alone | `./gradlew :<mod>:runGameTestServer` |
| All together | `together` | It also works next to all other Raureif mods | `./gradlew :together:runGameTestServer` |
| Real mods | `packtest` | It also works next to Create, Mekanism and others | `./gradlew :packtest:packtest` |

The tests of Weite and Wege run without any other mod. `./gradlew build` runs the unit tests, the checks of the texts, and no game.

While you work on something, the unit tests and the game tests of your mod are enough. GitHub runs all of them for your pull request.

## Write a test that can fail

- **Test what a player would notice,** and not that a method was called.
- **Break the code once** and look whether the test turns red.
- **Do not wait for luck.** The game grows wheat by chance. Fix the seed, or try 10,000 times and compare the share.
- **Never depend on how fast a computer is.** GitHub is slower than yours. Wait for what must happen, as `TestChunks` does, and use a clock of your own where time matters.
- **Do not skip the work that the game would do.** Use the same way as a player: click, place, log in.

A test of the game begins with a new world in `<mod>/build/gameTestRuns/<run>`. World, settings and logs stay there until the next run of the same tests or `clean`, so you can look at them afterwards. Tests must not need anything from an earlier run. Only Gradle clears the directory, so start and debug game tests in an IDE through the Gradle task. `runClient` and `runServer` keep their world in `<mod>/run`. On GitHub, the logs and crash reports of a failed job are attached to the run.

## One world for everybody

The project `together` runs the tests of all mods once more, with all of them installed. So each test must also pass next to the others. Tests that need two mods or more only run there. They stay beside the tests of the mod whose helpers they use, with `@GameTestHolder("raureif_together")` as in `TogetherGameTests` of Hitze, and only use Kern, commands and public classes of the others.

In that run, all tests share one world. A test that leaves a heatwave behind would break another one, 200 tests later, in a mod that you have never opened. `TestWorld` keeps them apart: before each test, the state of every mod is as in a new world. After it, the test fails with `leaves something behind: ...` if something is different, and that is put back for the next one. So each test must undo what it has changed, also when it fails.

- A mod brings its part as one class beside its tests that implements `ModState`, such as `WasserState`. It is found by itself, and a test of `together` fails if a mod has none. It describes and resets what the mod keeps in memory, with a dimension or with a chunk: clocks, conditions, chunk data, and switches that only tests use. Its Javadoc says what it leaves out, and why.
- What also changes by itself while time passes, such as a drought during a heatwave, is given with `addForOwnTests`. A test of another mod cannot know about it, so only tests of the own mod must put it back.
- Settings, game rules, weather, time, players, creatures, blocks, biomes, planned updates, event listeners, files of players, and new or replaced saved data are watched for all mods. Not watched are forced chunks, which the game releases after a batch, the content of block entities, light, random numbers, data packs, the counters for work that is only done every few ticks, and what mods register for good. Something of another mod that has failed also stays off until the end. Neither are creatures outside of the Overworld, because the game puts some into new chunks there. Of a chunk that the test itself has loaded, only blocks high above the ground of the Overworld are.
- A test that goes on for several ticks needs a batch of its own.

`./gradlew :together:runGameTestServer -PtestSeed=random` runs the tests in a random order, and begins each at a random date and time. The log says how to repeat it: `-PtestSeed=<number>`. The place in the world and some random numbers of the game still differ each time.

`together` finds a new mod by itself, and `:together:runClient` starts the game with all of them.

*Why one run and not each pair:* with eight mods, there are 28 pairs, and the next mod adds eight more. And real players have all of them at once.

## Next to real mods

`packtest` tests all Raureif mods next to real mods of others, on a server for game tests. It is not a part of `build`. On GitHub, it runs for each change, and once a week without one, because downloads can disappear. Each set of files is a run: `:packtest:runMachines` has the mods with machines, and `:packtest:runWorld` also Terralith, Tectonic and Lithostitched. A [Brücke](writing-a-bruecke.md) is there if its other mod is. `:packtest:runPack` starts the whole [test pack](test-pack.md) on a server.

- `packtest/mods.txt` names the exact files. Gradle downloads them from Modrinth and stops if the SHA-512 is another one. **They must never get into the repository, an artifact, a cache of the CI or a release,** because some of their licences do not allow it. The logs of a failed run are the only thing that the workflow keeps.
- To take a new version, download it from the page of the mod, look at what has changed, then put the ID of the version, the file name and the hash into the line. Add new libraries that it needs.
- The tests are beside those of each mod, in `PackGameTests` and `PackWorldGameTests`, and only run there. They find blocks and items by name, and use capabilities, commands and saved data. Only the structures of Immersive Engineering are built with a class of that mod, which the test looks up by name. Only a Brücke has another mod on its classpath.
- If a download is gone or a mod does not start, fix the line, or take the mod out until there is a new version. Until then, `All checks` is red, and only an administrator can merge.
