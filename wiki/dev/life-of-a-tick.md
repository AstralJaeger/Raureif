# The life of a tick

[Developer wiki](README.md)

The game does everything 20 times per second. This is what Raureif adds to one tick, and in which order.

```mermaid
sequenceDiagram
    participant G as The game
    participant H as Hitze
    participant W as Wetter
    participant K as Kern
    participant O as Wasser, Dunst
    participant Z as Zeit
    G->>W: a random column near a player has its turn
    Note right of W: snow and ice, one column at a time
    G->>W: the end of each dimension's tick
    Note right of W: chunks that were alone for long
    G->>H: each player, in the player's own tick
    Note right of H: heat and cold, once per second
    G->>K: the end of the server's tick
    K->>K: 1. calendar
    K->>K: 2. ask all conditions
    K->>K: 3. tell clients the temperature
    K-->>W: then, with low priority
    Note right of W: plan of the weather, sky, hail
    K-->>O: then, with low priority
    Note right of O: drought, smoke of some chunks
    G->>Z: also at the end of the server's tick
    Note right of Z: a few chunks near players
```

## Why Kern comes first

Kern listens to `ServerTickEvent.Post` with normal priority. Whoever needs the new date or the conditions of this tick listens with `EventPriority.LOW`, and is then always later. NeoForge does not promise any order among listeners with the same priority. So if your code needs the calendar, write `LOW`, and if it does not, leave it out and do not rely on anything. Zeit does not, because nobody can see whether a wall ages one tick later.

Inside Kern, the order is the calendar, then the conditions, then the clients. A condition can depend on the date, and the temperature on both.

**So a condition is always one tick behind what has caused it.** When Wetter starts a blizzard, Kern hears of it in the next tick. Nobody notices 50 milliseconds, but a test that looks at once does.

## Nobody gets everything in one tick

The goal is at most 0.5 ms per tick for the whole suite, with ten players and hundreds of chunks each. So almost nothing looks at all chunks. There are four ways to share the work out:

| Way | Used by | Good for |
| --- | --- | --- |
| **Use the turns of the game.** It picks random columns near players for rain and snow anyway. | `GroundTurn` of Wetter | What the game does there itself |
| **Chunks near players take turns.** Found from the players, not by searching all chunks. | `NearbyChunks` of Zeit | What only matters if somebody can see it |
| **All loaded chunks take turns,** spread over a minute by their position. | `LoadedChunks` of Dunst | What goes on without players, such as smoke |
| **Once per second,** each player in another tick. | `Exposures` of Hitze | What belongs to a player |

Dunst's way looks like this. A chunk always has its turn in the same tick of each minute, which follows from its position:

```java
static int turnOf(ChunkPos chunk) {
    return (int) Math.floorMod(HashCommon.mix(chunk.toLong()), (long) TICKS_PER_ROUND);
}
```

Without `mix`, neighbours would have their turns one after the other, and a factory across four chunks would be felt as a small hiccup each minute.

*Why not simply "every 20 ticks, do everything"?* It is the easiest version, and the average looks fine. But one tick of 20 has all the work, and that one is what players feel. Look at the slowest 1% and not only at the average, see [Measuring speed](measuring-speed.md).

## What happens while you are away

Chunks that nobody is near get no turns. If you come back in summer, the snow of winter must be gone **before you see it**. So `CatchUp` of Wetter calculates what snow and ice would be by now, from a log of the real weather, and holds the chunk back for up to 2 seconds until it is done. Chunks near players come first.

It calculates, and does not replay. One winter has more than 860,000 ticks. `SameResultGameTests` compares both ways, so that a field that was alone looks like one that was not.

Zeit does the opposite and lets nothing age while nobody is there. Both are decisions about what feels right: snow in July is a bug, but a wall that waits for you is not.

## Three rules for code in a tick

1. **Never load a chunk.** `level.getBlockState(pos)` does that without a word if the chunk is missing, and a player at the edge of the world then drags land behind them. Use `getChunkSource().getChunkNow(x, z)`, and decide what null means. Zeit, for example, treats an unknown neighbour as protected.
2. **Cheap questions first.** A setting, then the date, then a roof, then a fire. Looking for a heat source is by far the most expensive one, because it has to look at blocks.
3. **A paused game stands still.** Ask `server.tickRateManager().runsNormally()`, because of `/tick freeze`. If the server is empty, the calendar stops too, unless a setting says otherwise.
