# Adding a mod

[Developer wiki](README.md)

First the question whether it should be one. A new mod is a new file for players, a new page to write, and a new thing that can be missing. It is right if **a pack could want it without the others, or want all others without it**. Otherwise it is a feature of a mod that exists.

## No blocks

Kern and the feature mods add no blocks, and that is a promise: you can take each of them out of a world, and no hole stays where a block was. **Whatever adds blocks is a mod of its own,** such as Glut with its heaters and greenhouse glass, Strom, or Warte. Zeit turns stone into mossy stone of the game for the same reason, and Wege builds its bridges from blocks that everybody has.

## Step by step

Take `zeit/` as the pattern. It is the smallest mod that has everything.

1. **Create the folder** with `gradle.properties`, `build.gradle.kts` and `src/main/templates/META-INF/neoforge.mods.toml`, and include it in `settings.gradle.kts`. The `build.gradle.kts` only applies `raureif.mod`. That one line brings layers, tests, jars and releases.
2. **Decide whether it needs Kern.** `kern_version_range` in its `gradle.properties` makes it a feature mod: it compiles against Kern's API only, and Kern is there when the game runs. Without this line, the mod stands alone, like Weite and Wege.
3. **Write its main class** like `ZeitMod`: settings, attachments, triggers, data maps, then listeners. Read from top to bottom, it is the list of everything that the mod does.
4. **Add an `src/api` folder only if** other mods need something. What is in there cannot be taken back easily. An API is published by itself if the folder exists. Mark what is new as `@ApiStatus.Experimental`.
5. **Add a class that implements `ModState`** beside its tests, or the run with all mods fails. See [Tests](tests.md#one-world-for-everybody).
6. **Show it to people:** a row in the README and on [the page about installing](../guide/install.md), a page in `wiki/guide` and one with its settings in `wiki/packs`, the list on the [start page](../README.md), the menu in `website/zensical.toml`, and the form for bugs. `./gradlew checkWiki` complains if there is no page about it, or if nothing leads to it. `displayURL` in its `neoforge.mods.toml` leads to its page on the website.
7. **For CurseForge,** the maintainer creates its page. Put its number and the end of its address into `gradle.properties` as `curseforge_id` and `curseforge_slug`. If players do not need the mod to join a server, add `curseforge_environment=Server`. If it is of little use without another of our mods, name that one in `curseforge_optional`, as Warte does with Wetter. Without a number, a release leaves CurseForge out.
8. Look at the names of the others. They are German, short, and one thing that you can feel.

It joins the BOM and the checks on GitHub by itself.

## What it has to do from the first day

- Do nothing [while Raureif is switched off](how-it-is-built.md#when-raureif-is-switched-off), if it needs Kern.
- Work with Kern alone, and next to all others.
- Say in a command why something happens or does not. "Why does my wheat not grow?" needs an answer in the game, not in our heads. `/raureif growth`, `warmth`, `water`, `air` and `aging` all have the same idea: how it is here, why, and what would help.
- Be worth its [part of a tick](measuring-speed.md).
