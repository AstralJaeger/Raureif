# How the mods work together

[Developer wiki](README.md)

Smoke keeps the frost away. Acid rain eats old walls. In a blizzard, players freeze. Each of these sentences is about two mods, and none of these mods knows the other one. This page is about how that works, and how your feature can do the same.

## The idea

Kern is the place where mods leave notes for each other. A note has an ID, such as `raureif_wetter:blizzard`. Who writes it does not know who reads it. Who reads it does not know whether anybody writes it, and if nobody does, the answer is "no" or "nothing".

```mermaid
flowchart LR
    Wetter -- "condition<br/>raureif_wetter:late_frost, -8 °C" --> Kern
    Dunst -- "modifier<br/>smoke takes the cold away" --> Kern
    Dunst -- "place condition<br/>raureif_dunst:acid_rain" --> Kern
    Kern -- "how cold is it, and is it dangerous?" --> Hitze
    Kern -- "is rain acid here?" --> Zeit
    Kern -- "how warm is it?" --> Plants["Crops, snow and ice of Wetter"]
```

| Note | It says | Example |
| --- | --- | --- |
| **Condition** | Something is going on in this whole dimension, and may add degrees | Heatwave, blizzard, frosts, also rain and thunder of the game |
| **Place condition** | Something is so at this position. Only asked when somebody wants to know. | Acid rain |
| **Modifier** | So many degrees more or less at this position | Smoke during a frost |
| **HUD line, water report** | A line of text for the screen or a command | "Smog", "This pond is empty" |

[Conditions](../api/conditions.md) shows how to write one. It is the same API that other mods get. We have no back door.

## Three examples

**A blizzard is dangerous.** Wetter registers the condition with -10 °C and says that it `isDangerous()`. Hitze asks Kern for the temperature, and for the part of it that is dangerous. It never heard the word blizzard. If another mod adds a sandstorm of +15 °C that is dangerous, players suffer in it from the first day, without one line in Hitze.

**Smoke keeps out a frost.** Dunst registers a modifier. It looks whether a frost is active, and takes away a part of its cold, but never more. Crops, hives, ice, animals and players all ask Kern for the temperature, so all of them feel it. Which conditions are frosts is a **list of IDs in the settings** of Dunst:

```java
for (ResourceLocation frost : frosts()) {
    if (conditions.contains(frost)) {
        cold += ClimateApi.get().conditionOffset(level, pos, frost);
    }
}
```

**Acid rain eats walls.** The setting `acidRain` of Zeit has the default `raureif_dunst:acid_rain`. Zeit asks Kern whether that is active at a wall. Without Dunst, nobody has registered it, and the answer is always no.

## Rules

1. **An ID in a setting, never a class in the code.** A pack can then add a condition of another mod to the list, and you have one feature more without work.
2. **Nothing happens if the other mod is missing.** No warning either. That is a normal way to play.
3. **The writer owns the number.** Wetter says how cold its frost is. If Hitze had its own idea about it, two screens would show different temperatures.
4. **Conditions are asked, not switched.** Kern asks each of them in every tick whether it is active.
5. **Answer fast.** A modifier is asked each time that anybody asks for a temperature. Look at the cheapest reason for "nothing" first, and never create objects.

*Planned and left:* in the first design, a mod registered a condition when it began and removed it when it ended. Then somebody has to remove it in every case, also after a crash or a restart in the middle of a blizzard. Now Kern asks and saves nothing, so nobody has to clean up.

## When a listener would be better

If you want to know **when** something begins, listen to `ConditionChangedEvent`, or to the events of a mod's API. If you want to know **whether** it is so, ask. Do not listen and remember: after a restart your memory is empty, but the blizzard is still there.

## Tests with more than one mod

Each mod is tested alone with Kern, which proves that it works without the others. What two of them do together is tested in `TogetherGameTests`, in the run with all mods. See [Tests](tests.md).
