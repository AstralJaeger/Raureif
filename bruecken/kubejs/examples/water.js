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
