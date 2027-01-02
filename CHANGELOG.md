# Changelog

Each release has a heading `## <module> <version>`, which the release workflow uses for the release notes.

## kern 0.1.0-alpha.2

- Everything that the devices of Raureif: Glut and Raureif: Strom need, and that other mods can use for theirs: a thermostat, a range of up to 16 blocks, one or two sides, and rooms.
- The heat and cold of such devices stop at walls, if there are walls and a roof on all sides. Campfires, lava and machines of other mods warm everything within 8 blocks as before.
- Devices can draw as much power as their room really needs. If they are too weak, the room does not get warm or cool enough, and crops, bees, ice, players and animals notice it. Several devices in a closed room help each other.
- Mods can ask whether something keeps the cold or the heat away from a place and how warm or cool it makes it, for the room around a device, and how much power it needs. These parts of the API are experimental.
- Mods can build a device for something that cannot be stored, such as a shaft that turns, and ask whether a device is enough for its room. These parts of the API are experimental.
- Mods can give a device a menu with one slot and the screen that goes with it. This part of the API is experimental.
- Packs can make any glass greenhouse glass with the block tag `raureif_kern:greenhouse_glass`.
- The setting `heat.ignoredMods` also counts for devices. They then use neither fuel nor energy, and say why.
- The Vibration Chamber of Applied Energistics 2 is a heat source while it burns.
- `/raureif climate` also works if another mod adds something to the temperature that is no number, and shows it.
- There is a fourth set of short settings files, for a whole year in one evening of about 4 hours.
- A mod that plans the weather can tell others what is to come, for example for a weather station. This part of the API is experimental.

## kern 0.1.0-alpha.1

- The world has a calendar with four seasons of 36 days, so a year takes 48 hours of play. Servers can choose another length with the setting `seasonLengthDays`. It pauses while no player is online.
- Every position has a temperature based on biome, date, time of day and altitude. It follows a smooth curve over the year. In plains, nights have frost from late fall to early spring, so a new world starts cold. Kern alone does not change gameplay with it.
- Operators can use `/raureif season`, `/raureif season set <season> [day]` and `/raureif climate [pos]`, which shows the temperature, the yearly average of the biome, and conditions such as rain while they are active.
- Kern can tell other mods whether a position is sheltered and whether a heat source is nearby. Glass counts as shelter. Fire, lava, magma blocks and lit campfires and furnaces count as heat sources. Kern alone does not change gameplay with it.
- Mods can ask whether a block that is not in the world, such as one in a vehicle, would give heat. They can also run code for another mod in a guard, which switches it off if that mod has changed, and note in the log that the other mod is newer than the tested version. Both parts of the API are experimental.
- Kern tells other mods the exact time of its calendar and when it has started, and the temperature by day, which leaves out the colder nights.
- Kern tells other mods the usual temperature by day and at night on another date, and whether it is night now. This part of the API is experimental.
- Clients know the temperature around the player, so mods can use it for what players see and hear. This part of the API is experimental.
- Mods can ask on a client for the part of the temperature that never changes in a place, also from the threads that draw chunks, and for what season, night and weather add to it. This part of the API is experimental.
- Kern tells other mods when rain or a thunderstorm starts and ends. Mods can add conditions of their own, such as a heatwave, together with a temperature.
- Pack makers can choose the heat sources with the block tag `raureif_kern:heat_sources`.
- Hot machines of Create, Mekanism, Immersive Engineering, Iron Furnaces and EnderIO are heat sources while they run, for example a Blaze Burner with a blaze. Pack makers can add others by their state with the data map `raureif_kern:heat_sources`, and leave out whole mods with the setting `heat.ignoredMods`.
- Pack makers can set the yearly average temperature of any biome in °C with the data map `raureif_kern:climate`. All other biomes derive it from their vanilla temperature.
- Some biomes whose vanilla temperature does not fit to their look have a better one: warm and lukewarm oceans and mangrove swamps are warmer, and the deep frozen ocean is as cold as the frozen one. With Terralith 2.5.8, this is also so for its warm river, coasts in hot regions, hot shrubland, savannas and sky islands. In its savannas, where nothing ever falls, there is no longer any everyday frost near sea level.
- Servers can turn off the cooling at high altitude with the setting `altitudeCooling`, for example in skyblock worlds.
- New worlds can start on another day than the first of spring, with the setting `startDay`. A world that already has a calendar keeps its date.
- There are short settings files for skyblock and underground packs, and for strict water and air with Wasser and Dunst, which come as a zip with each release of Kern. Copy them into `defaultconfigs`.
- The void is as warm as plains, for skyblock worlds that consist of it.
- The screen shows the season and day at the top left. To hide or move the line, open Mods in the pause menu, select Raureif: Kern and click Config.
- The game has a tab for Raureif among the advancements, with one for each season. Quest mods can use them. Packs can remove the tab with a datapack, and use the trigger `raureif_kern:season` in advancements of their own.
- A mod can mark its conditions as a danger for players, and ask how much of the temperature comes from such conditions. This part of the API is experimental.
- Mods can show a line with an icon below the season. This part of the API is experimental.
- `/raureif climate` also shows what else changes the temperature in a place, such as smoke in a frost. Mods can ask how much of the temperature comes from a single condition. This part of the API is experimental.
- Every player can use `/raureif water` to find out about the water in a place, if a mod such as Wetter or Wasser has something to say about it. Mods can add their own lines. This part of the API is experimental.
- Mods can tell others about something that is only true in some places, such as acid rain, without knowing each other. This part of the API is experimental.
- Incompatible with Serene Seasons, Homeostatic Seasons and Ecliptic Seasons. Next to one of them, all Raureif mods except Weite and Wege switch themselves off, and a warning says what to do. The game still starts and the date of the world is kept.
- Players without rights can use one Raureif command every half a second, so nobody can slow down a server with them.
- If the calendar of a world is damaged or from a newer version, the log says so and keeps the old time. The world then starts with a new date.
- `/raureif` alone lists the commands that you can use. `/raureif climate` also shows the IDs of conditions, which some settings ask for.
- Packs can give seasons to dimensions of other mods with the tag `raureif_kern:has_seasons`.
- Numbers in the answers of commands have the decimal sign of the language of each player. Mods can use this too. This part of the API is experimental.
- Kern must be installed on both the server and every client. Players without it cannot join, and players with it cannot join servers without it.

