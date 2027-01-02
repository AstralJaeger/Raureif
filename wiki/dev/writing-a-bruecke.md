# Writing a Brücke

[Developer wiki](README.md)

A Brücke, German for bridge, is a small mod that connects Raureif with one other mod. In a train of Create, the roof above you is not a block in the world, so no data file can tell Hitze that it keeps the snow off. That is when you need one.

**Only write one if data is not enough.** [Machines of other mods](machines-of-other-mods.md) says what data can do.

*Why a mod of its own:* it has to follow the other mod, and sometimes that means a new version on a Tuesday. If this code were in Hitze, each update of Create would put all players of Hitze at risk, also those without Create. So a Brücke has its own version, changelog entry and release.

## How it stays alive

The other mod will change. The question is only what happens then.

```mermaid
flowchart TD
    M["BrueckeCreateMod<br/>names no foreign class"] -->|"Is Hitze installed?"| S["Shelter<br/>events of Hitze, and a Guard"]
    S -->|"only inside of the Guard"| C["Contraptions<br/>the only one for trains that names Create"]
    C --> X["Create"]
    C -. "a method is gone" .-> G["Guard: this part is off,<br/>one line in the log, the game goes on"]
```

The picture shows the part for trains. Java looks for a class when it is needed for the first time, not when the game starts. So all code of a part that names a class of the other mod is in **one** class, and only a `Guard` of Kern touches it. [Blocks](#if-it-brings-blocks) need more than one. If something is missing, the error comes up there, where somebody catches it.

```java
static void register() {
    NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
        if (!event.getLevel().isClientSide()) {
            // Also while the setting is off, or contraptions would be unknown when somebody switches it on.
            GUARD.keepUp(() -> Contraptions.onJoin(event.getEntity()));
        }
    });
    NeoForge.EVENT_BUS.addListener((SurroundingsEvent event) -> GUARD.run(() -> Contraptions.addTo(event)));
}
```

[Code for other mods](../api/other-mods.md) explains the `Guard`. Your own mod can use it too.

## If it brings blocks

Brücke Create also has a heater and a cooler, and their classes extend those of Create. Three things are different then:

- **The blocks must be there even if the other mod does not fit.** A block that nobody registers is gone from the world. So `Machines` loads these classes in the constructor of the mod, inside of a `Guard`. If that fails, it registers `StandIn` with the same names and states, which does nothing. After an update of the Brücke, the machines run again.
- **A Guard cannot help later.** Once the blocks are there, the other mod calls them, and not the other way round. So keep them small, and leave everything about heat to `ClimateDevice` of Kern.
- **Every player needs the Brücke,** and not only the server. Write that into the README and the changelog.

## Step by step

1. **Pin the other mod.** Add the exact file to `packtest/mods.txt`, and those of the libraries that it needs. A line has a set, the name of the project at Modrinth, the ID of the version, the name of the file and its SHA-512. Take the set `machines`. Only if the mod switches off a part of Raureif, as Cold Sweat does with Hitze, invent a set for it, such as `coldsweat`: that is a run of its own, `runColdsweat`. The Brücke is compiled against the file, and Gradle checks the hash before each compilation and each time it starts the game.
2. **Create the folder** `bruecken/<name>/` like `bruecken/create/`, and add the name to the list in `settings.gradle.kts`. The project is called `bruecke-<name>`, and so is its tag. Its `build.gradle.kts` only applies `raureif.bruecke`, which explains at its top what `gradle.properties` needs.
3. **Set the range of versions.** Start with the version that you have tested, and leave the end open: outside of the range, NeoForge does not start the game at all. Also write that version into `other_mod_tested_version`. `Guard.noteNewerVersion` then writes a line to the log if a player has a newer one.
4. **Never use anything of Raureif except its APIs.** If something is missing there, add it in a way that others can use too. `SurroundingsEvent` of Hitze was made for Create, and now every mod with tents can use it.
5. **One guard and one setting for each part** that players could do without. Prefer the public API of the other mod to its internals, and never copy its code or use its assets.
6. **If a feature mod is missing, its part does nothing.** Classes with events of that mod must not be loaded then. In the picture above, this is the question before `Shelter`.
7. **Keep the rules in classes that know nothing of the other mod,** and test them with stand-ins. `:bruecke-<name>:runGameTestServer` runs them, with the other mod installed.
8. **Then test the real thing,** in a class `PackGameTests` with `@GameTestHolder("raureif_packtest_<set>")`. It runs in `packtest`, next to all other mods of its set, and may use classes of the other mod. All other tests of a Brücke run there once more, so they must also pass next to these mods. For a new set, copy the empty structure of another one in `packtest/src/main/resources`.
9. **If scripts or other files of a user belong to it,** keep examples as real files, as in `bruecken/kubejs/examples/`. Its tests load them, check what they do, and compare them with the wiki.
10. **Tell people.** Add it to the README, to [the page about installing](../guide/install.md), to the page about the other mod, and to the form for bugs. The CI finds it by itself. The maintainer runs `.github/repository/setup.sh` for its label. If it gets a page at CurseForge, its `gradle.properties` also needs `curseforge_required`, the end of the address of the other mod there. All mods in `feature_mods` are named there as optional.

That mod and Kern are required, all others are optional. The run of `together` leaves the Brücken out, because they do not start without the other mod, and `-PwithoutBruecken` leaves them out of the whole build. The CI builds the other mods like that, so they do not depend on a download, and has a job of its own for each Brücke.

## What we left out, and why

- **A Brücke for Serene Seasons,** and for any other season mod. See [When Raureif is switched off](how-it-is-built.md#when-raureif-is-switched-off).
- **An upper end for the version** of the other mod. It is the careful choice on paper. But each update of that mod could then stop the game, although the Brücke would still work.
- **An event for each attempt of a plant to grow,** for KubeJS. A large farm would call the script all the time. Packs can change the numbers instead.
