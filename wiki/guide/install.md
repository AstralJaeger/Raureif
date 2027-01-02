# Install Raureif

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.2, Raureif: Wetter 0.1.0-alpha.3, Raureif: Hitze 0.1.0-alpha.2, Raureif: Glut 0.1.0-alpha.2, Raureif: Strom 0.1.0-alpha.1, Raureif: Warte 0.1.0-alpha.1, Raureif: Wasser 0.1.0-alpha.2, Raureif: Dunst 0.1.0-alpha.2, Raureif: Zeit 0.1.0-alpha.2, Raureif: Weite 0.1.0-alpha.1, Raureif: Wege 0.1.0-alpha.1, Raureif: Brücke Cold Sweat 0.1.0-alpha.1, Raureif: Brücke Create 0.1.0-alpha.2, Raureif: Brücke KubeJS 0.1.0-alpha.2 on Minecraft 1.21.1

Raureif is many small mods, and you take only those that you want. **Not sure? Take Kern, Wetter and Hitze.** That is a whole year with fields, weather and cold. You can add all others later, except for [Weite](#weite-before-the-world-and-for-ever).

## Get the files

**These are alphas:** things can still break or change, so make copies of your world.

| You want | Take it from |
| --- | --- |
| To play, without putting anything together | The modpack [Raureif: Public Test](https://raureif.astraljaeger.dev/rpt/) for Prism Launcher, which updates itself |
| Single mods | The [releases on GitHub](https://github.com/AstralJaeger/Raureif/releases), for all mods |
| Single mods from CurseForge | The linked names in the [tables below](#who-needs-which-mod) lead there. People at CurseForge look at each file first, so a page or a file can still be missing. Then take it from GitHub. The Brücken for Cold Sweat and KubeJS are only on GitHub. |

1. Install NeoForge 21.1.268 or newer for Minecraft 1.21.1.
2. On GitHub, take the file that the text of the release names. The others are for developers.
3. Put the files into the `mods` folder, and Kern with them. Only Weite and Wege do not need it.
4. Do the same on your server, see [On a server](#on-a-server).

**Serene Seasons, Homeostatic Seasons and Ecliptic Seasons do not go together with Raureif.** Next to one of them, all mods except Weite and Wege switch themselves off. [More about this](other-season-mods.md)

## Who needs which mod

| Mod | What it does | It needs | On a server |
| --- | --- | --- | --- |
| [Raureif: Kern](https://www.curseforge.com/minecraft/mc-mods/raureif-kern) | A [calendar with four seasons](seasons.md), and a temperature in each place | Nothing | Server and players |
| [Raureif: Wetter](https://www.curseforge.com/minecraft/mc-mods/raureif-wetter) | [Crops](farming.md) follow the temperature, and there is snow, ice, hail, [blizzards and heatwaves](weather-events.md) | Kern | Server and players |
| [Raureif: Hitze](https://www.curseforge.com/minecraft/mc-mods/raureif-hitze) | You feel [heat and cold](heat-and-cold.md), and animals like a warm barn | Kern | Server and players |
| [Raureif: Glut](https://www.curseforge.com/minecraft/mc-mods/raureif-glut) | [Heaters, coolers](heaters-and-coolers.md) and greenhouse glass, for coal and wood, and [rainwater](rainwater.md) for fields | Kern. Only useful with Wetter or Hitze | Server and players |
| [Raureif: Strom](https://www.curseforge.com/minecraft/mc-mods/raureif-strom) | An [electric heater and an air conditioner](electric-heating.md) for FE | Kern, and a mod that makes FE. Only useful with Wetter or Hitze | Server and players |
| [Raureif: Warte](https://www.curseforge.com/minecraft/mc-mods/raureif-warte) | A [weather station](weather-station.md) that warns you early | Kern. Only useful with Wetter | Server and players |
| [Raureif: Wasser](https://www.curseforge.com/minecraft/mc-mods/raureif-wasser) | Small ponds [run out](water.md), and rain fills them again | Kern | Server and players |
| [Raureif: Dunst](https://www.curseforge.com/minecraft/mc-mods/raureif-dunst) | Burning fuel makes [smoke](smoke.md), and a lot of it makes smog | Kern | Server and players |
| [Raureif: Zeit](https://www.curseforge.com/minecraft/mc-mods/raureif-zeit) | Stone outside slowly turns [mossy or cracks](aging.md) | Kern | Server and players |
| [Raureif: Weite](https://www.curseforge.com/minecraft/mc-mods/raureif-weite) | New worlds have [larger biomes](larger-biomes.md), continents and oceans | Nothing, not even Kern | Only the server |
| [Raureif: Wege](https://www.curseforge.com/minecraft/mc-mods/raureif-wege) | [Broken bridges and old paths](ancient-roads.md) in new land | Nothing, not even Kern | Only the server |

A Brücke, German for bridge, connects Raureif with one other mod:

| Mod | What it does | It needs | On a server |
| --- | --- | --- | --- |
| [Raureif: Brücke Create](https://www.curseforge.com/minecraft/mc-mods/raureif-brucke-create) | A [heater and a cooler that run on rotation](with-create.md). With Hitze, also warm trains | Kern, Create 6.0.10 or later. Only useful with Wetter or Hitze | Server and players |
| Raureif: Brücke Cold Sweat | Cold Sweat follows [the seasons and the weather](other-temperature-mods.md#with-cold-sweat) | Kern, Cold Sweat 2.4.5 or later | Only the server |
| Raureif: Brücke KubeJS | [Scripts](../packs/kubejs.md) can react to seasons, weather, water and air | Kern, KubeJS 2101.7.2 build 368 or later | Only the server |

In singleplayer, you are both, so you need each mod that you want.

## Which ones do I want?

| You want | Take |
| --- | --- |
| **Only seasons and farming** | Kern, Wetter. Blizzards and heatwaves harm your fields then, but not you. |
| **To survive heat and cold** | Kern, Wetter, Hitze |
| **A house with real heating** | Kern, Wetter, Hitze, Glut. Warte tells you when to light the fire. |
| **A tech pack with FE** | Kern, Wetter, Hitze, Strom. Dunst makes a factory smoke, and with Wasser, water is no longer endless everywhere. |
| **A Create pack** | Kern, Wetter, Hitze, Brücke Create. Dunst too, if steam engines should smoke. |
| **To keep Cold Sweat** | Kern, Wetter, Brücke Cold Sweat. You do not need Hitze. Glut and Strom then warm fields and hives, but not you: for that, take the hearth of Cold Sweat. |
| **Only larger land** | Weite, and nothing else. It needs a new world. |
| **Only something to find on the way** | Wege, and nothing else |
| **Something for a world that you already have** | All except Weite. [What happens then](#in-a-world-that-you-already-have) |
| **A server whose players install nothing** | Weite and Wege |
| **Everything** | All eleven go together. Take a Brücke only if you have its mod. |

## What makes little sense

- **Kern alone** shows you the season and can tell you the temperature. Nothing else happens, because it is there for the others.
- **Warte without Wetter** is blind. There is no weather to come.
- **Glut and Strom without Wetter and Hitze** warm a room in which nobody is cold and no crop minds. You need at least one of the two. This is also so for the machines of Brücke Create.
- **A Brücke without its mod** stops the game at the start, and NeoForge says what is missing.
- **Brücke KubeJS without a script of your own** does nothing.
- **Weite in an old world** does nothing either.

## Weite: before the world, and for ever

- **Add it before you create the world.** An old world keeps its size, also where nobody has been yet.
- **Never take it out of a world that was created with it.** New land would no longer fit to the old, with cliffs and straight borders. [More about this](larger-biomes.md)

## In a world that you already have

You can add every mod to an existing world, and remove it again. The one exception is Weite, as above. Make a copy of the world first, as always.

| Mod | If you add it | If you remove it |
| --- | --- | --- |
| Kern | The calendar begins on the first day of spring. | The other mods except Weite and Wege need it, so remove them too. |
| Wetter | Snow and ice soon fit the season, also in old places. Snow that you have placed outdoors can melt. | **Wait for summer first.** Snow and ice that are left never melt in warm places, frozen streams stay packed ice, and grass below deep snow turns to dirt. |
| Hitze | Nothing changes in the world. | Armour only loses its linings. Loose linings are gone. |
| Glut | Nothing changes. You build its blocks yourself. | All of its blocks are gone, with the fuel and the water in them. |
| Strom | Nothing changes. You build its blocks yourself. | Its heaters and air conditioners are gone. |
| Warte | Nothing changes. You build its station yourself. | Its stations, calendars and barometers are gone. |
| Wasser | Small ponds are limited from now on, and full at first. | All water renews again. |
| Dunst | The air is clean at first. | Nothing is left. |
| Zeit | Your buildings begin to age. | Mossy and cracked blocks stay as they are. |
| Weite | Nothing changes. Only new worlds are larger. | **Never remove it from a world that was created with it.** New land would no longer fit to the old, with cliffs and straight borders. |
| Wege | Remains only appear in land that nobody has seen yet. | Remains stay. They are ordinary blocks of the game. |
| Brücken | They work at once. | The heaters and coolers of Brücke Create are gone. Nothing else is left. |

## On a server

- **Every player needs the same Raureif mods as the server,** best in the same versions. Weite, Wege and the Brücken for Cold Sweat and KubeJS are different: there, the server is enough.
- **The settings of the server count** for everybody. [Server settings](../packs/settings.md) says where they are.

**For your own modpack:** [you may use all of them, and do not have to ask](../packs/modpacks.md).

## Check a file

To check that a file really comes from here, run `gh attestation verify <file> --repo AstralJaeger/Raureif` with the [GitHub CLI](https://cli.github.com). It also works [with the signature](../../CONTRIBUTING.md#check-a-file).