## bruecke-cold-sweat 0.1.0-alpha.1

- First version, for Cold Sweat 2.4.5 and later. It needs Kern and Cold Sweat.
- Where Raureif has seasons, Cold Sweat takes its temperature for the biome, the season, the night, the height and the weather. Shade, water, fires, clothes, caves and everything else stay with Cold Sweat.
- Cold Sweat no longer melts the ice of winter.
- Temperatures that a pack has set in Cold Sweat on purpose win.
- Servers can switch it off with the setting `cold_sweat.temperature`.
- If a newer version of Cold Sweat does not fit, it switches itself off with one line in the log, and Cold Sweat uses its own temperature.
- On a server, only the server needs it.

## bruecke-create 0.1.0-alpha.2

- **The Friction Heater and the Mechanical Cooler** run on rotation. The faster the shaft turns, the larger and colder a room can be. One SU is worth as much as with the motors of Create Crafts & Additions, and FE as much as in Raureif: Strom.
- Goggles show the temperature in the room and outside, how much heat it gives, and what is wrong: an open room, or how many RPM it needs. The value box on top sets the temperature.
- Redstone lifts the brake pads, and the machine then takes no stress.
- Both are made with andesite casing, before brass.
- **Every player needs this mod now,** and not only the server.
- It also has something to do without Hitze.
- It needs Kern 0.1.0-alpha.2.

## bruecke-create 0.1.0-alpha.1

- First version, for Create 6.0.10 and later. It needs Kern and Create, and does nothing without Hitze.
- On trains, elevators and all other contraptions, a roof above you counts as a roof, and a hot block within 8 blocks as a heat source, such as a Blaze Burner with a blaze. This is so for players and animals, sitting or standing.
- `/raureif warmth` and the icon on the screen are right in a train.
- Servers can switch it off with the setting `contraptions.shelter`.
- If a newer version of Create does not fit, it switches itself off with one line in the log, and the game goes on.
- On a server, only the server needs it.

## bruecke-kubejs 0.1.0-alpha.2

- `Raureif.hasHeatSource(level, place)` also knows devices that heat, and the new `Raureif.isCooled(level, place)` those that cool. With a distance, `hasHeatSource` only looks for blocks, as before.
- It needs Kern 0.1.0-alpha.2.

## bruecke-kubejs 0.1.0-alpha.1

