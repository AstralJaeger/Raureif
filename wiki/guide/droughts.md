# Droughts

[Wiki](../README.md) | Applies to Raureif: Wasser 0.1.0-alpha.1 on Minecraft 1.21.1

In a drought, no [limited water](water.md) comes back. What a chunk has left can still be used, and nothing dries out.

- **It starts** in summer, once it has not rained for 4 days. With Wetter, a [heatwave](heatwaves.md) starts it at once.
- **It ends** with the next rain, also if a heatwave has started it and is over by then. At the latest, it ends with the summer.
- **You see it** below the season on the screen, as long as it lasts. You can hide that line in the settings of the client.
- **Rivers, oceans and large lakes** take no notice.

**What helps:** take water from a large lake or a river, or build a pool in a chunk that nobody has used. Cauldrons below dripstone fill in a drought too. Fields need nothing: water that is there stays, and [wet farmland](heatwaves.md) is what a heatwave asks for.

A server can choose stricter droughts, in which small water does not renew at all. `/raureif water` then says so. Below y = 40, water then still renews from what its chunk has left. If the server lets the smallest pools always renew, they do so in these droughts too.

Only dimensions with seasons have droughts, so there are none in the Nether and the End.
