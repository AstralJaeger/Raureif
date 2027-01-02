# Raureif

![The logo of Raureif, a snowflake and the name with hoarfrost on them, over the same village four times, in slices: green trees in summer, white leaves in the first frost, a house in the snow, and a blizzard that hides everything but the closest tree](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/title-readme.jpg)

*Summer, frost and snow are shown with the shader pack [Photon](https://modrinth.com/shader/photon-shader) 1.4 by SixthSurge, and the blizzard without it. No shader pack comes with the mods.*

Small NeoForge mods that make the environment matter in large modpacks: seasons, weather, heat and cold that you have to prepare for, and long ways between climate zones. Raureif is German for hoarfrost, and the names of the mods are German too. Everything is in development, for Minecraft 1.21.1 on NeoForge.

**New here?** [Your first year](wiki/guide/your-first-year.md) tells you what to do on day 1, and what to have ready before winter.

| Mod | The name means | What it does |
| --- | --- | --- |
| Raureif: Kern | Core | The calendar with four seasons, and how warm it is in each place. All other mods except Weite and Wege need it. |
| Raureif: Wetter | Weather | Crops, trees and bees follow the temperature. Rain, snow and ice follow the season. Hail, frosts, heatwaves and blizzards are announced, so you can prepare. |
| Raureif: Hitze | Heat | You feel heat, and cold too. A roof, a fire, water and linings for your armour help. Animals grow up sooner in a comfortable barn. |
| Raureif: Glut | Embers | A brick heater and a cooler for whole rooms. They run on everything that burns in a furnace, but only while it is needed. Below greenhouse glass, crops grow well all year. |
| Raureif: Strom | Electricity | An electric heater and an air conditioner for the energy of any tech mod. They draw as much as the room really needs, and if that is more than they get, it stays too cold. |
| Raureif: Warte | Lookout | A weather station that sees frosts, heatwaves, hail and blizzards coming, and warns you with redstone and a bell before the sky does. |
| Raureif: Wasser | Water | Small ponds only refill slowly once their water is used up, and in most places faster in rain. Rivers, oceans and large lakes are endless. In summer, there can be a drought. |
| Raureif: Dunst | Haze | Burning fuel makes smoke that spreads and clears. Large factories bring haze and smog, and rain through smog slows down crops. |
| Raureif: Zeit | Time | Some stones outside slowly turn mossy or crack. An axe makes them new, and honeycomb keeps them as they are. |
| Raureif: Weite | Wide open space | New worlds have larger climate zones, mountain areas, continents and oceans, also with biome mods such as Terralith. Works without Kern. |
| Raureif: Wege | Ways | New land has remains of ancient roads: broken bridges, short pieces of path, and signs that point to villages. Works without Kern. |

| | |
| --- | --- |
| ![Hoarfrost on the leaves of several kinds of trees at sunrise](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/hoarfrost.jpg) Wetter: hoarfrost on a cold morning | ![A greenhouse with ripe crops in the snow](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/greenhouse.jpg) Wetter: a greenhouse with a fire. Outside, nothing grows. |
| ![A village in deep snow](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/village-snow.jpg) Wetter: a village in winter | ![The same village in a blizzard](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/village-blizzard.jpg) Wetter: the same village in a blizzard |
| ![A factory in clean air](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/factory-clean.jpg) Dunst: a new factory | ![The same factory in smog](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/factory-smog.jpg) Dunst: the same factory after its 344 blast furnaces have burned for 10 hours |
| ![A new wall](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/wall-new.jpg) Zeit: a new wall | ![The same wall with moss and cracks](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/wall-aged.jpg) Zeit: the same wall after a long time |
| ![A ruined bridge over a river](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/bridge.jpg) Wege: what is left of a bridge | ![A sign at the bridge that names a village, its direction and its distance](https://github.com/AstralJaeger/Raureif/releases/download/pictures-7/bridge-sign.jpg) Wege: its sign shows the way to a village |

Wetter, Hitze, Glut, Strom, Warte, Wasser, Dunst and Zeit do not need each other, but Warte has nothing to see without Wetter. Start with Kern, Wetter and Hitze if you only want a few.

A Brücke, German for bridge, connects Raureif with one other mod:

| Mod | What it does | Needs |
| --- | --- | --- |
| Raureif: Brücke Cold Sweat | Cold Sweat takes the temperature of biomes, seasons, nights and weather from Raureif. | Kern, Cold Sweat |
| Raureif: Brücke Create | A heater and a cooler that run on the rotation of Create. Roofs and heat sources on its trains and other contraptions count for Hitze. | Kern, Create |
| Raureif: Brücke KubeJS | KubeJS scripts can react to seasons, weather, water, air and aging blocks, and read their values. | Kern, KubeJS |

## Install

**These are alphas:** things can still break or change, so make copies of your world.

| You want | Take it from |
| --- | --- |
| To play, without putting anything together. **This is right for most people.** | The modpack [Raureif: Public Test](https://raureif.astraljaeger.dev/rpt/), for Prism Launcher. It has all eight mods and a few large machine mods, and updates itself. |
| Single mods, for your own pack | The [releases on GitHub](https://github.com/AstralJaeger/Raureif/releases), for all mods and Brücken. Follow the steps below. |
| The mods on CurseForge | Soon. People there look at each file before everybody can see it. The pages: [Kern](https://www.curseforge.com/minecraft/mc-mods/raureif-kern), [Wetter](https://www.curseforge.com/minecraft/mc-mods/raureif-wetter), [Hitze](https://www.curseforge.com/minecraft/mc-mods/raureif-hitze), [Glut](https://www.curseforge.com/minecraft/mc-mods/raureif-glut), [Strom](https://www.curseforge.com/minecraft/mc-mods/raureif-strom), [Warte](https://www.curseforge.com/minecraft/mc-mods/raureif-warte), [Wasser](https://www.curseforge.com/minecraft/mc-mods/raureif-wasser), [Dunst](https://www.curseforge.com/minecraft/mc-mods/raureif-dunst), [Zeit](https://www.curseforge.com/minecraft/mc-mods/raureif-zeit), [Weite](https://www.curseforge.com/minecraft/mc-mods/raureif-weite), [Wege](https://www.curseforge.com/minecraft/mc-mods/raureif-wege) and [Brücke Create](https://www.curseforge.com/minecraft/mc-mods/raureif-brucke-create). Until then, take the files from GitHub. |

To put single mods into your own pack:

1. Install NeoForge 21.1.268 or newer for Minecraft 1.21.1.
2. On GitHub, take the file that the text of the release names. The others are for developers.
3. Put Kern and the mods you want into the `mods` folder. Only Weite and Wege do not need Kern.
4. On a server, every player needs the same Raureif mods as the server. Only Weite, Wege and the Brücken for Cold Sweat and KubeJS are different: there, the server is enough.

To check that a file really comes from here, run `gh attestation verify <file> --repo AstralJaeger/Raureif` with the [GitHub CLI](https://cli.github.com). It also works [with the signature](CONTRIBUTING.md#check-a-file).

**Incompatible with Serene Seasons, Homeostatic Seasons and Ecliptic Seasons.** Running them side by side is not supported: next to one of them, all Raureif mods except Weite and Wege switch themselves off. Keep Weite if your world was created with it. [More about this](wiki/guide/other-season-mods.md)

Next to Cold Sweat, Tough As Nails and similar mods, Hitze lets the other mod decide how warm or cold you are. [More about this](wiki/guide/other-temperature-mods.md)

### In a world that you already have

You can add every mod to an existing world, and remove it again. The one exception: never remove Weite from a world that was created with it. Make a copy of the world first, as always.

| Mod | If you add it | If you remove it |
| --- | --- | --- |
| Kern | The calendar begins on the first day of spring. | The other mods except Weite and Wege need it, so remove them too. |
| Wetter | Snow and ice soon fit the season, also in old places. Snow that you have placed outdoors can melt. | **Wait for summer first.** Snow and ice that are left never melt in warm places, frozen streams stay packed ice, and grass below deep snow turns to dirt. |
| Hitze | Nothing changes in the world. | Armour only loses its linings. Loose linings are gone. |
| Glut | Nothing changes. You build its blocks yourself. | Its heaters, coolers and glass are gone, with the fuel in them. |
| Strom | Nothing changes. You build its blocks yourself. | Its heaters and air conditioners are gone. |
| Warte | Nothing changes. You build its station yourself. | Its stations, calendars and barometers are gone. |
| Wasser | Small ponds are limited from now on, and full at first. | All water renews again. |
| Dunst | The air is clean at first. | Nothing is left. |
| Zeit | Your buildings begin to age. | Mossy and cracked blocks stay as they are. |
| Weite | Nothing changes. Only new worlds are larger. | **Never remove it from a world that was created with it.** New land would no longer fit to the old, with cliffs and straight borders. |
| Wege | Remains only appear in land that nobody has seen yet. | Remains stay. They are ordinary blocks of the game. |
| Brücken | They work at once. | The heaters and coolers of Brücke Create are gone. Nothing else is left. |

## Where to find what

| You want to | Read |
| --- | --- |
| Play | The [website](https://raureif.astraljaeger.dev/), and there first [Your first year](https://raureif.astraljaeger.dev/guide/your-first-year/) |
| Make a modpack or run a server | [Reference for pack makers](https://raureif.astraljaeger.dev/packs/) |
| Write a mod that works with Raureif, or change Raureif | [Developer wiki](https://github.com/AstralJaeger/Raureif/wiki) |
| Read all of it without leaving this repository | [The folder `wiki`](wiki/README.md) |
| See what has changed | [Changelog](CHANGELOG.md) |
| Report a problem or an idea | [Issues](https://github.com/AstralJaeger/Raureif/issues) |
| Help | [Contributing](CONTRIBUTING.md) |

## Build

You need a Java 21 JDK.

```sh
./gradlew build                     # all mods and unit tests
./gradlew runGameTestServer         # tests inside the game
./gradlew :packtest:packtest        # tests next to real mods such as Create, which are downloaded for it
./gradlew :benchmark:benchmark      # how long the server takes
./gradlew :kern:runClient           # start the game with Kern only
./gradlew :wetter:runClient         # start the game with Kern and Wetter
./gradlew :hitze:runClient          # start the game with Kern and Hitze
./gradlew :wasser:runClient         # start the game with Kern and Wasser
./gradlew :dunst:runClient          # start the game with Kern and Dunst
./gradlew :zeit:runClient           # start the game with Kern and Zeit
./gradlew :weite:runClient          # start the game with Weite only
./gradlew :wege:runClient           # start the game with Wege only
./gradlew :bruecke-cold-sweat:runClient # start the game with Kern, Cold Sweat and the Brücke
./gradlew :bruecke-create:runClient # start the game with Kern, Hitze, Create and the Brücke
./gradlew :bruecke-kubejs:runClient # start the game with Kern, Wetter, Hitze, Wasser, Dunst, Zeit, KubeJS and the Brücke
./gradlew :together:runClient       # start the game with all mods
```

On Windows, write `gradlew.bat` instead of `./gradlew`. The Brücken need Cold Sweat, Create and KubeJS to be built, so Gradle downloads them from Modrinth. Add `-PwithoutBruecken` to leave out the Brücken and these downloads.

The mods are in `<mod>/build/libs`, and the Brücken in `bruecken/<name>/build/libs`. Jars with `-api`, `-sources` or `-javadoc` in their name are only for developers.

## Made with AI

The ideas and decisions come from the maintainer. Most of the code, the texts and the logo were made by AI agents, and every change is checked by automatic tests in the real game. All of it is open, so you can look for yourself.

## License

[Apache 2.0](LICENSE)

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.

You have a question or a problem? Create an [issue](https://github.com/AstralJaeger/Raureif/issues) in this repository.

## Support

All mods are free and stay free, and a donation unlocks nothing, not even better weather. It only keeps the developer warm until the next blizzard.

[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/T6T11B137) [GitHub Sponsors](https://github.com/sponsors/AstralJaeger)