- First version, for KubeJS 2101.7.2 build 368 and later for Minecraft 1.21.1. It needs Kern and KubeJS, and works with each of Wetter, Hitze, Wasser, Dunst and Zeit that is installed.
- Scripts can listen to 16 events, from a new season to a block that has turned mossy, and prevent those that the API can prevent, such as hail damage or a drought.
- Scripts can ask for the season, the temperature, weather events, what a player feels, water, air and aging, and start and stop weather events by the rules of the command.
- Mistakes in a script, such as a wrong name, are in the log of KubeJS with file and line, and never stop the game.

## dunst 0.1.0-alpha.2

- The Vibration Chamber of Applied Energistics 2 gives off smoke while it burns, as much as 4 furnaces.
- The heater and the cooler of Raureif: Glut give off a little smoke while they burn, 0.3 per minute.

## dunst 0.1.0-alpha.1

- First version. Burning fuel gives off smoke: a furnace 1 per minute, smokers and blast furnaces 2, a campfire 0.2. Each chunk has one amount. It spreads to the chunks around and clears by 1% per minute, by 8% in rain, by 4% in snow, and up to three times as fast below trees.
- From 40 on there is haze, from 120 smog, and from 360 heavy smog. You see a grey-brown horizon and less far, but always at least 64 blocks. Caves stay clear. A usual base never gets that far, a large coal plant does.
- Rain through smog is acid after a minute. Crops under the open sky then grow half as fast, and a quarter as fast in heavy smog. Any roof protects, and three chunks away from a factory there is hardly any. Players are warned at the start of the rain.
- Smoke never harms players, villagers, animals, saplings, machines or buildings.
- Smoke keeps out the late and early frosts of Wetter: haze half of the cold, smog all of it.
- Every player can use `/raureif air` to see how the air is, what burns within 16 blocks, and what helps. Operators can change the smoke with `/raureif air set` and find machines without an entry with `/raureif air sources`.
- An icon below the season shows smog and acid rain. You can hide it, make the haze weaker or turn it off, and turn off the warning.
- Machines of Create, Mekanism, Immersive Engineering, Powah, Iron Furnaces and EnderIO that burn fuel give off smoke without setup, and so do machines from other mods that are built on the furnace of the game. Electric ones do not, also not a furnace beside an External Heater. Pack makers can add others with the data map `raureif_dunst:emissions`, by the state of the block or by what a machine saves, leave out whole mods with the setting `smoke.ignoredMods`, and protect crops with the block tag `raureif_dunst:acid_resistant`.
- Servers can change all numbers, switch off smoke, acid rain or the help against frost, and choose a strict preset.
- There are advancements for acid rain and for clear air after heavy smog. Packs can use the triggers `raureif_dunst:acid_rain` and `raureif_dunst:air_cleared`.
- Next to Pollution of the Realms, that mod decides about the air, and Dunst makes no smoke.
- Dunst has an API of its own, `raureif_dunst-api`. Other mods can ask how the air is, give off smoke, hold it back with a filter, and prevent acid rain. It is experimental.
- Mods that only know Kern can ask it whether acid rain falls on a place.
- Dunst adds no blocks or items, so you can remove it from a world at any time.
- Dunst must be installed on both the server and every client. It works with Kern alone, and together with Wetter, Hitze and Wasser.

## glut 0.1.0-alpha.2

- The Rain Reservoir collects rain and snow under the open sky, 12 buckets in each block. Up to 3 wide, 3 long and 7 high become one. Buckets, pipes and pumps of other mods can fill and empty it, and a comparator shows how full it is.
- Bamboo Pipes lead the water to everything that is lower, such as sprinklers, cauldrons and tanks of other mods. They connect by themselves and need no energy. Click one with a full block, such as glass or bricks, and it goes through that block, so a wall or a greenhouse roof stays closed.
- The Sprinkler keeps 9 x 9 blocks of farmland wet without a hole for water. With Wetter 0.1.0-alpha.3, crops below it grow as in the rain, 1.25 times as fast, if they are under the open sky.
- In winter, the top layer of a reservoir freezes under the open sky, and so does a sprinkler, but nothing is lost. A hay bale makes a coat of straw for the whole reservoir, which keeps it liquid down to -12 °C. A campfire, any heater or a roof helps too.
- It has its first settings: how much water goes through pipes, and whether it freezes.

## glut 0.1.0-alpha.1

