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
