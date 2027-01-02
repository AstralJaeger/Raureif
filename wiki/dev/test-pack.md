# The test pack

[Developer wiki](README.md)

"Raureif: Public Test" is a small modpack for people who want to test. They install it once in Prism Launcher from [its page](https://raureif.astraljaeger.dev/rpt/), and from then on it updates itself. All of it is made from the folder `rpt`, and **a change on `main` reaches every player at the next start.**

| File in `rpt` | What it is |
| --- | --- |
| `mods.txt` | The mods of others, as links with hashes |
| `raureif.txt` | Our own mods, only as they were released |
| `version.txt` | The version that players see in the chat |
| `pack/` | What gets into the folder of the game: a welcome with the version |
| `prism/`, `server/` | What is in the two zips that people download once |

`website/start/rpt/index.md` is the page. For a [whole year in one evening](https://raureif.astraljaeger.dev/rpt/#a-whole-year-in-one-evening), there are two more zips, made from `presets/evening`. `Raureif One Evening.zip` is the same pack for Prism, with these settings in `defaultconfigs`. So each new world there has the short year, and it updates itself from the same address. `Raureif Short Year.zip` has only the settings, for a server or a single world. They are not in the pack itself, because every world would have them then.

## How an update gets to a player

`./gradlew rpt` writes `build/rpt/site`: `pack.toml`, a list with the hash of each file, and for each mod a small file with its address and hash. They go online with the website. Before each start, Prism runs [packwiz-installer](https://github.com/packwiz/packwiz-installer), which compares them with what is there, and gets the rest from Modrinth and from our releases.

- **No file of another mod is in the repository, on the website or in a release,** because some of their licences do not allow it.
- **The format is that of packwiz, but Gradle writes it.** So the pack has the same files as our tests, and the build fails if they differ.
- **The updater is one fixed version with a hash.** Normally, a second program replaces it from GitHub before each start, without looking at what it gets. We start it directly instead.
- **The address of `pack.toml` is in the launcher of every player.** It must never change.
- GitHub may keep old files for up to ten minutes. Who starts the game just then can see that a hash is wrong. They can play without the update, or try again later.

- **The pack cannot choose Java 21 itself.** Prism looks for a fitting Java only if "Auto-detect Java version" is on in its own settings, and that is off for everybody who once chose a Java there. An instance can only name a fixed path, which is another one on every computer. `AutomaticJava` in `instance.cfg` only notes that Prism has chosen the path. So the page explains it.

*Why not the format of Modrinth or CurseForge:* Prism can only update such a pack by hand.

## Change something

1. Change `mods.txt`, or run `rpt/take-releases.sh` after a release of ours. It takes the newest release of each mod, checks where it comes from, and writes its hash. It never takes a file from your computer. Until all mods are released, the pack cannot be published.
2. Raise the second number in `version.txt`.
3. Run `./gradlew :packtest:runPack`. It installs the pack for a player and for a server, with the real updater and the real downloads, and then starts a server with it. For a mod that has no release yet, it takes the one of this build. It does not start the game for players, so do that once yourself.

`rpt/compare-with-published.sh` compares the result with what players have at the moment. It fails if something is different but the version is not. All of this is a part of `All checks`.

**Terralith, Tectonic, Lithostitched and Weite stay as they are while the test world lives.** They make the land, and a new version can put other land next to what is already there. The same script stops such a change. Only a new world may have them, and then the first number in `version.txt` goes up: 2.1 after 1.7. `take-releases.sh` only takes a new Weite if you write `missing` behind it first.

**A new NeoForge** needs its new version and hash in `mods.txt`, too. Prism asks players whether they want it.

## Data for what our mods do not know yet

If a machine in the pack has no smoke or heat yet, a folder `pack/kubejs/data` can add it until the next release of Dunst or Kern. It works like a datapack, and KubeJS loads it for every world, old or new, so nobody has to copy anything. Delete it when `raureif.txt` has a version that knows the machine. At the moment, there is none.

## The server

The server pack has a script that first updates the pack, then installs NeoForge if it is not there, and starts it. The pack brings the installer of NeoForge as one more file with a hash, only for servers. The script says nothing about the EULA of Minecraft: the server stops, and only the person who runs it can agree.