- First version, for everybody who wants to keep a house, a barn or a greenhouse warm or cool, with blocks that look as if they belonged to the game.
- The Brick Heater is two blocks high and warms a room, up to 10 blocks far. The Swamp Cooler is two blocks long, with a cold side and a hot one, and belongs into a wall.
- Both burn everything that burns in a furnace, but much more slowly: a stack of coal is enough for a season. They only burn while it is cold or hot enough outside, and redstone switches them off.
- A menu as that of a furnace: one slot for the fuel, a flame that burns down, and two buttons for the temperature from which on they run. A right click with fuel puts it in as well, and hoppers can fill them.
- Without walls and a roof all around, they burn three times as fast. A button in the menu shows the room, or where it is open.
- Below Greenhouse Glass and with a heat source, or something that cools where it is very hot, crops grow at 1.5 times the usual speed in every season. Heaters reach 16 blocks there.
- It needs Kern 0.1.0-alpha.2. Without Wetter and Hitze, nobody needs it.

## hitze 0.1.0-alpha.2

- The heaters and coolers of Raureif: Glut and of other mods help players, and animals below a roof. `/raureif warmth` says so too.
- Players and animals feel the exact temperature that an electric heater or air conditioner of Raureif: Strom reaches, also if it is not enough.
- It needs Kern 0.1.0-alpha.2.

## hitze 0.1.0-alpha.1

- First version. Players feel heat and cold: they are comfortable from 0 to 32 °C, and otherwise get chilled or overheated, from 0 to 100%.
- From 25%, frost or an orange edge appears on the screen. From 50%, cold makes you 10% slower, and heat makes you hungry 1.5 times as fast. From 75%, you mine 20% slower.
- Everyday heat and cold stop at 75% and never harm you. Beyond that, you lose half a heart every 4 seconds, by the same rules as hunger, but only in dangerous weather. With Wetter, heatwaves are dangerous. Frosts and hail never are.
- A roof helps against both, also a tree. A heat source within 8 blocks stops the cold, and water stops the heat. A water bottle takes away 25% heat. Below y = 40, caves are comfortable all year. The Nether is too hot everywhere.
- Any armour for players can have a warm or a cool lining, one per piece. Put it in at a smithing table, without a template. Four warm ones let you stand -12 °C instead of 0, four cool ones 44 °C instead of 32. The other end gets a little worse. Leather armour protects from 1 °C of cold per piece.
- So clothes replace the fire but not the house: with warm linings, a roof alone is enough in most blizzards. Outside, they give you more time, and in plains by day they are enough.
- A lining stays if you upgrade, trim, dye, enchant or repair the armour. It is lost if you combine two pieces in the crafting grid, or put in another one.
- Tooltips show how much a piece protects, and the inventory shows from which and up to which temperature you are comfortable. Each can be turned off in the settings of the client.
- Pack makers can give any armour protection of its own with the data map `raureif_hitze:protection`, choose which armour can have linings with the item tag `raureif_hitze:can_be_lined`, and add linings with a recipe of the type `raureif_hitze:lining`.
- The MekaSuit of Mekanism protects from cold and heat while it has energy: 9 °C against cold and 7 °C against heat per piece. The tooltip and `/raureif warmth` say so if it has none. Pack makers can do the same for other powered armour with `needs_energy`, and leave out whole mods with the setting `exposure.ignoredMods`.
- In the first 5 minutes in a world and after each respawn, you feel nothing. Players in Creative never do.
- Animals grow up and can breed again 1.5 times as fast below a roof, at a temperature that they like. A heat source helps in the cold. Goats, foxes and polar bears like it cold, camels, armadillos, striders and hoglins like it hot. Heat and cold never harm or slow down animals, villagers or monsters.
- Animals from other mods work without setup. Pack makers can change what an animal likes, or leave it out, with the data map `raureif_hitze:animal_comfort`. Servers can change the speed with `animals.speed` or switch it off with `animals.enabled`.
- Every player can use `/raureif warmth` to see how warm a place feels, what would help first, and whether ordinary animals are comfortable there.
- An icon below the season shows how cold or hot you are. You can hide it, and make the edge of the screen weaker or turn it off.
- Next to another mod with a body temperature, such as Cold Sweat or Tough As Nails, players do not feel the heat and cold of Hitze, and linings do nothing. Seasons, weather and comfortable animals go on. The log and `/raureif warmth` say so. With the setting `exposure.mode`, servers can choose `ON` to have both, or `OFF`.
- There are advancements for a comfortable barn, four linings and, together with Wetter, a campfire in a blizzard. Packs can use the triggers `raureif_hitze:exposure` and `raureif_hitze:animal_bred` in advancements of their own.
- Servers can switch everything for players off with `exposure.mode`, only the damage with `exposure.damage`, only the linings with `linings.enabled`, and change the speed with `exposure.rate`.
- Hitze has an API of its own, `raureif_hitze-api`. Other mods can ask how cold or hot a player is, are told when that changes, and can prevent the damage or protect a player, for example with a suit that has energy. It is experimental.
- Mods can tell Hitze about a roof or a heat source that is no block of the world, such as in a vehicle. Together with Raureif: Brücke Create, those of trains count.
- For somebody who sits, the seat itself is no roof any more.
- Hitze must be installed on both the server and every client. It works with Kern alone, and together with Wetter.

