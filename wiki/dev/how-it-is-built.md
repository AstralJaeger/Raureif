# How the suite is built

[Developer wiki](README.md)

Raureif is many small mods in one repository. Kern has the calendar and the temperature. Everything else asks it.

```mermaid
flowchart TD
    Bridges["Brücken<br/>Create, Cold Sweat, KubeJS"]
    Features["Feature mods<br/>Wetter, Hitze, Wasser, Dunst, Zeit"]
    Kern["Kern<br/>calendar, temperature, conditions"]
    Alone["On their own<br/>Weite, Wege"]
    Bridges --> Kern
    Bridges -. "only if they are there" .-> Features
    Features --> Kern
```

**An arrow means: compiles against its API.** There is no arrow between two feature mods, and there must never be one.

## Why so many mods

A pack with its own water mod does not want ours, but may want the winter. With one large mod, it would have to find the switch, and hope that the switch is complete. With small ones, it leaves out a file.

The price is that no mod may rely on another one being there. Hitze cannot say "ask Wetter whether there is a blizzard", because Wetter may be missing. How they still know about each other is on [its own page](working-together.md).

| Mod | Its question |
| --- | --- |
| Kern | What day is it, and how warm is it here? |
| Wetter | What falls from the sky, and what does it do to plants, snow and ice? |
| Hitze | What do players and animals feel? |
| Wasser | Does this water renew? |
| Dunst | How much smoke is in this chunk? |
| Zeit | What does this wall look like after a year? |
| Weite | How large is the land? |
| Wege | What did others leave here before us? |

## Three layers

Each mod has its parts in separate source sets. So this is not a rule that somebody has to remember, but one that the compiler knows:

| Source set | Contains | May use |
| --- | --- | --- |
| `domain` | Rules and calculations | Plain Java only. Minecraft is not on its classpath. |
| `api` | Public interfaces and events, published as a file of its own | Minecraft and NeoForge |
| `main` | `platform`: events, storage, commands, screen. `application`: what puts rules together. | Everything |
| `test` | Unit tests of `domain` | |
| `gametest` | Tests inside the game, in no jar | |
| `scene` | Helps to take a picture, in no jar. Few mods have it. | |

Numbers change all the time. A season had 12 days and now has 36. Each change moves the limits of hail, frosts and harvests with it. A unit test can play through years of weather and say at once what a new number does. In the game, that is an evening for each try. This is the reason for `domain`, and not tidiness.

**Feature mods compile against `kern/src/api` alone.** If they need something of Kern that is not in there, it has to get into the API, where all mods can use it. The API is also what we promise not to break: `checkApi` compares it with the last release.

## When Raureif is switched off

Next to Serene Seasons, Homeostatic Seasons or Ecliptic Seasons, `ClimateApi.get().isActive()` is false, and **nothing of Raureif may have any effect**, except for Weite and Wege.

- **Always register everything:** blocks, items, data, attachments. If something registered is missing, the game throws away what it has saved about it, and the world of somebody who only tried another mod is damaged.
- **Ask `isActive()` before anything acts or changes saved data:** listeners, mixins, items. Temperatures are always 15 °C then, in case somebody forgets.
- **The client never asks.** It shows what the server sends, because both can have different mods.

*Planned and left:* in the first design, only Kern's own seasons went off next to such a mod, and a Brücke was to take over the seasons of Serene Seasons. The maintainer decided against both. Two mods that both want to be the winter are not a feature, so now we say it clearly and the player picks one.

Weite and Wege do not care, because they have nothing to do with seasons. If Weite switched itself off, new land would no longer fit to the old, with a cliff along the border.

Next to another mod with a **body temperature**, such as Cold Sweat, only the part of Hitze for players is off. Animals, Kern and Wetter go on. The list is in `OtherTemperatureMods`. Add a mod there if it has a file for our Minecraft version and lets players suffer from heat or cold by default. Take its ID from `META-INF/neoforge.mods.toml` in that file, not from its name or its page. Leave out thirst mods, libraries and addons that need a listed mod anyway. Then add it to `OtherTemperatureModsGameTests` and to [the table for packs](../packs/other-temperature-mods.md).

## Rules of each mod

Some mods have a promise to players that one careless line would break.

### Zeit never changes more than the look

It changes what people have built, so it has to be harmless. Three things make sure of it:

- **`SameBlock`** rejects each pair of blocks that differ in anything else, such as light, redstone or shape.
- **`Fate`** decides by seed and position alone whether a block will ever age. It is saved nowhere. **Never change its numbers,** or all buildings in all worlds would age a second time, in other spots. A test holds two of its results for ever.
- **Nothing is updated around a changed block,** so no machine notices it.

Do not add entries for blocks of other mods without a condition that the mod is loaded, and none for blocks that a multiblock structure uses.

### Weite never changes land that exists

It stretches the noise of the world generator, and saves its factors in `raureif_weite.dat` when a world is created. It never follows a changed setting afterwards. If you change what it stretches, raise the format of that file and keep the old way for older files.

### Wasser never removes water

It only decides whether a **new** source may form. So whatever goes wrong, nobody finds their lake empty.

### Hitze never harms animals

Comfort is a bonus. Nobody wants to come home to a dead dog because of a number of ours.

## What was tried and left

| Idea | Why not |
| --- | --- |
| A fixed season for each biome | Cold biomes are simply always colder. Each place gets its own winter from the same curve, without a list that somebody has to keep. |
| Seasons as steps of temperature | The year changed four times, and stood still in between. Now it is a smooth curve, so late frosts in spring and early ones in fall make sense. |
| Speed of crops by season | Nothing grew in a desert at 22 °C because the calendar said winter, but wheat grew in the taiga at -9 °C because it said spring. Now the temperature decides. |
| Sets of winter and summer armour | Two linings go into any armour instead, so people can wear the armour of their pack. |
| Hiding the plan of the weather | It follows from the seed, and who works it out has earned it. |
| Water near machines never freezes | It may freeze, and keeping it open is a task for the player. A fire or a heater does it. |
| Less than 0.5 ms per tick also in snow | It would make snow slower to appear, or chunks arrive late. See [Measuring speed](measuring-speed.md). |
