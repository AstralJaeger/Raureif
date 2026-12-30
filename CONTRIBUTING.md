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

Feature mods depend only on Kern's API, never on each other. Shared build logic is in `build-logic/`.

Next to another season mod, every Raureif mod must have no effect. Always register all content, but while `ClimateApi.get().isActive()` is false on the server, nothing may act there (event handlers, ticking blocks, item effects, mixins) or change saved data. Client code does not check it and only shows what the server sends.

Weite is the exception. It has nothing to do with seasons, and if it switched itself off, new land would no longer fit to the old. It also never follows a changed setting in a world that exists. If you change what it stretches, worlds that exist must keep their land: raise the format of `raureif_weite.dat` and keep the old way for older files.

Next to another mod with a body temperature, only the player part of Hitze is off. The list is in `OtherTemperatureMods`. Add a mod there if it has a file for our Minecraft version and lets players suffer from heat or cold by default. Take its ID from `META-INF/neoforge.mods.toml` in that file, not from its name or its page. Leave out thirst mods, libraries and addons that need a listed mod anyway. Then add it to `OtherTemperatureModsGameTests` and to the table in the [wiki](wiki/packs/other-temperature-mods.md).

Dunst never calls code of other mods to find out whether a machine burns, it only reads the state of its block. Add a machine of another mod to `emissions.json` only if that state shows that it burns fuel and not only that it runs, and with a condition that the mod is loaded. Look into the source or the jar of that mod for it.

Zeit changes what players have built, so it must never change more than the look. All of it depends on three things: `SameBlock` rejects pairs of blocks that differ in anything else, `Fate` decides by seed and position alone, and nothing is updated around a changed block. Never change the numbers of `Fate`: they are saved nowhere, so all buildings would age a second time in other spots. Do not add entries for blocks of other mods without a condition that the mod is loaded, and not for blocks that a multiblock structure uses.

To add a mod, create its folder like `wetter/`, with a `gradle.properties`, a `build.gradle.kts` and a `neoforge.mods.toml` template, and include it in `settings.gradle.kts`. It then joins the BOM automatically. Add it to the table in the README, to the start page of the wiki and to the form for bugs. `kern_version_range` in its `gradle.properties` makes it a feature mod: it compiles against Kern's API only, and Kern is there when the game runs. Without it, the mod stands alone, like Weite. An API artifact is only published if the mod has a `src/api` folder.

`runGameTestServer` of a mod runs its tests with Kern alone, and those of Weite without any other mod. The project `together` then runs the tests of all mods once more, with all of them installed, so each test must also pass next to the others. Tests that need two mods or more only run there. They stay beside the tests of the mod whose helpers they use, with `@GameTestHolder("raureif_together")` as in `TogetherGameTests` of Hitze, Wasser, Dunst, Zeit and Weite, and only use Kern, commands and public classes of the others. `together` finds a new mod by itself, and `:together:runClient` starts the game with all of them.

In that run, all tests share one world. `TestWorld` keeps them apart: before each test, the state of every mod is as in a new world. After it, the test fails with `leaves something behind: ...` if something is different, and that is put back for the next one. So each test must undo what it has changed, also when it fails.

- A mod brings its part as one class beside its tests that implements `ModState`, such as `WasserState`. It is found by itself, and a test of `together` fails if a mod has none. It describes and resets what the mod keeps in memory, with a dimension or with a chunk: clocks, conditions, chunk data, and switches that only tests use. Its Javadoc says what it leaves out, and why.
- What also changes by itself while time passes, such as a drought during a heatwave, is given with `addForOwnTests`. A test of another mod cannot know about it, so only tests of the own mod must put it back.
- Settings, game rules, weather, time, players, creatures, blocks, biomes, planned updates, event listeners, files of players, and new or replaced saved data are watched for all mods. Not watched are forced chunks, which the game releases after a batch, the content of block entities, light, random numbers, data packs, the counters for work that is only done every few ticks, and what mods register for good. Something of another mod that has failed also stays off until the end. Neither are creatures outside of the Overworld, because the game puts some into new chunks there. Of a chunk that the test itself has loaded, only blocks high above the ground of the Overworld are.
- A test that goes on for several ticks needs a batch of its own.

`./gradlew :together:runGameTestServer -PtestSeed=random` also runs the tests in a random order, and begins each at a random date and time. The log says how to repeat it: `-PtestSeed=<number>`. The place in the world and some random numbers of the game still differ each time.

Every game test run starts with a new world in `<mod>/build/gameTestRuns/<run>`. World, settings and logs stay there until the next run of the same tests or `clean`. In CI, the logs and crash reports of a failed run are attached to the workflow run as `game-test-logs`. Tests must not need anything from an earlier run. Only Gradle clears the directory, so start and debug the game tests in an IDE through the Gradle task. `runClient` and `runServer` keep their world in `<mod>/run`.

The settings files for packs are in `presets/`, one folder for each kind of pack. They only hold what differs from the defaults, and the [wiki](wiki/packs/presets.md) shows the same content. `PresetGameTests` of `together` checks both. The build adds them to Kern as a zip.

## Wiki

The pages are in [`wiki`](wiki/README.md) and change together with the code: `guide` for players, `packs` for pack makers and `api` for mod developers. Each page has one topic, and says nothing that another one already says. Link to it instead. If a weather event can harm somebody, the guide must say what helps.

The third line of each page names the mods and versions it applies to. `./gradlew updateWiki` writes the current ones. `./gradlew checkWiki` checks them, all links and anchors, and that each page is on the start page. It is a part of `build`, so CI runs it too.

## Releasing

1. Set `mod_version` in `<mod>/gradle.properties`, run `./gradlew updateWiki` and add a changelog entry.
2. Merge, then push a tag such as `kern/v0.1.0-alpha.1+mc1.21.1`.
   A feature mod that uses something new in Kern's API must raise the lower end of its `kern_version_range`. For now, the build only tests against the Kern in this repository. From the second Kern release on, it must test the lowest and highest version in the range.
3. Raise `bom_version` in `bom/gradle.properties`, then tag `bom/v...` the same way, after all mod versions it lists are published.

Versions with `-alpha` go to GitHub Packages. All others are uploaded to Maven Central, where you publish them with a click in the [portal](https://central.sonatype.com/publishing/deployments).

Every published file has a GPG signature next to it (`.asc`), and every jar has a CycloneDX SBOM (`-cyclonedx.json`).

### One-time setup

1. Create a signing key that is only used for Raureif, and publish its public half:

   ```sh
   gpg --quick-generate-key "Raureif Releases" rsa4096 sign 3y
   gpg --keyserver keyserver.ubuntu.com --send-keys <fingerprint>
   gpg --armor --export-secret-keys <fingerprint> | gh secret set SIGNING_KEY --env release
   gh secret set SIGNING_PASSWORD --env release
   ```

   Create the `release` environment in the repository settings first, and limit it to tags matching `*/v*`.
2. For Maven Central, register the namespace `io.github.astraljaeger` and create a user token in the [portal](https://central.sonatype.com). Store it as `CENTRAL_USERNAME` and `CENTRAL_PASSWORD` in the same environment.
