# Raureif

Small NeoForge mods that make the environment matter in large modpacks: seasons, weather, heat and cold that you have to prepare for, and long ways between climate zones. The name is German for hoarfrost.

| Mod | Purpose | Status |
| --- | --- | --- |
| Raureif: Kern | Calendar and local climate, used by all other mods | In development |
| Raureif: Wetter | Crops, trees and bees that follow the temperature, and rain, snow and ice that follow season and temperature. Hail, frosts, heatwaves and blizzards need some preparation. Needs Kern. | In development |
| Raureif: Wasser | Small ponds and pools only renew as long as there is water left, and rain fills them up. Rivers, oceans and large lakes are endless. In summer, there can be a drought. Needs Kern. | In development |
| Raureif: Dunst | Burning fuel makes smoke that spreads and clears. Large factories bring haze and smog, and rain through smog slows down crops. Needs Kern. | In development |
| Raureif: Zeit | Some stones outside slowly turn mossy or crack, depending on climate. An axe makes them new, and honeycomb keeps them as they are. Needs Kern. | In development |
| Raureif: Weite | New worlds have larger climate zones and mountain areas, also with biome mods such as Terralith. Works without Kern, and only on the server if you like. | In development |
| Raureif: Hitze | Players feel heat and cold, and find shelter from them. Linings for armour help. Animals grow up sooner in a comfortable barn. Needs Kern. | In development |
| Raureif: Brücke Cold Sweat | Cold Sweat takes the temperature of biomes, seasons, nights and weather from Raureif. Needs Kern and Cold Sweat. | In development |
| Raureif: Brücke Create | Roofs and heat sources on trains and other contraptions of Create count for Hitze. Needs Kern, Hitze and Create. | In development |
| Raureif: Brücke KubeJS | Scripts of KubeJS hear of seasons, weather, water, air and aging blocks, and can ask for them. Needs Kern and KubeJS. | In development |

Wetter, Hitze, Wasser, Dunst and Zeit work without each other, and Weite without all others. A Brücke, German for bridge, connects Raureif with one other mod and has versions of its own. Target: Minecraft 1.21.1 on NeoForge.

## Install

1. Install NeoForge 21.1.268 or newer for Minecraft 1.21.1.
2. Put Kern and the mods you want into the `mods` folder. Only Weite does not need Kern. Releases are on [GitHub](https://github.com/AstralJaeger/Raureif/releases). Until there is a first one, [build](#build) them yourself.
3. Install the mods on both the server and every client. This is true for each of them: a client with one of the mods can only join servers with the same mod, and such a server only accepts clients that have it too. Only Weite and the Brücken are different: the server is enough, and players can join with or without them.

## Where to find what

| You want to | Read |
| --- | --- |
| Play | [Guide for players](wiki/README.md#guide-for-players) |
| Make a modpack or run a server | [Reference for pack makers](wiki/README.md#reference-for-pack-makers) |
| Write a mod that works with Raureif | [Reference for mod developers](wiki/README.md#reference-for-mod-developers) |
| See what has changed | [Changelog](CHANGELOG.md) |
| Report a problem or an idea | [Issues](https://github.com/AstralJaeger/Raureif/issues) |
| Help | [Contributing](CONTRIBUTING.md) |

## Build

You need a Java 21 JDK.

```sh
./gradlew build                     # all mods and unit tests
./gradlew runGameTestServer         # tests inside the game
./gradlew :packtest:packtest        # tests next to real mods such as Create, which are downloaded for it
./gradlew :benchmark:benchmark      # how long the server takes, see CONTRIBUTING.md
./gradlew :kern:runClient           # start the game with Kern only
./gradlew :wetter:runClient         # start the game with Kern and Wetter
./gradlew :hitze:runClient          # start the game with Kern and Hitze
./gradlew :wasser:runClient         # start the game with Kern and Wasser
./gradlew :dunst:runClient          # start the game with Kern and Dunst
./gradlew :zeit:runClient           # start the game with Kern and Zeit
./gradlew :weite:runClient          # start the game with Weite only
./gradlew :bruecke-cold-sweat:runClient # start the game with Kern, Cold Sweat and the Brücke
./gradlew :bruecke-create:runClient # start the game with Kern, Hitze, Create and the Brücke
./gradlew :bruecke-kubejs:runClient # start the game with Kern, Wetter, Hitze, Wasser, Dunst, Zeit, KubeJS and the Brücke
./gradlew :together:runClient       # start the game with all mods
```

The Brücken need Cold Sweat, Create and KubeJS to be built, so Gradle downloads them from Modrinth. With `-PwithoutBruecken`, everything else is built without it.

The mods are in `<mod>/build/libs`, and the Brücken in `bruecken/<name>/build/libs`. Jars with `-api`, `-sources` or `-javadoc` in their name are only for developers.

## License

[Apache 2.0](LICENSE)
