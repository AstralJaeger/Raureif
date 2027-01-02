# Texts, website and wiki

[Developer wiki](README.md)

All texts are in the folder `wiki`, next to the code, and change in the same pull request. From there, they go to where people read them:

```mermaid
flowchart LR
    G["wiki/guide<br/>for players"] --> S["Website"]
    P["wiki/packs<br/>for pack makers"] --> S
    A["wiki/api<br/>for other mods"] --> W["GitHub wiki"]
    D["wiki/dev<br/>about the code"] --> W
```

*Why not write in the wiki of GitHub:* nobody reviews a change there, and no test can read it. The tests of this repository compare tables and examples in these texts with the real values. A table that is wrong turns the build red.

**Never change something in the GitHub wiki itself.** The next update throws it away. Each page there has a link to its file.

## Writing

- Each page has one topic, and says nothing that another one already says. Link to it instead.
- Plain words and short sentences. Many readers do not have English as their first language.
- **For players:** what happens, whether it can kill, and what helps. Without exact minutes, which they should find out. If a weather event can harm somebody, the guide must say so in plain words.
- **For packs:** all numbers, names and defaults. Exact times and damage of dangers are only in [Exact times and damage](../packs/danger-times.md).
- **For developers:** why it is as it is.

## What is checked

`./gradlew checkWiki` is a part of `build`. It fails if

- a link or an anchor leads nowhere, also in the README, the mods and the workflows,
- a page for players or packs is not on the [start page](../README.md), or not in the menu in `website/zensical.toml`,
- a page for developers is not in [the list here](README.md), which is also the menu of the GitHub wiki,
- a page names other versions of the mods than the build. `./gradlew updateWiki` writes the current ones into the third line.
- **Java code in `wiki/api` or `wiki/dev` is not in a source file.** So every example compiles. If you need a new one, write it into `kern/src/gametest`, in the folder `example`, and copy it from there.
- a recipe has no picture in the guide,
- a page shows a picture of the game that is [not published](taking-pictures.md#publish-them), or does not say what is in it.
- a text names another address of the website than `Markdown.WEBSITE` in `build-logic`. The mods take their links from there.

## The website

```sh
website/build.sh serve
```

This builds it and shows it at <http://localhost:8000>. It needs Python 3.12 or newer. Gradle makes the pages, and [Zensical](https://zensical.org) makes the website of them. The start page and the colours are in `website/start`.

`website/build.sh` stops if a page would load anything from another server. **The website has no cookies, no counters, and no fonts or scripts of others,** so it needs no banner, and nobody has to agree to anything. Zensical would show the number of stars on GitHub if it knew the repository, and each reader's browser would ask GitHub for it. So its settings do not name it. For the same reason, do not use Mermaid in the guide: Zensical loads it from another server. In the pages for developers, GitHub draws it.

## Publishing

`website.yml` builds both for each pull request that changes them, and only publishes on `main`. The website goes to GitHub Pages. It asks GitHub for the address, so it goes on working if that changes. At the moment, `astraljaeger.github.io/Raureif/` forwards to `raureif.astraljaeger.dev`.

The job for the wiki has the right to write to the repository, because GitHub has no smaller one for a wiki. So it runs no code from here, only takes finished files, looks whether they are really Markdown or pictures, and pushes to the wiki and nowhere else.
