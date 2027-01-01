# Contributing

This is a hobby project with one maintainer. Contributions are welcome, but there is no promised response time.

## Code structure

Each mod has three source sets, plus tests:

| Source set | Contains | May use |
| --- | --- | --- |
| `domain` | Rules and calculations | Plain Java only. Minecraft is not on its classpath, so an import fails the build. |
| `api` | Public interfaces and events, published as a separate artifact | Minecraft and NeoForge |
| `main` | `application` (use cases) and `platform` (NeoForge events, storage, commands) | Everything |
| `test` | Unit tests for the domain | |
| `gametest` | Tests inside the game, not part of the mod jar | |
| `scene` | Helps `pictures` to take a picture, not part of the mod jar. Only a few mods have it. | |

Feature mods depend only on Kern's API, never on each other. Shared build logic is in `build-logic/`.

Next to another season mod, every Raureif mod must have no effect. Always register all content, but while `ClimateApi.get().isActive()` is false on the server, nothing may act there (event handlers, ticking blocks, item effects, mixins) or change saved data. Client code does not check it and only shows what the server sends.

Weite and Wege are the exceptions, because they have nothing to do with seasons. Wege only adds blocks of the game to new land. If Weite switched itself off, new land would no longer fit to the old. It also never follows a changed setting in a world that exists. If you change what Weite stretches, worlds that exist must keep their land: raise the format of `raureif_weite.dat` and keep the old way for older files.

Next to another mod with a body temperature, only the player part of Hitze is off. The list is in `OtherTemperatureMods`. Add a mod there if it has a file for our Minecraft version and lets players suffer from heat or cold by default. Take its ID from `META-INF/neoforge.mods.toml` in that file, not from its name or its page. Leave out thirst mods, libraries and addons that need a listed mod anyway. Then add it to `OtherTemperatureModsGameTests` and to the table in the [wiki](wiki/packs/other-temperature-mods.md).

