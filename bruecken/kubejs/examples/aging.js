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