## strom 0.1.0-alpha.1

- First version, for everybody who has energy (FE) of any tech mod and a house that is too cold or too hot. Tested with the cables of Mekanism, Powah, EnderIO and Immersive Engineering.
- The Electric Heater warms a room, up to 12 blocks far, with up to 100 FE per tick. The Air Conditioner cools what is in front of it with up to 20 FE per tick, and its back gets warm. It belongs into a wall.
- They draw what the room really needs: more if it is colder outside, if the room is larger, or if it has more windows. In plains, the first generator of a tech mod is enough for a small house in winter, and a hall needs a real plant. In mild weather, they draw nothing.
- If the energy is not enough, the room really stays too cold or too hot. Several devices in one closed room help each other.
- Without walls and a roof all around, they need three times as much as with them.
- A screen with two bars shows how much they draw and how much energy is stored. It sets the temperature in the room in steps of one degree, warns if the energy is not enough, and shows the room with particles. It works with the keyboard alone, and the narrator reads it.
- Before you have cables, they charge themselves from a battery or any other item with energy. Hoppers put in full ones and take out empty ones.
- It needs Kern 0.1.0-alpha.2. Without Wetter and Hitze, nobody needs it.

## warte 0.1.0-alpha.1

- First version, with a weather station that sees late and early frosts, heatwaves, hail and blizzards coming, and also thunderstorms. Ball, cone or nothing at its mast tell you from afar how things are. A right click opens three windows to the sky, for today, tomorrow and the day after. What the station cannot see yet lies in fog.
- It gives a redstone signal some minutes before everybody is warned, until the danger is over. A bell beside it rings once, and villagers run to their houses. Thunderstorms give no signal.
- The longer it watches the open sky, the farther it sees, up to a day, and with a barometer up to three days. It never tells you the exact time.
- Villagers without a bed who hear a bell hide for ever in the game. The station lets them go on with their day after its own bell.
- A calendar shows the season and the day.
- It needs Kern 0.1.0-alpha.2, and Wetter 0.1.0-alpha.2 to have any weather to see.

## wasser 0.1.0-alpha.2

- Nothing has changed in the game. CurseForge did not take the first version, because the address of Kern's page there has changed.

## wasser 0.1.0-alpha.1

- First version. Small water only renews as long as its chunk has water left: 200 sources, of which 1 comes back per minute, and 10 per minute in rain. Then a hole stays where you take water, and fills by itself when there is some again.
- Rivers, oceans and lakes with 512 connected sources or more are endless, as in vanilla.
- No water that is there ever disappears because of Wasser. Fields, streams, cauldrons, dripstone and melting ice cost nothing.
- Deserts, savannas and badlands have less water, swamps and jungles have more. Pack makers can change that for each biome with the data map `raureif_wasser:water`.
- With Terralith 2.5.8, oases have plenty of water, snowy badlands and painted mountains get water from rain and snow, and melting snow brings some in the Siberian taiga and rocky mountains. Brushland, shrubland and the warped mesa are as dry as a savanna.
- In summer, a drought starts once it has not rained for 4 days. Nothing comes back until the next rain, or the end of the summer. With Wetter, a heatwave starts one at once. An icon below the season shows it.
- Most pumps of other mods never take water away, so they work as before. Machines that do need a river, an ocean or a large lake.
- Every player can use `/raureif water` to see how much is left and what helps. A message tells players who fill a bucket when the water runs low.
- Servers can change all numbers, switch off droughts or limited water, and choose a strict preset.
- There are advancements for a pond that has run dry and for the rain after a drought. Packs can use the triggers `raureif_wasser:water_used_up` and `raureif_wasser:rain_after_drought`.
- Next to Flowing Fluids, that mod decides about all water, and the rules of Wasser are off.
- Wasser has an API of its own, `raureif_wasser-api`. Other mods can ask whether a source would come back, protect water, and prevent a drought. It is experimental.
- Wasser adds no blocks or items, so you can remove it from a world at any time.
- Wasser must be installed on both the server and every client. It works with Kern alone, and together with Wetter and Hitze.

