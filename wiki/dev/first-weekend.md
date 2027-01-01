# Your first weekend

[Developer wiki](README.md)

You want to add something to Raureif, and have never seen this code. This page gets the game to run, and then follows one feature that exists through all the places that it touches. Yours will touch the same ones.

## Get it to run

You need Git and a JDK for Java 21. Gradle and Minecraft come by themselves. Fork the repository on GitHub first, and clone your fork, because you can only send changes from there:

```sh
git clone https://github.com/<your name>/Raureif.git
cd Raureif
./gradlew :wetter:runClient
```

The first start takes long, because it downloads and decompiles the game. Then a Minecraft opens with Kern and Wetter in it. Create a world with cheats, and try what you will need all the time:

| Command | What it is good for |
| --- | --- |
| `/raureif season set winter 19` | The middle of winter, at once. Nobody waits 36 hours for a bug. |
| `/raureif climate` | How warm it is here, and everything that adds to it |
| `/raureif growth` | How fast the crop in front of you grows, and what would help |
| `/raureif event start blizzard` | Exactly that |

For another mod, write its name instead of `wetter`. `:together:runClient` starts the game with all of them. The Brücken download the mods that they connect. Add `-PwithoutBruecken` if you do not want that.

In IntelliJ IDEA, open the folder as a Gradle project. Start game tests there through their Gradle task too, because only Gradle clears the old world first.

## One feature, from the idea to the game

In winter, a wheat field outdoors stands still. But in the game, bone meal makes wheat grow in any weather, so a dog with enough bones would end the winter. So Wetter has a rule: **a crop that is too cold refuses bone meal, keeps the item, and says what would help.**

Hold bone meal, plant wheat in plains, and go to the middle of winter. It says "Too cold. This crop needs a roof here." Where it is colder, it asks for a heat source too. These are all the places behind that sentence:

```mermaid
flowchart TD
    A["1. The rule<br/>CropGrowth.Remedy<br/>plain Java"] --> B["2. The event of the game<br/>BoneMealListener"]
    K["Kern's API<br/>how warm is it here?"] --> B
    B --> C["3. Registered<br/>in WetterMod"]
    B --> D["4. Texts<br/>English and German"]
    A --> T1["5. Unit test<br/>CropGrowthTest"]
    C --> T2["5. Test in the game<br/>SaplingAndBoneMealGameTests"]
    C --> W["6. Wiki and changelog"]
```

### 1. The rule

Everything that can be said without Minecraft goes into `wetter/src/domain`. There is no Minecraft on its classpath, so an import of a block fails the build. That is on purpose: a rule without the game can be read in one go, and a test checks thousands of temperatures in the time in which the game loads one world.

```java
public static Remedy of(PlantClimate plant, float temperature, boolean keepsOutCold) {
    if (plant.suits(temperature) > 0) {
        return NONE;
    }
    boolean roofIsEnough = plant.suits(sheltered(temperature)) > 0;
    if (isTooCold(plant, temperature)) {
        return roofIsEnough && keepsOutCold ? ROOF : HEATED_ROOF;
    }
    return roofIsEnough ? SHADE : HOPELESS;
}
```

It does not know what bone meal is. It only says what the plant needs. `/raureif growth` asks the same rule, so the command and the bone meal never contradict each other. That is worth more than it sounds: two places that calculate "the same" will differ some day, and players notice it first.

### 2. The event

`wetter/src/main` has two packages. `platform` talks to the game, and `application`, where there is one, holds what neither belongs to the rules nor to NeoForge. NeoForge fires a `BonemealEvent` before the bone meal works, and `BoneMealListener` listens:

```java
if (!climate.isActive()
        || !WetterConfig.GROWTH.getAsBoolean()
        || !(event.getLevel() instanceof ServerLevel level)
        || !event.isValidBonemealTarget()
        || !isCrop(event.getState())
        || !climate.hasSeasons(level)) {
    return;
}
```

Almost every listener of Raureif begins like this, and the order matters:

