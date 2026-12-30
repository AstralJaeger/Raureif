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