## weite 0.1.0-alpha.1

- New worlds have climate zones that are three times as long and wide, and mountain areas, continents and oceans that are twice as long and wide. Rivers, caves, ores and the height of mountains stay as usual. This also works with Terralith, Tectonic and other mods and datapacks that use the biome system of the game.
- Climate zones, mountain areas, and continents each have a factor from 1 to 4. You can set them in the main menu before you create a world.
- A world remembers its size. It stays the same if somebody changes the settings, copies the world or moves it to a server. Older worlds are never changed.
- Only the Overworld is larger. Packs can add other dimensions with the setting `size.dimensions`.
- If a world would begin in the sea, on a small island, in a large desert or in the snow, it begins at the nearest mild place on land instead. Packs can turn this off with `start.mild`, and exclude biomes with the biome tag `raureif_weite:no_start`.
- Searches for structures and biomes give up after 20 seconds in larger worlds, so that a map of a villager or `/locate` cannot stop a server for minutes. Searches soon after each other share this time. Players nearby see a message. Packs can change this with `search.limit` and `search.maxSeconds`.
- Operators can see the size of a world with `/raureif biomes`. If another mod prevents the larger biomes, a new world keeps the usual size for good, and the log, the command and a message for operators say so.
- Only the server needs Weite. Players can join with or without it, and it needs no other mod.
- Do not remove Weite from a world that was created with it, or new land does not fit to the old.

## wege 0.1.0-alpha.1

- New land has remains of ancient roads: broken bridges over rivers, and short pieces of path. They follow the land, leave other structures free, and never float.
- Many of them have a sign with the kind of a village, its direction and its distance. The village is really there. Players with Wege read it in their language, all others in English.
- Packs can change how many remains there are with a structure set, and what signs point to with the structure tag `raureif_wege:signposted`. Servers can turn off both.
- Land that is already there never changes. Wege adds no blocks, so you can remove it from a world at any time.
- Only the server needs Wege. Players can join with or without it, and it needs no other mod.

## wetter 0.1.0-alpha.3

- Crops under the open sky grow 1.25 times as fast below a sprinkler of Raureif: Glut, as in the rain. `/raureif growth` says so. Packs can add other things that help as much as rain with the setting `growth.likeRain`.

## wetter 0.1.0-alpha.2

- The heaters of Raureif: Glut and of other mods count as heat sources for crops, hives and ice, as far as they reach. Below a roof, coolers let crops grow where it is too hot, and bone meal works there too.
- Below greenhouse glass and with the heat or the cooling that it needs, a crop grows at least 1.5 times as fast as usual in every season. Such glass also keeps out a frost.
- When a blizzard is announced, cats look for a warm fire below a roof and curl up there until it is over. A fire behind a wall does not count, and the fire does not hurt them meanwhile. Cats that were told to sit stay where they are. Servers can switch it off with the setting `cats.seekWarmth`.
- Wetter tells Kern what weather is planned, also for the next season. The weather station of Raureif: Warte uses it. Players do not see it without a station.
- It needs Kern 0.1.0-alpha.2.

## wetter 0.1.0-alpha.1

