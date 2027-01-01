---
title: "Raureif: Public Test"
description: The modpack for everybody who wants to test Raureif. Installed once in Prism Launcher, and it updates itself.
hide:
  - navigation
  - path
---

# Raureif: Public Test

A small modpack with all Raureif mods, a few large machine mods and a wide world to freeze in. It is an alpha, so things will go wrong. That is what you are here for: **you are the test persons.** There is no control group, and winter has read no safety rules.

## Install it

1. Install [Prism Launcher](https://prismlauncher.org/download/) and sign in with the account that owns Minecraft.
2. Click **Add Instance**, then **Import**, paste this address and click **OK**:

    ```text
    https://raureif.astraljaeger.dev/rpt/Raureif%20Public%20Test.zip
    ```

3. Start it. The first time, a window loads all mods, about 100 MB. Then the game opens.

That is all. Two things that can be good to know:

- **Java:** Prism takes Java 21 by itself, also the right one for a Mac with an Apple chip. If it asks you, say yes.
- **Memory:** the pack may use 6 GB. If your computer only has 8 GB, right-click the pack, then **Edit**, **Settings**, and set the maximum to 4096 MB.

## Update it

You have nothing to do. Before each start, the pack looks for a new version and gets what has changed. Your worlds, your settings and mods that you have added yourself stay.

If this website cannot be reached, a window says so. Click **Continue without updating** to play anyway.

## Join a server

1. Close the game and start it again, so that you have the same version as the server.
2. Click **Multiplayer**, then **Add Server**, and enter the address that your host has given you.
3. Dress warmly.

**The server does not let you in?** Then one of you has an older version. Both start again, first the server and then you.

## Run a server

You need Java 21 and about 6 GB of free memory.

1. Download the [server pack](Raureif%20Public%20Test%20Server.zip) and unpack it into an empty folder.
2. Run `sh start.sh` in that folder, or open `start.bat` on Windows. It gets NeoForge and all mods.
3. The first time, Minecraft stops and writes the file `eula.txt`. Read what it links to. If you agree, write `eula=true` into it, and start again. Nobody else can do that for you.

The server updates itself each time that it starts, too. Make a copy of the folder `world` now and then.

## Report something

Strange, unfair, ugly, too cold, or just not funny? [Tell us with this form](https://github.com/AstralJaeger/Raureif/issues/new?template=public-test.yml). It asks for these:

- **The version of the pack.** You see it in the chat in light blue each time that you join a world, such as `Raureif: Public Test 1.1`.
- **What has happened,** and what you had expected.
- **Where:** alone or on a server. If it is about a place, press F3 and take a screenshot with F2.
- **The log,** if the game has crashed or something does not work. In Prism, right-click the pack and click **Folder**. There, it is `minecraft/logs/latest.log`, and after a crash also the newest file in `minecraft/crash-reports`. A log has your player name in it, and everybody can read what you send.

"I froze to death" is only a bug if you were wearing a coat.

## The world stays as it is

Terralith, Tectonic and Raureif: Weite make the land. A new version of them could put other land next to what you have already seen, with a cliff right through your farm. So these three stay as they are for as long as the test world lives, even if there are newer ones. If we ever need a new world, its versions begin with the next number, such as 2.1, and we tell you before.

## What is in it

Each mod comes from its own page when you install the pack, and nothing of it is stored here. Thank you to everybody who has made them!

| Mod | Made by |
| --- | --- |
| Raureif: [Kern](../guide/seasons.md), [Wetter](../guide/weather-events.md), [Hitze](../guide/heat-and-cold.md), [Wasser](../guide/water.md), [Dunst](../guide/smoke.md), [Zeit](../guide/aging.md), [Weite](../guide/larger-biomes.md), [Wege](../guide/ancient-roads.md), and the Brücken to [Create](../guide/with-create.md) and [KubeJS](../packs/kubejs.md) | AstralJaeger |
| **Machines** | |
| [Create](https://modrinth.com/mod/create) | simibubi and the Create team |
| [Mekanism](https://modrinth.com/mod/mekanism) and [Mekanism Generators](https://modrinth.com/mod/mekanism-generators) | Aidancbrady, Thommy101, Thiakil, pupnewfster, dizzyd |
| [Immersive Engineering](https://modrinth.com/mod/immersiveengineering) | BluSunrize and Damien A.W. Hazard |
| [Powah!](https://modrinth.com/mod/powah) | owmii, Technici4n, shartte |
| [Iron Furnaces](https://modrinth.com/mod/iron-furnaces) | Qelifern, XenoMustache |
| [Ender IO](https://modrinth.com/mod/enderio) | CrazyPants, tterrag, HenryLoenwind, MatthiasM, CyanideX, EpicSquid, Rover656, HypherionSA, liliandev, Ferri_Arnus, dphaldes |
| [Applied Energistics 2](https://modrinth.com/mod/ae2) | Team AppliedEnergistics |
| **Land** | |
| [Terralith](https://modrinth.com/mod/terralith) | Stardust Labs |
| [Tectonic](https://modrinth.com/mod/tectonic) | Apollo |
| **To find your way** | |
| [JourneyMap](https://modrinth.com/mod/journeymap) | Techbrew, Mysticdrew, gdude |
| [Just Enough Items](https://modrinth.com/mod/jei) | mezz |
| [Jade](https://modrinth.com/mod/jade) | Snownee |
| **To make it run well** | |
| [Sodium](https://modrinth.com/mod/sodium) | JellySquid, IMS212 |
| [Iris Shaders](https://modrinth.com/mod/iris) | coderbot, IMS212 |
| [Lithium](https://modrinth.com/mod/lithium) | 2No2Name, JellySquid |
| [FerriteCore](https://modrinth.com/mod/ferrite-core) | malte0811 |
| **What the others need** | |
| [KubeJS](https://modrinth.com/mod/kubejs) and [Rhino](https://modrinth.com/mod/rhino) | latvian.dev, Mozilla |
| [Lithostitched](https://modrinth.com/mod/lithostitched) | Apollo |
| [Cloth Config](https://modrinth.com/mod/cloth-config) | shedaniel |
| [GuideME](https://modrinth.com/mod/guideme) | shartte |
| [MezzConfig](https://modrinth.com/mod/mezzconfig) | mezz |

[packwiz-installer](https://github.com/packwiz/packwiz-installer) by comp500 installs and updates the pack.

The pack is not an official product of these mods. If one of them seems broken, tell us first and not its authors.
