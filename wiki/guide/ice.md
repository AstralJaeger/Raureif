# Ice

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.2 on Minecraft 1.21.1

With Wetter, water under the open sky freezes, also in farms and next to machines. **Still water** freezes when it is 0 °C or colder by day, from the shore inwards. **Flowing water** needs 3 days with -5 °C or colder by day. These dates are for 36 days per season, at y = 80 or below unless the table says otherwise:

| Place | Still water is frozen | Flowing water is frozen |
| --- | --- | --- |
| Plains | Winter, day 6 to day 31 | Never |
| Plains at y = 160 | Fall, day 30 to spring, day 7 | Winter, day 9 to day 31 |
| River | Fall, day 28 to spring, day 9 | Winter, day 6 to day 34 |
| Taiga | Fall, day 19 to spring, day 18 | Fall, day 31 to spring, day 9 |
| Snowy plains | Fall, day 10 to spring, day 27 | Fall, day 22 to spring, day 18 |
| Frozen peaks | All year | All year |
| Ocean | Never, except in frozen oceans | Never, except in frozen oceans |

To check a place, stand there and run `/raureif water`. Every player can use it, and it tells you what would help. With Wasser, it also shows how much [water](water.md) is left. If you use an empty bucket on frozen water, a message reminds you too.

**To keep water liquid,** put a heat source within 8 blocks, such as a lit campfire or a magma block. It needs no roof, and it also thaws ice that is already there.

- **Pumps, water wheels and other machines** are never damaged, but they get no water from ice. Heat the place where they take it. A dispenser with an empty bucket throws the bucket out.
- **A channel or a stream** freezes from its beginning, so it is enough to heat the source on open ground: all of the stream then stays liquid. In a channel with walls, the water beyond the 8 blocks can still freeze, so put more heat sources along it.
- **Fields:** crops that are planted survive, but farmland dries out when its water is frozen. Empty farmland then turns into dirt. Heat the water, build a roof above it, or till the soil again in spring.
- **Below a roof,** water never freezes. Glass is enough.
- **A heatwave** thaws nothing that would not thaw anyway. It is too short for that. `/raureif water` therefore shows the temperature without it.
- **Near light** it does not freeze either, as in vanilla.

**Still or flowing?** A source that feeds a stream counts as flowing water, so the stream does not run dry at 0 °C. Still water becomes ice. Flowing water becomes packed ice, so that nobody gets new sources out of it: broken by hand it leaves nothing, and with Silk Touch you get packed ice. In spring, the stream comes back as it was. If you break the ice at its beginning earlier, the whole stream runs again, until it freezes once more.

**In a blizzard, lakes close faster.** Still water usually freezes from the shore inwards. In a blizzard, all of it freezes at once wherever it is 0 °C or colder by day: 95% of a lake in 10 minutes. Boats then slide over it. Where nothing ever falls, such as in the void, water still freezes from the shore. Oceans stay open, and streams still need their three days.

Some water stays liquid: next to sugar cane, below lily pads and frogspawn, and around boats, swimmers and animals that have to breathe, also above divers. Bubble columns never freeze.

**Ice never harms animals.** Near ice that Wetter has made, in the same chunk or one beside it, animals and villagers neither drown nor dry out, for example a dolphin that swims on below the ice, or an axolotl that finds no water. Players and monsters drown as always. So do not swim below a closed lake. The dolphin will be fine, but you will not: by hand, it takes longer to break the ice than your air lasts. With an iron pickaxe, you get out in time.

**Your own ice is safe.** Wetter remembers which ice it has made, and only thaws that. The ice on the water of new places counts too, except near buildings such as igloos and villages. Ice that you or the world have placed only thaws where it is part of the surface of deeper water, such as a frozen lake. So roads and bridges of ice stay. Packed ice and blue ice of your own never thaw. If something stands on frozen water, such as a rail or a carpet, it stays frozen until you take that away.
