# Security

Please report security problems [privately on GitHub](https://github.com/AstralJaeger/Raureif/security/advisories/new), not in a public issue. This is a hobby project, so there is no promised response time.

It helps to know the mod and its version, what somebody needs for it (such as a changed client, a place on the server, or a file), and what happens then. A crash report or the steps are enough. You do not need a finished attack.

## Which versions get fixes

Only the newest release of each mod, for the newest Minecraft version that we support. Older ones, also older alphas, get none, so please update.

## What we see as a problem

- A player without rights can crash or freeze a server, load chunks far away, or damage a world.
- A server or a file, such as a world, a datapack or a settings file, can run code on a computer, or read or write files outside of the game folder.
- A server can crash the game of its players.
- A release has something in it that is not from this repository.

## What we do not see as a problem

- **What operators, owners of a server, and mods or scripts that they have installed can do.** They can already do everything.
- **Cheats:** somebody finds out the seed, the next weather or the temperature, or removes haze and fog from the own screen.
- **A large farm or factory makes a server slower,** as in the game without mods. If a small one does, please report it.
- **Problems in Minecraft, NeoForge or other mods,** also in the libraries that come with them. Please report them there. If Raureif makes one of them worse, tell us.
- **A damaged file loses what was in it.** If a whole world does not open any more because of Raureif, that is a normal [bug](https://github.com/AstralJaeger/Raureif/issues/new/choose).

To find out whether a file really comes from us, see [how to check a file](CONTRIBUTING.md#check-a-file).
