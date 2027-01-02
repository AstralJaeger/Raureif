# Scripts with KubeJS

[Wiki](../README.md) | Applies to Raureif: Brücke KubeJS 0.1.0-alpha.2 on Minecraft 1.21.1

With **Raureif: Brücke KubeJS**, scripts of [KubeJS](https://kubejs.com) hear of seasons, weather, water, air and aging blocks, and can ask for them. Brücke is German for bridge. It needs Kern and KubeJS 2101.7.2 build 368 or later for Minecraft 1.21.1. All other Raureif mods are optional. On a server, only the server needs the Brücke.

Scripts belong into `kubejs/server_scripts`, for example `kubejs/server_scripts/raureif.js`. `/reload` loads them again. This one tells everybody that winter has begun:

```js
RaureifEvents.seasonChanged('winter', event => {
  event.server.tell('Winter is here')
})
```

## What works without the Brücke

You do not need it to change values. [Data maps and tags](../README.md#reference-for-pack-makers) of Raureif can be files in `kubejs/data`, [settings](settings.md) are files too, and a script can run all [commands](commands.md) with `event.server.runCommandSilent('...')`. KubeJS can also listen to the events of Raureif's API as native events, but it does not catch errors in those: a mistake can then stop the server.

## Events

Listen with `RaureifEvents.<event>(event => { ... })`. Where the table has names, you can put one or a list in front, such as `RaureifEvents.weatherStarted(['hail', 'blizzard'], event => { ... })`. Then you only hear of those.

| Event | When | What it carries | `event.cancel()` | Mod |
| --- | --- | --- | --- | --- |
| `seasonChanged` | A new season begins, also by a command. Names: seasons | `season`, `date`, `previousDate` | No | Kern |
| `dayChanged` | A new day begins, also together with a season | `season`, `date`, `previousDate` | No | Kern |
| `weatherAnnounced` | Players are about to be warned, or it is about to start without a warning. Names: weather events | `type`, `startsIn`, `endsIn` | It never happens | Wetter |
| `weatherStarted` | It starts. Names: weather events | `type`, `startsIn`, `endsIn` | No | Wetter |
| `weatherEnded` | It is over or was called off. Names: weather events | `type`, `hasStarted()`, `endsIn`: what was left of it | No | Wetter |
| `hailDamagesCrop` | Hail is about to harm a crop | `block`, `pos`, `before`, `after` | The crop stays as it is | Wetter |
| `exposureStageChanged` | A player feels heat or cold more or less than before. Names: stages | `player`, `stage`, `previous`, `worse`, `hot` | No | Hitze |
| `exposureDamage` | Heat or cold is about to hurt a player | `player`, `hot` | No damage this time | Hitze |
| `comfortRange` | Once per second for each player in survival and adventure mode, and each time somebody asks for the range, such as with `Raureif.comfortRange` or `/raureif warmth` | `player`, `addColdProtection(degrees)`, `addHeatProtection(degrees)` | No | Hitze |
| `droughtStarting` | A drought is about to start | | No drought this time | Wasser |
| `droughtEnded` | A drought is over | `byRain` | No | Wasser |
| `waterSourceFormed` | A source of water has formed. This can be often | `block`, `pos`, `free`: it has cost nothing of the reserve | No | Wasser |
| `airQualityChanged` | The air of a chunk gets better or worse. Names: air | `chunk`, `quality`, `previous` | No | Dunst |
| `acidRainStarting` | Acid rain is about to start in a chunk | `chunk` | No acid rain this time | Dunst |
| `blockAging` | A block is about to turn mossy or crack | `block`, `pos`, `before`, `after` | The block stays as it is for now | Zeit |
| `blockAged` | A block has turned mossy or cracked | `block`, `pos`, `before`, `after` | No | Zeit |

- **All of them** also have `level` and `server`. For seasons and days, `level` is the Overworld.
- **Names** are always small texts, so `==` and `===` both work:
    - Seasons: `spring`, `summer`, `fall`, `winter`
    - Weather events: `late_frost`, `early_frost`, `heatwave`, `blizzard`, `hail`, `thunderstorm`
    - Stages: `comfortable`, `noticeable`, `strong`, `severe`, `harmful`
    - Air: `clear`, `haze`, `smog`, `heavy_smog`
- **`cancel()` ends your function at once,** and other scripts do not hear of the event any more. So do everything else before it.
- **`before` and `after`** are block states. `before.block.id` is the name of the block.
- **`startsIn` and `endsIn`** are ticks. A minute has 1,200, and a day in the game 24,000.
- An event without a listener costs nothing worth mentioning.

## Queries

They are in the object `Raureif`. `level` is a dimension, such as `event.level`. `place` is a block, a player or another creature, a position, or a list such as `[10, 64, -20]`. It must be in a loaded chunk.

| Query | What you get | Mod |
| --- | --- | --- |
| `Raureif.season(level)` | `season`, `day` of the season, `length` of a season in days, `dayOfYear` and `year`. Null while Raureif is [switched off](../guide/other-season-mods.md) | Kern |
| `Raureif.temperature(level, place)` | Degrees Celsius right now | Kern |
| `Raureif.isSheltered(level, place)` | Whether there is a roof above | Kern |
| `Raureif.hasHeatSource(level, place)` | Whether something [hot](heat-sources.md) within 8 blocks or a [device](../api/devices.md) that heats keeps the place warm. With a third value, whether a hot block is within that distance, up to 16. Devices do not count then | Kern |
| `Raureif.isCooled(level, place)` | Whether a [device](../api/devices.md) that cools keeps the heat away from the place | Kern |
| `Raureif.weather(level)` | The event that is announced or running: `type`, `running`, `startsIn`, `endsIn`. Null if there is none | Wetter |
| `Raureif.nextWeather(level)` | The next planned event of this season, or null. Players of Raureif have to earn a forecast, so please do not give it away | Wetter |
| `Raureif.startWeather(level, type)` | Starts an event at once, and gives back whether it worked. With `true` as a third value, players are warned first | Wetter |
| `Raureif.stopWeather(level)` | Ends the event or calls off its warning. False if there is none | Wetter |
| `Raureif.exposure(player)` | What a player feels, from -100 for cold to 100 for heat | Hitze |
| `Raureif.comfortRange(player)` | `coldest` and `hottest` temperature that a player can stand, in °C | Hitze |
| `Raureif.isDrought(level)` | Whether there is a drought | Wasser |
| `Raureif.waterReserve(level, place)` | `left` and `most` sources that the chunk can renew. Null if water has no limits | Wasser |
| `Raureif.airQuality(level, place)` | How the air is in the chunk | Dunst |
| `Raureif.nextAging(level, place)` | The block state that the block turns into some day, or null if it stays as it is | Zeit |

**`startWeather` follows the same rules as [`/raureif event start`](commands.md).** So it can be refused, for example if the settings do not allow the event. Then it gives back `false`, and `logs/kubejs/server.log` says why. While your script is just being told of a weather event, it can be refused as `busy`, and also after 8 starts in one tick. Otherwise two scripts could go on for ever.

**Thunderstorms and blizzards need the sky.** After `startWeather` without a warning, `Raureif.weather` only shows them from the next tick on. If `/weather clear` or `doWeatherCycle` keeps a thunderstorm away, `startWeather` still gives back `true`, but nothing can be seen of it.

## Examples

You can copy each of them. Raureif's own tests run these files.

### Seasons and temperature

File: [`seasons.js`](https://github.com/AstralJaeger/Raureif/blob/main/bruecken/kubejs/examples/seasons.js)

```js
// Tells everybody that winter has begun.
RaureifEvents.seasonChanged('winter', event => {
  event.server.tell(`Winter is here, after ${event.previousDate.length} days of ${event.previousDate.season}.`)
})

// Greets everybody on the first day of each year.
RaureifEvents.dayChanged(event => {
  if (event.date.dayOfYear == 1) {
    event.server.tell(`Welcome to year ${event.date.year}!`)
  }
})

// A clock shows the date.
ItemEvents.rightClicked('minecraft:clock', event => {
  const date = Raureif.season(event.level)
  event.player.tell(`Day ${date.day} of ${date.length} in ${date.season}`)
})

// A compass works as a thermometer.
ItemEvents.rightClicked('minecraft:compass', event => {
  const degrees = Raureif.temperature(event.level, event.player)
  event.player.tell(`It is ${Math.round(degrees)} °C here`)
})

// A flower pot tells whether plants have a roof and heat here, as they need in winter, or a cooler for the summer in a desert.
ItemEvents.rightClicked('minecraft:flower_pot', event => {
  const roof = Raureif.isSheltered(event.level, event.player)
  const heat = Raureif.hasHeatSource(event.level, event.player)
  const cooler = Raureif.isCooled(event.level, event.player)
  event.player.tell(`Roof: ${roof ? 'yes' : 'no'}, heat: ${heat ? 'yes' : 'no'}, cooler: ${cooler ? 'yes' : 'no'}`)
})
```

### Weather

File: [`weather.js`](https://github.com/AstralJaeger/Raureif/blob/main/bruecken/kubejs/examples/weather.js)

```js
// No blizzards in the first year.
RaureifEvents.weatherAnnounced('blizzard', event => {
  if (Raureif.season(event.level).year == 1) {
    event.cancel()
  }
})

// Tells everybody how long hail and thunderstorms take.
RaureifEvents.weatherStarted(['hail', 'thunderstorm'], event => {
  event.server.tell(`${event.type} for ${Math.round(event.endsIn / 1200)} minutes`)
})

// Only if there really was a heatwave, and not only a warning.
RaureifEvents.weatherEnded('heatwave', event => {
  if (event.hasStarted()) {
    event.server.tell('The heat is over')
  }
})

// Beetroots are safe from hail.
RaureifEvents.hailDamagesCrop(event => {
  if (event.block.id == 'minecraft:beetroots') {
    event.cancel()
  }
})

// A goat horn calls a thunderstorm, and players are warned first.
ItemEvents.rightClicked('minecraft:goat_horn', event => {
  if (!Raureif.startWeather(event.level, 'thunderstorm', true)) {
    event.player.tell('The sky does not answer')
  }
})

// A heart of the sea ends the weather event.
ItemEvents.rightClicked('minecraft:heart_of_the_sea', event => {
  if (Raureif.stopWeather(event.level)) {
    event.player.tell('The sky is calm again')
  }
})

// A spyglass shows the weather event that players are warned of.
ItemEvents.rightClicked('minecraft:spyglass', event => {
  const weather = Raureif.weather(event.level)
  event.player.tell(weather ? `${weather.type}, ${weather.running ? 'now' : 'soon'}` : 'Nothing in sight')
})

// A forecast for the next day. It is rare on purpose, because players should have to earn it.
ItemEvents.rightClicked('minecraft:echo_shard', event => {
  const next = Raureif.nextWeather(event.level)
  event.player.tell(next && next.startsIn < 24000 ? `${next.type} is coming` : 'A quiet day')
})
```

### Heat and cold

File: [`heat-and-cold.js`](https://github.com/AstralJaeger/Raureif/blob/main/bruecken/kubejs/examples/heat-and-cold.js)

```js
// A warning before heat or cold gets dangerous.
RaureifEvents.exposureStageChanged(['strong', 'severe'], event => {
  if (event.worse) {
    event.player.tell(event.hot ? 'Find some shade!' : 'Find some warmth!')
  }
})

// Players with the tag "guest" are never hurt by heat or cold: /tag <player> add guest
RaureifEvents.exposureDamage(event => {
  if (event.player.tags.contains('guest')) {
    event.cancel()
  }
})

// A torch in the hand warms a little. This runs once per second for each player in survival.
RaureifEvents.comfortRange(event => {
  if (event.player.mainHandItem.id == 'minecraft:torch') {
    event.addColdProtection(4)
  }
})

// A blaze powder tells how you feel, and what you can stand.
ItemEvents.rightClicked('minecraft:blaze_powder', event => {
  const range = Raureif.comfortRange(event.player)
  event.player.tell(`${Math.round(Raureif.exposure(event.player))}%, fine from ${range.coldest} to ${range.hottest} °C`)
})
```

### Water

File: [`water.js`](https://github.com/AstralJaeger/Raureif/blob/main/bruecken/kubejs/examples/water.js)

```js
// No droughts in the first year.
RaureifEvents.droughtStarting(event => {
  if (Raureif.season(event.level).year == 1) {
    event.cancel()
  }
})

// Tells everybody when a drought is over.
RaureifEvents.droughtEnded(event => {
  event.server.tell(event.byRain ? 'Rain at last!' : 'The drought is over')
})

// Mud below a new source turns into clay.
RaureifEvents.waterSourceFormed(event => {
  if (event.block.down.id == 'minecraft:mud') {
    event.block.down.set('minecraft:clay')
  }
})

// A nautilus shell shows how much water the chunk has left. Without limits, there is nothing to show.
ItemEvents.rightClicked('minecraft:nautilus_shell', event => {
  const water = Raureif.waterReserve(event.level, event.player)
  const drought = Raureif.isDrought(event.level) ? ', drought' : ''
  event.player.tell(water ? `${Math.floor(water.left)} of ${water.most} sources${drought}` : 'Water is endless')
})
```

### Air

File: [`air.js`](https://github.com/AstralJaeger/Raureif/blob/main/bruecken/kubejs/examples/air.js)

```js
// Tells everybody where the air gets really bad.
RaureifEvents.airQualityChanged('heavy_smog', event => {
  event.server.tell(`Heavy smog near x = ${event.chunk.x * 16}, z = ${event.chunk.z * 16}`)
})

// No acid rain in the first year.
RaureifEvents.acidRainStarting(event => {
  if (Raureif.season(event.level).year == 1) {
    event.cancel()
  }
})

// A phantom membrane shows how the air is.
ItemEvents.rightClicked('minecraft:phantom_membrane', event => {
  event.player.tell(`Air: ${Raureif.airQuality(event.level, event.player)}`)
})
```

### Aging blocks

File: [`aging.js`](https://github.com/AstralJaeger/Raureif/blob/main/bruecken/kubejs/examples/aging.js)

```js
// Nothing ages below y = 0.
RaureifEvents.blockAging(event => {
  if (event.pos.y < 0) {
    event.cancel()
  }
})

// Counts the blocks that have aged. The number is saved with the world.
RaureifEvents.blockAged(event => {
  const data = event.server.persistentData
  data.putInt('agedBlocks', data.getInt('agedBlocks') + 1)
})

// A brush shows what the block below you turns into some day.
ItemEvents.rightClicked('minecraft:brush', event => {
  const next = Raureif.nextAging(event.level, event.player.blockPosition().below())
  event.player.tell(next ? `This turns into ${next.block.id}` : 'This stays as it is')
})
```

## If something is wrong

- **Mistakes never stop the game.** The function ends, the log gets a line such as `raureif.js#12: Expected the name of a season, one of [spring, summer, fall, winter], but got 'wintr'`, and everything else goes on as if there were no script. The log is `logs/kubejs/server.log`, and operators can see the errors with `/kubejs errors server`.
- **Only a loop that never ends can stop a server,** such as `while (true) { }`. KubeJS has no limit for that. A slow script makes the whole server slow, so do little in `comfortRange` and `waterSourceFormed`.
- **If your script causes the event that it listens to,** it is told at most 8 times at once, and the log says so. But if it starts hail each time that hail starts, that goes on tick by tick, and only you can end it. A command that causes the event again, such as `raureif season set` in `seasonChanged`, can be repeated up to `maxCommandChainLength` times, which freezes the server for a while.
- **All your scripts share the names at their top.** If two files begin with `const weather = ...`, the second one does not load. Names inside of a function are safe.
- **If a Raureif mod is missing,** its events never come, and its queries end with an error that names the mod.
- **Both only work in server scripts.** In other ones, there is no `Raureif`, and `RaureifEvents` only gives an error. After `/reload`, after a restart and in another world, your scripts are loaded again, and each listener is there once.
- **If an update of KubeJS does not fit,** the part of the Brücke that needs the change switches itself off with a line in the log, and the game goes on.