- Crops grow more slowly than in vanilla, depending on the temperature by day. They are fastest at 10 to 14 °C, take three times as long as in vanilla at 24 °C, and do not grow at 6 °C or less or at 44 °C or more. Spring is a little better and fall a little worse.
- So plains have their harvests from spring to fall, cold biomes and mountains only in a short summer, and deserts from fall to spring. In a new world in plains, nothing grows outdoors before day 10.
- A roof such as glass or water helps crops against cold and heat. With a heat source within 8 blocks, they grow below it in any cold.
- This applies to all plants that use the usual growth event, including sugar cane, cactus, bamboo and most crops from other mods. In the Nether and the End, the temperature makes no difference.
- Saplings follow the same temperatures, but never stop. They take three times as long to become a tree at 24 °C, and about 12 times as long in cold and heat. Large trees from four saplings slow down a little less.
- Crops refuse bone meal where it is too cold or too hot for them. It is not used up, and a message tells you what the crop needs. Otherwise bone meal works as in vanilla.
- Every player can use `/raureif growth` to see how well crops grow in a place, and what would help.
- Bees rest in their hive or nest while the nights freeze, in plains from day 28 of fall to day 9 of spring. They then do not pollinate, grow crops or make honey. A hive below a roof with a heat source within 8 blocks stays active all year. Bees without a hive are not harmed.
- The season decides when it rains: often in spring, rarely in summer, long in fall, and regularly in winter. Thunderstorms come in summer and fall. This uses the weather of the game, so other mods notice it.
- Crops grow 1.25 times as fast while rain falls on them.
- There are advancements for each weather event and for a greenhouse in the cold. Packs can use the triggers `raureif_wetter:weather_event` and `raureif_wetter:crop_planted` in advancements of their own.
- `/weather` and other mods can still set the weather for a while, and sleeping ends the rain. After that, the planned weather goes on. Servers can restore the weather of the game with the setting `rain.enabled`.
- It snows where it is 0 °C or colder, and rains where it is warmer, on the server and on the screen. So plains have snow in winter and in cold nights, snowy plains have rain in summer, and the snow line on mountains moves with the season. Snow does not water farmland or speed up crops, and fills cauldrons with powder snow.
- Snow builds up to 4 layers and melts gradually above 0 °C, also in snowy biomes. In plains, the ground is white from about day 3 of winter and clear again around day 8 of spring. Snow does not replace plants, rails or redstone, and does not lie on machines or glass. Grass blocks survive below it, and mobs spawn on it.
- Snow that players place outdoors melts too, unless it is deeper than the limit or lies on a snow block.
- Still water freezes when it is 0 °C or colder by day, also in farms and next to machines, and thaws again. Flowing water freezes to packed ice after 3 days at -5 °C or colder, and comes back as it was. In plains, still water is frozen from day 6 to day 31 of winter, and streams never. Oceans stay open.
- Places that were not loaded get the snow and ice that fit the date, as if players had never left, usually before anyone sees them. This also counts for new places, for chunks far away from players, and after `/raureif season set`. Crops, animals and machines there just pause, as in vanilla.
- A heat source within 8 blocks keeps water liquid and thaws ice. Machines are never damaged. Farmland without crops dries out next to frozen water.
- Ice that players have placed stays, except for ice in the surface of deeper water.
- Every player can use `/raureif water` to see whether water freezes in a place, and what helps. A message explains why an empty bucket gets no water from ice.
- Servers can keep water liquid around machines with the setting `snow.iceDistance`. Pack makers can use the block tag `raureif_wetter:keeps_water_liquid` and the biome tag `raureif_wetter:water_stays_liquid`.
- Servers can go back to the biomes of vanilla for snow and ice with the setting `snow.enabled`, and set the depth of the snow from 1 to 7 layers with `snow.maxLayers`.
- Pack makers can choose where snow never lies with the block tag `raureif_wetter:no_snow`, and what it may replace with `raureif_wetter:snow_replaceable`.
- Weather events are planned for each season: hail, late and early frosts, heatwaves, blizzards and thunderstorms. In longer or shorter seasons there are more or fewer of them. Operators can see the next ones with `/raureif event`, and start or stop an event with `/raureif event start <event>` and `/raureif event stop`.
- Hail falls for 2 to 4 minutes, up to 6 times each in spring and summer. Every crop under the open sky loses one growth stage per storm, but never its first, and nothing is uprooted or dropped. Any roof protects, also glass. It comes with rain, falls only within 128 blocks of a player, and leaves some ice to collect.
- Late frosts in spring and early frosts in fall make it 8 °C colder for a day. Crops stand still where it then is too cold, bees fly home, and still water can freeze. Only a roof together with a heat source helps, a roof alone does not.
- Heatwaves in summer make it 12 °C warmer for 1 to 1.5 days. On wet farmland, the heat does no harm, and crops grow 1.25 times as fast. Without water they suffer, and farmland dries almost twice as fast. Snow, ice and resting bees take no notice.
- Blizzards in winter make it 10 °C colder for half a day to a day. They bring snow that builds up about twice as fast, fog, and a quiet wind. Still water also freezes away from the shore, so lakes close within minutes. Where it is too warm for snow, there is only cold rain, and in dry biomes such as deserts neither cold nor snow. A blizzard is over if players sleep or if a command clears the sky.
- Players can make the fog of a blizzard thinner or turn it off with the setting `blizzard.fog`. It never leaves less than 21 blocks, and there is none below a roof.
- With Hitze, players can lose health in a blizzard. A heat source within 8 blocks, such as a lit campfire, is always enough. A roof alone is enough by day in plains, forests and warmer places, but not in a taiga or colder.
- Animals and villagers never drown or dry out near ice that Wetter has made.
- With Hitze, players can lose health in a heatwave. A roof is enough in most places. In a desert, savanna or badlands, a roof is only enough with two cool linings. Otherwise, use water, a cellar below y = 40 or Fire Resistance.
- Neither hail nor frosts harm players. Hail, frosts, heatwaves and blizzards never harm animals, villagers or buildings.
- Pack makers can protect crops from hail with the block tag `raureif_wetter:hail_proof`, and add others with `raureif_wetter:crops`. Crops from other mods work without setup if they extend the vanilla class.
- Wetter has an API of its own, `raureif_wetter-api`. Other mods can see the current and the next weather event, are told when one is announced, starts and ends, and can prevent an event or protect a crop from hail. They can also start and stop events by the rules of the commands, with the usual warning first if they want. It is experimental.
- Players are warned at least 2 minutes before an event, with an icon and the time left, a sound with a subtitle, and another colour of the sky. For a heatwave and a blizzard, a text says what helps. Each part can be turned off in the settings of the client.
- Operators can try out the warning of any event with `/raureif event preview <event>`. Only they notice it.
- Resource packs can replace the icons and sounds of the warnings.
- Wetter must be installed on both the server and every client. Players without it cannot join, and players with it cannot join servers without it.
- Servers can limit each event for a season of 36 days or switch it off, and set the warning time, in the `events` section of the settings.
- Pack makers can choose which hives rest with the block tag `raureif_wetter:resting_hives`. Servers can turn the rest off with the setting `bees.restInWinter`.
- Pack makers can set the temperatures and the speed of each crop and sapling, or let it grow as in vanilla, with the data map `raureif_wetter:crop_growth`. They can choose which crops refuse bone meal with the block tag `raureif_wetter:crops`.
- Leaves show hoarfrost where it is below 0 °C, also those of other mods. It is only on the screen, and players can turn it off.
- Servers can change the slowdown with the setting `growth.slowdown`, or restore vanilla growth and bone meal by turning off `growth.enabled`.
- Needs Raureif: Kern.