Raureif never compiles against other mods, except for a [Brücke](#writing-a-brücke), and the mods themselves never name their classes. What it knows about their machines and armour is data: `emissions.json` of Dunst, `heat_sources.json` of Kern and `protection.json` of Hitze. The only code of a machine that Dunst calls is the one that saves it, only if its entry asks for `data`, at most once a minute and on the server thread. To add a machine:

1. Look into the source or the jar of the mod in the version for our Minecraft. Find out which state of the block shows that it **burns fuel**, not only that it runs. Many electric machines have `lit` or `active` too.
2. If no state shows it, look at what it saves. Take the simplest value, such as `BurnTime`, and always name the states that are known, so that machines that stand still are not asked. Saving must not change the machine or be slow. If a mod does something else while it saves, leave the machine out.
3. Take the smoke from the fuel that it uses: as much as a furnace per minute is 1. Round it, and never take more than 16, or 8 for a furnace. If only the main block of a structure has the fuel, only that one may give off smoke.
4. Add the entry with a condition that the mod is loaded. If the block also gets hot, add it to `heat_sources.json`.
5. Add the mod to `packtest/mods.txt` if it is not there, and a test to `PackGameTests` of Dunst that feeds the real machine and lets it run. Do not trust the source alone.
6. Add it to the [table](wiki/packs/machines.md) in the wiki. A test of `together` checks that all entries are there.

Zeit changes what players have built, so it must never change more than the look. All of it depends on three things: `SameBlock` rejects pairs of blocks that differ in anything else, `Fate` decides by seed and position alone, and nothing is updated around a changed block. Never change the numbers of `Fate`: they are saved nowhere, so all buildings would age a second time in other spots. Do not add entries for blocks of other mods without a condition that the mod is loaded, and not for blocks that a multiblock structure uses.

To add a mod, create its folder like `wetter/`, with a `gradle.properties`, a `build.gradle.kts` and a `neoforge.mods.toml` template, and include it in `settings.gradle.kts`. It then joins the BOM automatically, except for a Brücke. Add it to the table in the README, to the start page of the wiki and to the form for bugs. `kern_version_range` in its `gradle.properties` makes it a feature mod: it compiles against Kern's API only, and Kern is there when the game runs. Without it, the mod stands alone, like Weite and Wege. An API artifact is only published if the mod has a `src/api` folder.

`runGameTestServer` of a mod runs its tests with Kern alone, and those of Weite and Wege without any other mod. The project `together` then runs the tests of all mods once more, with all of them installed, so each test must also pass next to the others. Tests that need two mods or more only run there. They stay beside the tests of the mod whose helpers they use, with `@GameTestHolder("raureif_together")` as in `TogetherGameTests` of Hitze, Wasser, Dunst, Zeit and Weite, and only use Kern, commands and public classes of the others. `together` finds a new mod by itself, and `:together:runClient` starts the game with all of them.

In that run, all tests share one world. `TestWorld` keeps them apart: before each test, the state of every mod is as in a new world. After it, the test fails with `leaves something behind: ...` if something is different, and that is put back for the next one. So each test must undo what it has changed, also when it fails.

- A mod brings its part as one class beside its tests that implements `ModState`, such as `WasserState`. It is found by itself, and a test of `together` fails if a mod has none. It describes and resets what the mod keeps in memory, with a dimension or with a chunk: clocks, conditions, chunk data, and switches that only tests use. Its Javadoc says what it leaves out, and why.
- What also changes by itself while time passes, such as a drought during a heatwave, is given with `addForOwnTests`. A test of another mod cannot know about it, so only tests of the own mod must put it back.
- Settings, game rules, weather, time, players, creatures, blocks, biomes, planned updates, event listeners, files of players, and new or replaced saved data are watched for all mods. Not watched are forced chunks, which the game releases after a batch, the content of block entities, light, random numbers, data packs, the counters for work that is only done every few ticks, and what mods register for good. Something of another mod that has failed also stays off until the end. Neither are creatures outside of the Overworld, because the game puts some into new chunks there. Of a chunk that the test itself has loaded, only blocks high above the ground of the Overworld are.
- A test that goes on for several ticks needs a batch of its own.

`./gradlew :together:runGameTestServer -PtestSeed=random` also runs the tests in a random order, and begins each at a random date and time. The log says how to repeat it: `-PtestSeed=<number>`. The place in the world and some random numbers of the game still differ each time.

`./gradlew :packtest:packtest` tests all Raureif mods next to real mods of others, on a server for game tests. It is not a part of `build`. On GitHub, it runs for each change, and once a week without one, because downloads can disappear. Each set of files is a run: `:packtest:runMachines` has the mods with machines, and `:packtest:runWorld` also Terralith, Tectonic and Lithostitched. A [Brücke](#writing-a-brücke) is there if its other mod is.

- `packtest/mods.txt` names the exact files. Gradle downloads them from Modrinth and stops if the SHA-512 is another one. **They must never get into the repository, an artifact, a cache of the CI or a release,** because some of their licences do not allow it. The logs of a failed run are the only thing that the workflow keeps.
- To take a new version, download it from the page of the mod, look at what has changed, then put the ID of the version, the file name and the hash into the line. Add new libraries that it needs.
- The tests are beside those of each mod, in `PackGameTests` and `PackWorldGameTests`, and only run there. They find blocks and items by name, and use capabilities, commands and saved data. Only the structures of Immersive Engineering are built with a class of that mod, which the test looks up by name. Only a Brücke has another mod on its classpath.
- If a download is gone or a mod does not start, fix the line, or take the mod out until there is a new version. Until then, `All checks` is red, and only an administrator can merge.

`./gradlew :benchmark:benchmark` measures how long the server takes with all Raureif mods and without them, always in the same world and situations: ten players far apart, 1,000 animals, 3,200 crops and 200 furnaces in snowfall, hail, a heatwave and so on. `:benchmark:benchmarkWithMods` does the same next to the real mods of `packtest`. It is not a part of `build` or of the CI, and should run before each release. All situations take more than an hour for each version of the code, so choose one or two with `-Pscenarios` while you work on something. The reports are in `benchmark/build/benchmark/`.

- **The goal** is at most 0.5 ms per tick for the whole suite on average.
- **Nothing else may run meanwhile,** and the server needs 5 GB of free memory. If the whole tick of the report is far longer than usual, the numbers are worth nothing. Only compare runs from the same computer that were made in turn, old and new code, and look first at how much two runs of the same code differ.
- `-Pscenarios=snowfall,Hail` only measures situations with these words in their name, and `-Prepeat=3` measures all of them three times. `:benchmark:runSuite` leaves out the run without Raureif.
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

`pictures` takes the pictures for the README. GitHub starts the real game with all mods, which goes through the scenes by itself. **Do not start it on a computer that somebody uses,** because it opens the game and closes it again. Push to a branch and start `pictures.yml` by hand for it. The pictures and a report are attached to the run for 14 days. If one scene fails, the others are still taken, and the run fails at the end.

To add a scene:

1. Write a method in `LandScenes` for natural land, or in `MeadowScenes` for something that you build, and add it to the list in `Scenes`. It gets a `Stage` and only lists steps, which run later. It must set world, date and camera itself, because the scene before it may have failed.
2. **Only show what a player can see.** Use the real rules, and only shorten the waiting. If a mod has to help with that, such as with smoke that needs hours, add a class in `<mod>/src/scene`. It is in no jar and in no other run.
3. In natural land, let `Search` find good views, with a `Taste` for what should be in the picture. A run with `scout` takes a picture of each. Choose one and write it into the scene. It stays the same from then on, although the land is not exactly the same in each new world.
4. Add a check to `Checks` that measures what the picture is for, such as how much whiter leaves are with hoarfrost. `ChecksTest` must show that it fails if the effect is missing. If you need a picture only to compare, use `takeToCompare`.
5. Look at the picture yourself. A check cannot say whether it is beautiful.

`pictures/mods.txt` names Sodium, Iris and shader packs, by the same rules as `packtest/mods.txt`. `-Pmods=sodium` takes pictures with Sodium alone, and `-Pmods=photon` with that shader pack. Read the licence of a shader pack before you show a picture with it. With shaders, checks only report what they measure.

**The title picture of the README** is the only one there that GitHub does not make, because shaders need a real graphics card. Three of its slices are with Photon. The blizzard is without it, because Photon does not show its fog. The `title.jpg` of each run on GitHub is another one, of the landscape without shaders. To make the one for the README again, on a computer that nobody uses:

1. Run `./gradlew -PwithoutBruecken :pictures:runPictures -Pmods=photon -Pscenes=forest-village`, and then the same without `-Pmods=photon`. Each one opens the game and closes it again. Do not change the camera in between, or the slices do not fit together.
2. Run `./gradlew -PwithoutBruecken :pictures:mixedTitle`. It does not start the game. `title-village.jpg` is then in `pictures/build/title`. On a screen with twice as many pixels, there is also `title-village-large.jpg`.
3. Put the [logo](logo/README.md) over the large one, for example with ImageMagick. The layers only fit to that size, so this needs a screen with twice as many pixels. The second picture is the preview that GitHub shows for links. The maintainer uploads it in the settings of the repository.

   ```
   magick pictures/build/title/title-village-large.jpg logo/title-layer-readme.png -composite -quality 92 pictures/build/title/title-readme.jpg
   magick pictures/build/title/title-village-large.jpg logo/title-layer-preview.png -composite -resize 50% -quality 90 pictures/build/title/title-preview.jpg
   ```
4. Look at it, and add it by hand to the pre-release with the other pictures: `gh release upload pictures-NUMBER pictures/build/title/title-readme.jpg`.

With `scenes`, a run only takes those that you name, such as `bridge,wall`. In the README, pictures come from a pre-release that `pictures.yml` creates on `main`, if you ask for it there with `publish`.

Every game test run starts with a new world in `<mod>/build/gameTestRuns/<run>`. World, settings and logs stay there until the next run of the same tests or `clean`. On GitHub, the logs and crash reports of a failed job are attached to the workflow run. Tests must not need anything from an earlier run. Only Gradle clears the directory, so start and debug the game tests in an IDE through the Gradle task. `runClient` and `runServer` keep their world in `<mod>/run`.

The settings files for packs are in `presets/`, one folder for each kind of pack. They only hold what differs from the defaults, and the [wiki](wiki/packs/presets.md) shows the same content. `PresetGameTests` of `together` checks both. The build adds them to Kern as a zip.

## Writing a Brücke

A Brücke, German for bridge, is a small mod of its own that connects Raureif with one other mod. Only write one if data files are not enough. It has its own version, changelog entry and release, because it must follow the other mod. That mod and Kern are required, all others are optional.

1. Add the exact file of the other mod to `packtest/mods.txt`, and those of the libraries that it needs. A line has a set, the name of the project at Modrinth, the ID of the version, the name of the file and its SHA-512. Take the set `machines`. Only if the mod switches off a part of Raureif, as Cold Sweat does with Hitze, invent a set for it, such as `coldsweat`: that is a run of its own, `runColdsweat`. The Brücke is compiled against the file, and Gradle checks the hash before each compilation and each time it starts the game.
2. Create `bruecken/<name>/` like `bruecken/create/`, and add the name to the list in `settings.gradle.kts`. The project is called `bruecke-<name>`, and so is its tag. Its `build.gradle.kts` only applies `raureif.bruecke`, which explains at its top what `gradle.properties` needs. Start the range with the version that you have tested, and leave its end open: outside of the range, NeoForge does not start the game at all. Also write that version into `other_mod_tested_version`. `Guard.noteNewerVersion` then writes a line to the log if a player has a newer one.
3. **Never use anything of Raureif except its APIs.** If something is missing there, add it in a way that others can use too, as `SurroundingsEvent` of Hitze.
4. **Put all code that names a class of the other mod into one class,** and only touch it inside of a `Guard` of Kern. Use one guard and one setting for each part. If the other mod changes, that part is then off with one line in the log, and the game goes on. Prefer its public API to its internals, and never copy its code or use its assets.
5. If a feature mod is missing, its part does nothing. Classes with events of that mod must not be loaded then, see `Shelter`.
6. Keep the rules in classes that know nothing of the other mod, and test them with stand-ins. `:bruecke-<name>:runGameTestServer` runs them, with the other mod installed. Add a class `PackGameTests` for the real thing: it runs in `packtest`, next to all other mods of its set, with `@GameTestHolder("raureif_packtest_<set>")`. For a new set, copy the empty structure of another one in `packtest/src/main/resources`. It may use classes of the other mod.
7. If scripts or other files of a user belong to it, keep examples as real files, as in `bruecken/kubejs/examples/`. Its tests load them, check what they do, and compare them with the wiki. In `packtest`, all tests of a Brücke run too.
8. Add it to the README, to the page of the wiki about the other mod, and to the form for bugs. The CI finds it by itself. Run `.github/repository/setup.sh` for its label.

The run of `together` leaves the Brücken out, because they do not start without the other mod. `-PwithoutBruecken` leaves them out of the whole build. The CI builds the other mods like that, so they do not depend on a download, and has a job of its own for each Brücke.

## Checks on GitHub

`ci.yml` runs for each pull request, for each change of `main`, and before each release. All of its jobs run at the same time, each on a computer of its own, and `All checks` sums them up. That is the only one that the rules for branches ask for. In an emergency, an administrator can merge a pull request although it is red. Nobody can push to `main` directly.

| Job | What it runs |
| --- | --- |
| Plan | Asks the build for all mods, with `ciPlan`, and puts Minecraft and NeoForge into the cache if they are not there yet |
| Build, unit tests, wiki and API | `build -PwithoutBruecken`, then `checkApi` |
| Kern, Wetter and so on | `:<mod>:runGameTestServer`, one job for each mod and each Brücke |
| Hitze with Kern 0.1.0 and so on | The same with the oldest Kern that the mod accepts. There is none as long as that is the Kern in this repository. |
| All mods together | `:together:runGameTestServer` |
| Real mods | `:packtest:run<Set>`, one job for each set in `packtest/mods.txt` |

- **At night,** `nightly.yml` runs all mods together in a random order. The name of the run has the seed. Start it by hand with that number to repeat it, or use `-PtestSeed`.
- **The cache only has Minecraft, NeoForge and libraries.** Only the job Plan writes it, before it looks at anything of other mods. Those are downloaded each time.
- **`checkApi` compares the API of each mod with its last release.** It fails if something is gone that other mods may use, unless the version says so: 0.2.0 after 0.1.x, or 2.0.0 after 1.x. What is marked with `@ApiStatus.Experimental` may change at any time, and is only listed. It needs the tags of the repository.
- **GitHub is slower than most computers of developers.** Tests must not depend on how fast something is. Wait for what must happen, as `TestChunks` does, and use a clock of your own where time matters.
- **All actions are pinned to a full hash.** Nothing gets secrets or a right to write except the last jobs of a release.
- **A pull request brings its own checks.** So before you merge one of somebody else, look first at what it changes in `.github/`, `build-logic/`, `gradle/` and all files of Gradle, whatever `All checks` says.

`.github/repository/setup.sh` has the labels, rules for branches and tags, and other settings of the repository. It lists what is different on GitHub, and only changes it with `--apply`.

## Wiki

The pages are in [`wiki`](wiki/README.md) and change together with the code: `guide` for players, `packs` for pack makers and `api` for mod developers. Each page has one topic, and says nothing that another one already says. Link to it instead. If a weather event can harm somebody, the guide must say in plain words whether it can kill, and what helps. Exact times and damage of dangers are only in [Exact times and damage](wiki/packs/danger-times.md).

The third line of each page names the mods and versions it applies to. `./gradlew updateWiki` writes the current ones. `./gradlew checkWiki` checks them, all links and anchors, and that each page is on the start page. It is a part of `build`, so CI runs it too.

## Releasing

1. Set `mod_version` in `<mod>/gradle.properties`, or `bruecken/<name>/gradle.properties`, run `./gradlew updateWiki` and add a changelog entry.
2. Merge, then push one tag, and wait until it is released before you push the next. It looks like `kern/v0.1.0-alpha.1+mc1.21.1`, or `bruecke-create/v0.1.0-alpha.1+mc1.21.1` for a Brücke, whose changelog entry is called `bruecke-create` too.
   A feature mod that uses something new in Kern's API must raise the lower end of its `kern_version_range`, and a Brücke also those of the feature mods whose API it uses. The CI tests each mod with the Kern in this repository, and from the second release of Kern on also with the oldest one in the range: `:<mod>:runGameTestServer -PoldestKern`.
3. Raise `bom_version` in `bom/gradle.properties`, then tag `bom/v...` the same way, after all mod versions it lists are published. The Brücken are not in it.

The workflow first checks the tag, the changelog, and whether everything that the mod needs is released: Kern comes first and the BOM last. `./gradlew checkRelease -Ptag=<tag>` does the same on your computer. Then all checks run, also next to the real mods. Only after that, the files are built again without any cache. The build stops if a jar has something in it that does not belong there, such as a test. `.github/scan.sh` then looks for known vulnerabilities in the files and in the tools that have built them, and stops at "high". Before the files are signed and published, GitHub asks the maintainer. If something fails on the way, "Re-run failed jobs" goes on from there. If something in the repository has to change first, delete the tag, because other checks look for the files of every tag.

Versions with `-alpha` go to the releases on GitHub and to GitHub Packages, and need nothing else. If only the last step for GitHub Packages failed halfway, delete that version there before you run it again, because it takes no file twice. All other versions are also uploaded to Maven Central, where you publish them with a click in the [portal](https://central.sonatype.com/publishing/deployments).

Every jar has a CycloneDX SBOM (`-cyclonedx.json`). Every file on Maven Central and in the releases on GitHub has a GPG signature next to it (`.asc`). Only alphas may be without one, if there is no key yet. Files in GitHub Packages have none. For the files in the releases on GitHub, GitHub also states from which commit and workflow they come.

### Check a file

Either with the [GitHub CLI](https://cli.github.com):

```sh
gh attestation verify <file> --repo AstralJaeger/Raureif
```

Or with GPG and the file `<file>.asc` next to it:

```sh
gpg --keyserver hkps://keyserver.ubuntu.com --recv-keys 2273E1811BBDB49E42AE1EE0B3B717B2CC6655A9
gpg --verify <file>.asc <file>
```

It must say "Good signature" and `2273 E181 1BBD B49E 42AE  1EE0 B3B7 17B2 CC66 55A9`. The warning that the key is not certified is normal, because GPG does not know whether you trust us.

### One-time setup

Run `.github/repository/setup.sh --apply` first. It creates the environment `release`, whose secrets only the tags of releases can use. An alpha needs nothing else.

1. For betas and releases, create a signing key that is only used for Raureif, and publish its public half. A new key also needs its fingerprint [above](#check-a-file).

   ```sh
   gpg --quick-generate-key "Raureif Releases" rsa4096 sign 3y
   gpg --keyserver keyserver.ubuntu.com --send-keys <fingerprint>
   gpg --armor --export-secret-keys <fingerprint> | gh secret set SIGNING_KEY --env release
   gh secret set SIGNING_PASSWORD --env release
   ```
2. For Maven Central, register the namespace `io.github.astraljaeger` and create a user token in the [portal](https://central.sonatype.com). Store it as `CENTRAL_USERNAME` and `CENTRAL_PASSWORD` in the same environment.
