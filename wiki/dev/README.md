# Developer wiki

How Raureif is built, and how your mod can work with it. If you only want to play or make a pack, you are wrong here: the [website](../README.md) is for you.

**You want to change something in Raureif, and have never seen this code?** Read [Your first weekend](first-weekend.md). It follows one small feature from the idea to the pull request. Everything else can wait until you need it.

**You write another mod?** Begin with [Getting started with the API](../api/getting-started.md).

## Understand it

1. [Your first weekend](first-weekend.md): get the game to run, and see how a feature is made
2. [How the suite is built](how-it-is-built.md): many small mods, three layers, and why
3. [The life of a tick](life-of-a-tick.md): what happens when, and who has to wait for whom
4. [How the mods work together](working-together.md) without knowing each other
5. [Saved data, settings and messages](data-and-messages.md): what stays in a world for ever
6. [Changing what the game does](changing-the-game.md): events first, mixins last

## Use the API

- [Getting started with the API](../api/getting-started.md): dependencies, and what to check first
- [Climate](../api/climate.md): temperature, rain and night
- [Conditions](../api/conditions.md): states of a dimension, such as a heatwave, and how to add one
- [Weather events](../api/weather-events.md): follow or prevent them, and protect crops from hail
- [Heat and cold](../api/heat-and-cold.md): what a player feels, and how to protect somebody
- [Heaters and coolers](../api/devices.md): devices of your mod that warm or cool a place
- [Limited water](../api/limited-water.md): whether water renews, and how to protect it
- [Smoke and air](../api/air.md): how the air is, and machines and filters of your mod
- [Aging of blocks](../api/aging.md): what a block turns into, and how to protect a place
- [HUD lines](../api/hud-lines.md): a line of your mod below the season
- [The water command](../api/water-command.md): lines of your mod in `/raureif water`
- [Code for other mods](../api/other-mods.md): how a mod goes on if another one has changed

## Extend it

- [Machines of other mods](machines-of-other-mods.md): smoke and heat, without any Java
- [Writing a Brücke](writing-a-bruecke.md): a small mod that connects Raureif with another one
- [Adding a mod](adding-a-mod.md): a new part of the suite

## Work on it

- [Tests](tests.md): which kinds there are, and the traps of a shared world
- [Measuring speed](measuring-speed.md): how much of a tick the suite may take
- [Taking pictures](taking-pictures.md): how the game photographs itself
- [Texts, website and wiki](texts.md): where they come from, and what checks them
- [Checks on GitHub and releases](checks-and-releases.md): what runs when, and how a version gets out
- [The test pack](test-pack.md): the modpack for testers, and how it updates itself

[CONTRIBUTING.md](../../CONTRIBUTING.md) has the short rules for a pull request.
