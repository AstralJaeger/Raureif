# Contributing

This is a hobby project with one maintainer. Contributions are welcome, but there is no promised response time.

**New here?** [Your first weekend](wiki/dev/first-weekend.md) gets the game to run and follows one small feature from the idea to the pull request. The [developer wiki](wiki/dev/README.md) explains how everything is built, and why.

## Before you start

- **Something is broken, or you have an idea?** Create an [issue](https://github.com/AstralJaeger/Raureif/issues/new/choose). Report security problems [privately](SECURITY.md).
- **If we ask you something** and hear nothing for 30 days, we close the issue. Write again at any time, and it goes on.
- **A small correction,** such as a typo, a wrong number in a text or an entry for a machine, does not need an issue. Open a pull request.
- **Anything larger** needs an issue first, so that you do not spend a weekend on something that we left out on purpose.

## Build and check

You need a JDK for Java 21.

```sh
./gradlew :wetter:runClient           # start the game with Kern and Wetter
./gradlew build -PwithoutBruecken     # all mods, unit tests, and the checks of the texts
./gradlew :wetter:runGameTestServer   # tests inside the game
```

GitHub runs all others for your pull request. [Tests](wiki/dev/tests.md) explains them.

## Rules

- **Rules and numbers go into `domain`,** without Minecraft, and have a unit test. What happens in the world has a game test. See [How the suite is built](wiki/dev/how-it-is-built.md).
- **Feature mods only know Kern's API,** and never each other. See [How the mods work together](wiki/dev/working-together.md).
- **Never compile against another mod,** and never name its classes, except in a [Brücke](wiki/dev/writing-a-bruecke.md).
- **Nothing acts while `ClimateApi.get().isActive()` is false,** except in Weite and Wege.
- **Never load a chunk,** and never do everything in one tick. See [The life of a tick](wiki/dev/life-of-a-tick.md).
- **Saved data has a version number.** Worlds of players must survive every update. See [Saved data, settings and messages](wiki/dev/data-and-messages.md).
- **Data before events, and events before mixins.** All mixins are optional. See [Changing what the game does](wiki/dev/changing-the-game.md).
- **No blocks** in Kern or a feature mod, and no files, textures or code of other mods or of the game.
- **Texts in English and German,** in `en_us.json` and `de_de.json`. If you do not speak German, say so, and somebody helps.
- **Simple code.** Comments and Javadoc say why, in plain English. No code for cases that cannot happen, and none that nobody uses.
- **The [wiki](wiki/README.md) and the [changelog](CHANGELOG.md) change together with the code.** See [Texts, website and wiki](wiki/dev/texts.md).

## What you can rely on

- **API:** what is marked as `@ApiStatus.Experimental` can change in every version, and at the moment that is most of it. Everything else only goes away with a new major version, or before 1.0 with a new second number. Before that, it stays for at least one minor version as `@Deprecated`, its Javadoc names what to use instead, and the changelog says how to change your mod.
- **Worlds:** from 1.0 on, no update within a major version needs a new world.
- **Minecraft versions:** we support two at a time at most. The end of one is announced three months before, in the changelog and where you download the mods. All files stay there.
- **Brücken:** if the other mod has had no version for a new Minecraft six months after we have moved there, its Brücke ends with the old one.

## Where to read on

| You want to | Read |
| --- | --- |
| Add smoke or heat of a machine | [Machines of other mods](wiki/dev/machines-of-other-mods.md) |
| Connect Raureif with another mod | [Writing a Brücke](wiki/dev/writing-a-bruecke.md) |
| Add a mod to the suite | [Adding a mod](wiki/dev/adding-a-mod.md) |
| Find out whether something is fast enough | [Measuring speed](wiki/dev/measuring-speed.md) |
| Take pictures of the game | [Taking pictures](wiki/dev/taking-pictures.md) |
| Know what GitHub checks, and how a release is made | [Checks on GitHub and releases](wiki/dev/checks-and-releases.md) |

## Check a file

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
