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