- **`climate.isActive()` comes first.** Next to another season mod, all of Raureif does nothing. See [How the suite is built](how-it-is-built.md#when-raureif-is-switched-off).
- **Then the setting.** If a pack does not want it, it costs nothing.
- **Then the server.** The client only shows what the server says. Rules on the client are always wrong for somebody.
- **Then what is cheap,** and last what has to look at the world.

After that it asks Kern's `ClimateApi` whether there is a roof or a fire. It never asks the game for the temperature of the biome, because only Kern knows the season.

If the crop refuses, `event.setSuccessful(false)` stops it, and the player gets the message above the hotbar. For a dispenser, there is no player. Who forgets that crashes the server.

### 3. Registering it

One line in `WetterMod`. The priority is the interesting part:

```java
// Low, so other mods decide first.
NeoForge.EVENT_BUS.addListener(EventPriority.LOW, new CropGrowthListener(ClimateApi.get())::onCropGrow);
NeoForge.EVENT_BUS.addListener(EventPriority.LOW, new BoneMealListener(ClimateApi.get())::onBoneMeal);
```

### 4. Texts

Two files, always both: `en_us.json` and `de_de.json` in `wetter/src/main/resources/assets/raureif_wetter/lang`. A test compares the English text in the code with that in the file. If you do not speak German, write the English one into both and say so in the pull request.

### 5. Tests

The rule has a unit test with a table of temperatures, in `wetter/src/test`. What happens in the world has a **game test** in `wetter/src/gametest`: it runs on a real server, places wheat, clicks with bone meal and looks.

```java
session.setClimate("winter", -13);
List<Component> needsHeat = List.of(BoneMealListener.message(Remedy.HEATED_ROOF));
session.click(WHEAT, false, needsHeat, "exposed at -13");
session.click(ripe, false, List.of(), "ripe and exposed at -13");
session.click(Blocks.OAK_SAPLING.defaultBlockState(), true, List.of(), "sapling at -13");
```

`Session` is a helper of this test that puts everything back at the end. You will find one in most test classes, and can copy its idea. Why putting back matters is in [Tests](tests.md#one-world-for-everybody).

```sh
./gradlew :wetter:test                  # only the rules
./gradlew :wetter:runGameTestServer     # inside the game, with Kern
```

**Break the rule once and look whether the test fails.** A test that is green in both cases is decoration.

### 6. Tell people

Players read [Farming](../guide/farming.md), pack makers read [Bone meal in cold and heat](../packs/bone-meal.md), and `CHANGELOG.md` gets a line that a player understands. `./gradlew checkWiki` finds broken links and pages that nobody can reach.

## Now yours

1. **Create an issue first** if it is more than a small correction. It would be sad if you spend your weekend on something that we left out on purpose. The pages here say what was tried and left, where we know it.
2. **Look whether it needs Java at all.** Which plant likes which temperature, which block is warm, which machine smokes, which biome is mild: all that is data, and a pull request with three lines of JSON is a good one. See the [reference for pack makers](../README.md#reference-for-pack-makers) and [Machines of other mods](machines-of-other-mods.md).
3. **Find the mod that it belongs to.** Temperature and calendar: Kern. Weather and plants: Wetter. Players and animals: Hitze. If it adds a block, it belongs to none of them, see [Adding a mod](adding-a-mod.md#no-blocks).
4. **Start with the rule and its test.** If you cannot write down the rule without the word "block", take a step back.
5. **Ask what happens when it is off,** when nobody is there, when a chunk is not loaded, and when 50 players do it at once. This is where bugs hide.
6. Run `./gradlew build -PwithoutBruecken` and the game tests of your mod, then open a pull request. GitHub runs the rest, see [Checks on GitHub](checks-and-releases.md#checks).

## Where to look for what

| You look for | It is in |
| --- | --- |
| Where a mod begins, and a list of everything that it does | The class `<Name>Mod`, such as `WetterMod` |
| Its settings | `<Name>Config` |
| A rule or a number | `src/domain`. The Javadoc says why the number is as it is. |
| What other mods may use | `src/api` |
| How an idea works in the world | The class in `platform` with the same name as the rule |
| Why something is not done | The Javadoc of the class, then the pages here |
| How all mods are built | `build-logic`. A mod itself only says `id("raureif.mod")`. |

The smallest mod with all parts is Zeit, so read that one first if you want to see a whole one. Wetter is the largest. Do not start with `WaterIce` or `CatchUp`: they are about frozen rivers and chunks that nobody has seen for a year, and need a quiet day.
