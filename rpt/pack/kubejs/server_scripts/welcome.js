// Who reports something needs the version of the pack, so everybody sees it when they join.
PlayerEvents.loggedIn(event => {
  event.player.tell(
    Text.translatableWithFallback('rpt.welcome', 'Raureif: Public Test %s. Something is odd? Click here.', '@version@')
      .aqua()
      .clickOpenUrl('@address@#report-something')
  )
})
