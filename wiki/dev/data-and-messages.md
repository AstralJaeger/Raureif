# Saved data, settings and messages

[Developer wiki](README.md)

A bug in a rule is gone with the next version. A bug in saved data stays in people's worlds. So this is the part of the suite where it pays to be slow.

## Before you save anything

**First ask whether you can calculate it.** Zeit does not save which blocks will age, because that follows from the seed and the position. Wetter does not save how deep the snow was, only until when a chunk is up to date. What is not saved cannot be damaged, and a number in a rule can change without touching any world.

If you have to save something, this is where it goes:

| It belongs to | Use | Example |
| --- | --- | --- |
| The whole world or a dimension | `SavedData` | `CalendarData`, the date |
| A chunk | An attachment with a serializer | `Honeycombs`, `ChunkWater` |
| A player or an animal | An attachment with a serializer | `ExposureData` |
| A dimension, but only while it is loaded | An attachment without a serializer | `LoadedChunks` |

An attachment without a serializer is the way to remember something about a dimension in memory. It disappears together with it. A static map with dimensions in it looks the same, until somebody in singleplayer opens a second world and gets the weather of the first.

## The format

Each kind of data has a **version number** from its first day. Nobody believes that the format will change, and then it does.

```java
@Override
public PlayerExposure read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
    return tag.getInt(VERSION_KEY) == VERSION
            ? new PlayerExposure(tag.getFloat(VALUE_KEY), tag.getInt(PROTECTED_KEY))
            : new PlayerExposure();
}
```

Then decide what happens to data that you cannot read, because it is damaged or from a newer version. There is no answer that is always right:

| If it is lost | Then | Example |
| --- | --- | --- |
| Nobody notices | Start again | How cold a player is |
| A player has worked for it | Keep what was there as it is, write it back unchanged, and do **nothing** in this place until somebody has looked at it. The log says so. | `Honeycombs`: if nobody knows what is protected, everything is |
| The whole world depends on it | Say it clearly in the log, with the old values, so that somebody can put them back | `CalendarData` |

- **Write nothing if there is nothing to say.** `write` may return null. A world has hundreds of thousands of chunks.
- **Mark the chunk as changed,** with `chunk.setUnsaved(true)`. An attachment does not do that if you change something inside of it, and then it is lost in silence.
- **Never change an old world without a word.** Weite keeps the size that a world was created with, whatever the settings say.

## Settings

All feature mods have server settings, so each world can have its own, and NeoForge sends them to the clients. What only changes the screen, such as the place of a line, is a client setting. Weite and Wege have common settings, because the world generator needs them before there is a world.

- **Ask for the value each time you need it.** Somebody can change it while the game runs, and expects that it counts.
- **The comment in the code is the help text** in the file, and the language files have the same for the screen. Say what happens and not what the variable is called.
- **A number that a pack could want to change is a setting. A number that only we understand is a constant,** with a reason in its Javadoc. 200 settings are not freedom, but homework.
- **What differs for each block, biome or animal is a data map** and not a setting, so that a datapack can change it and another mod can bring its own. `StrictCodec` refuses fields that do not exist. Otherwise a pack maker who writes `smokes` instead of `smoke` searches for an evening.

`presets/` has settings files for kinds of packs. They only hold what differs from the defaults, and the [wiki](../packs/presets.md) shows the same content. `PresetGameTests` of `together` checks both, and the build adds them to Kern as a zip.

## Messages to clients

The server knows everything, and the client shows what it is told. All messages go **from the server to the client**. There is none in the other direction, so a changed client has nothing that it could lie about.

Send **what has changed, and only to the player who sees it**:

```java
if ((last.exposure.value() != value || last.exposure.trend() != trend)
        && player.connection.hasChannel(ExposurePayload.TYPE)) {
    last.exposure = new ExposurePayload((byte) value, (byte) trend);
    PacketDistributor.sendToPlayer(player, last.exposure);
}
```

- **Compare with what was sent last,** instead of thinking of all reasons for a change. Joining, travelling, dying and coming back are then right by themselves.
- **Round before you compare.** The exposure goes in steps of 5, because nobody sees less. Without it, there would be far more messages.
- **Ask `hasChannel`.** Machines of other mods sometimes act as a player, and have no client.
- **Raise `NETWORK_VERSION`** in the class of the mod if a message changes. Client and server with different numbers then do not connect, and say why, which is far better than strange numbers on the screen.
- **Expect rubbish on the client too.** A server can be changed as well. Check lengths and ranges in the codec.

**Let the client calculate what it knows.** The temperature is different in each block, so nobody can send it. But the client knows the biome and the height itself. So the server only sends how much season, night, weather and smoke add where the player is, and the client adds it to the rest. See `TemperaturePayload` and `ClientClimate`.