## zeit 0.1.0-alpha.2

- Stones also age close to the heaters and coolers of Raureif: Glut. Packs can name other machines that keep nothing new, with the block tag `raureif_zeit:harmless_machines`.

## zeit 0.1.0-alpha.1

- First version. Outside, some stones slowly turn mossy where it is damp, or crack in frost and great heat: cobblestone and stone bricks with their stairs, slabs and walls, and the bricks of deepslate, the Nether and blackstone. It uses only blocks of the game.
- Only about 7% of a high wall of stone bricks ages, and more of a low one, most of it at the foot, near plants and water. It takes about a year in plains, less in a jungle, and it ends: a place that is not chosen never ages. Indoors, below a roof, below y = 40, in the Nether and in the End, nothing changes. Time only counts while a player is near.
- An axe makes aged blocks new, as with copper. Mossy blocks that somebody has placed on purpose usually need sneaking. A mossy block also becomes a new one in the crafting grid, and a cracked one together with a clay ball.
- Honeycomb protects everything within 8 blocks. Only a player can end that, with an axe or by breaking the block.
- Every player can use `/raureif aging preview` to see on the first day which blocks will age, and `/raureif aging` to find out why a block does or does not. Operators can let everything age at once with `/raureif aging finish`, and undo it with `/raureif aging restore`.
- Blocks with a content never change, nothing ages within 8 blocks of machines of other mods, and no block around a changed one is updated.
- With Dunst, moss does not grow in acid rain, and bricks crack faster.
- Pack makers can add blocks with the data map `raureif_zeit:aging`. Entries that would change more than the look are rejected. The block tags `raureif_zeit:damp` and `raureif_zeit:keeps_new` decide what stands beside them.
- There are advancements for the first block that ages and for the first honeycomb. Packs can use the triggers `raureif_zeit:block_aged` and `raureif_zeit:protected`.
- Zeit has an API of its own, `raureif_zeit-api`. Other mods can ask what a block turns into, protect places, and prevent a change. It is experimental.
- Next to Immersive Weathering, that mod decides how blocks age, and Zeit does nothing.
- Zeit adds no blocks or items, so you can remove it from a world at any time. It must be installed on both the server and every client, and works with Kern alone.

## bom 0.1.0-alpha.2

- Glut, Strom and Warte are new in it. Kern, Wetter, Hitze, Wasser, Dunst and Zeit have their version 0.1.0-alpha.2.

## bom 0.1.0-alpha.1

- First version, with all mods except the Brücken, and their APIs.
