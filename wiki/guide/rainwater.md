# Rainwater

[Wiki](../README.md) | Applies to Raureif: Glut 0.1.0-alpha.2 on Minecraft 1.21.1

It rains for days, and then not at all. **Raureif: Glut** saves the rain for later, and waters your field with it. It needs no energy and no pump.

| Block | What it does |
| --- | --- |
| **Rain Reservoir** | Collects rain under the open sky, 12 buckets in each block |
| **Bamboo Pipe** | Leads the water to everything that is lower |
| **Sprinkler** | Waters 9 x 9 blocks of farmland below it |

**In short:** put a reservoir on a few blocks, lead a pipe from its side over the field, and end it with a sprinkler right above the crops. Wait for rain, done.

## The reservoir

**Full squares become one:** 2 x 2 or 3 x 3 blocks, and up to seven layers of the same size. So the largest one holds 756 buckets. What does not fit stays alone, such as the third row of a 2 x 3.

- **Rain** fills one layer in 10 minutes, whatever its width. So height is for storage: all seven take 70 minutes of rain. Each block of the top only collects what really falls on it, so a roof or a tree keeps it dry. Snow counts a quarter.
- **You see the water** from above, and in a round window on each side for every layer. A comparator shows how full it is.
- **Buckets, pipes and pumps** of other mods can take water out and put some in, at every block. It only holds water.
- **If you break a block,** its water goes to the others, as far as they have room.
- **In a desert,** it never rains. There, a pump can fill it.

## Pipes

They connect by themselves, also up and down, and it does not matter which way they go in between. **Only the end counts:** it must be at least one block lower than the lowest layer of the reservoir.

- They start at a side of the lowest layer, or below it.
- **They fill what takes water,** such as a cauldron or a tank of another mod, one bucket at a time.
- All pipes that are connected carry a bucket every 2 seconds together. If you need more, use the pipes of a tech mod.
- **Through a wall or a roof:** click a pipe with a full block, such as bricks, glass or greenhouse glass. The pipe then goes through it, and the room stays closed. Greenhouse glass still counts as such. With an axe, or with empty hands while sneaking, you get the block back. Blocks that fall, shine or do something by themselves do not work.
- Drops fall from an open end as long as there is water for it.
- A network has up to 1,024 pipes.

## The sprinkler

Hang it right above the crops, in the middle of the field. It reaches 4 blocks to each side, and farmland up to 4 blocks below it.

- **The farmland stays wet,** without a hole for water in the field. This also works on terraces and below a roof.
- **Crops under the open sky grow 1.25 times as fast** with [Wetter](farming.md), as in the rain. Both together do not count twice. Below a roof they only have the wet farmland.
- **In a [heatwave](heatwaves.md),** crops on wet farmland do not suffer.
- **It is modest:** one full block of reservoir is enough for 10 days of 20 minutes.
- It rests while it rains, and redstone turns it off.
- The Nether is too hot for it.

In plains, wheat then gives about 36 harvests a year instead of 29. That is less than in a [greenhouse](heaters-and-coolers.md#greenhouses), but it costs no gold and no fuel.

## In winter

Where it is 0 °C or colder by day, a reservoir under the open sky freezes, but **only its top layer.** So one with two layers or more still gives water in winter, and a flat one does not. Nothing is lost: when it gets warmer, the ice melts.

To keep all of it liquid:

- **A coat of straw:** click it with a hay bale. One is enough for the whole reservoir, and it then stays liquid down to -12 °C. In plains, that is every winter day, even in a blizzard. Shears or an axe give you the bale back. A new layer on top gets some too, but if the reservoir gets wider, narrower or a new layer below, the bale falls off.
- **Something warm:** a campfire within 8 blocks, or any [heater](heaters-and-coolers.md) that reaches it. In snowy plains, you need that.
- **A roof** above all of it, but then it collects no rain.

A sprinkler under the open sky freezes too. Something warm or a roof helps there as well.

## How to make them

| | Recipe |
| --- | --- |
| **Rain Reservoir** | 4 planks as two walls, and below them a copper ingot between 2 more planks |
| **4 Bamboo Pipes** | 3 bamboo in a row, and a string below the middle |
| **Sprinkler** | A copper ingot above, and iron bars between 2 copper ingots below |

Contraptions of Create cannot carry a reservoir away. If you remove Glut from a world, its blocks are gone, and the water with them.
