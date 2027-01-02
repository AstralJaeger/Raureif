# Conditions

[Wiki](../README.md) | Applies to Raureif: Kern 0.1.0-alpha.3 on Minecraft 1.21.1

A condition is a named state of a dimension, such as rain or a heatwave. Kern reports the vanilla weather as `ClimateApi.RAIN` and `ClimateApi.THUNDER`. Several conditions can be active at the same time.

Your mod can add its own. Register it once during mod setup. Kern asks it in every tick whether it is active, and adds its temperature for as long as it is. This example makes the Overworld 5 °C warmer during the last two days of every summer:

```java
// In the constructor of your mod, if Kern is loaded: LateHeatExample.register();
public final class LateHeatExample implements ClimateCondition {
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("yourmod", "late_heat");

    public static void register() {
        ClimateApi.get().registerCondition(ID, new LateHeatExample());
        NeoForge.EVENT_BUS.addListener(LateHeatExample::onConditionChanged);
    }

    @Override
    public boolean isActive(ServerLevel level) {
        SeasonInfo date = ClimateApi.get().season(level);
        return level.dimension() == Level.OVERWORLD
                && date != null
                && date.season() == Season.SUMMER
                && date.dayOfSeason() > date.seasonLength() - 2;
    }

    @Override
    public float offset(ServerLevel level, BlockPos pos) {
        return 5f;
    }

    private static void onConditionChanged(ConditionChangedEvent event) {
        if (event.isActive() && event.getCondition().equals(ID)) {
            event.getLevel().players().forEach(
                    player -> player.sendSystemMessage(Component.literal("Summer is not over yet.")));
        }
    }
}
```

- To ask instead of waiting for the event, use `ClimateApi.get().conditions(level).contains(ClimateApi.RAIN)`.
- `RAIN` means that rain or snow falls somewhere in the dimension. Deserts stay dry, and a roof still protects. For a single place, ask `level.isRainingAt(pos)`. With Wetter, the answer for the same place is remembered for up to a second. A condition that starts or ends counts at once, but a `ClimateModifier` that changes suddenly takes that long.
- There is no event for conditions that are already active when a world is loaded, and none when it is closed.
- Kern notices at the end of a tick that a condition has ended. Until then it can still ask for the temperature, so `offset` must return 0 then instead of failing.
- If your condition throws an error, Kern logs it and switches the condition off in that dimension until the world is loaded again.
- Do not ask for the temperature or the conditions inside your condition. The date is fine.
- `/raureif climate` shows the translation `condition.yourmod.late_heat`, or the ID if there is none.
- If your condition is a danger for players, such as a heatwave, also override `isDangerous()` and return true. With Hitze, they can then lose health in it, so warn them some minutes before. `ClimateApi.get().dangerousOffset(level, pos)` tells how many degrees come from such conditions. Both are experimental.

## Conditions of a single place

Some things are only true in some places, such as rain that is acid above a factory. They have no temperature and no event, and Kern only passes on the question:

```java
// In the constructor of your mod, if Kern is loaded: FogExample.register();
public final class FogExample {
    private static final ResourceLocation FOG = ResourceLocation.fromNamespaceAndPath("yourmod", "fog");

    /** In the mod that knows it. */
    public static void register() {
        ClimateApi.get().registerPlaceCondition(FOG, FogExample::isFoggy);
    }

    /** The chunk may be missing, and must not be loaded for this. */
    private static boolean isFoggy(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBiome(pos).is(Biomes.SWAMP) && !level.isDay();
    }

    /** In any other mod, also if the first one is not installed. The answer is false then. */
    public static boolean isLampUseful(ServerLevel level, BlockPos pos) {
        return ClimateApi.get().isActiveAt(level, pos, ResourceLocation.parse("yourmod:fog"));
    }
}
```

- `isActiveAt` also works for the conditions of a dimension. They are active everywhere in it, so for `RAIN` it does not tell whether rain reaches the place.
- Dunst has `raureif_dunst:acid_rain`, which is true where acid rain falls right now. Zeit asks for it.
- If yours throws an error, Kern logs it once and does not ask it again until the game is restarted.
- Both methods are experimental.
