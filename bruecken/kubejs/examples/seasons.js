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
