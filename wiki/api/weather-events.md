# Weather events

[Wiki](../README.md) | Applies to Raureif: Wetter 0.1.0-alpha.1 on Minecraft 1.21.1

Wetter has an API of its own, `raureif_wetter-api`. It tells you which weather event is announced or running, and lets you prevent it. It is experimental and can still change. Check that `raureif_wetter` is loaded before you use it.

| You want to | Use |
| --- | --- |
| Know what is announced or running | `WeatherApi.get().currentEvent(level)`, fast enough for every tick |
| Know what comes next this season | `WeatherApi.get().nextEvent(level)`. **Please do not show it to players for free:** in Raureif, a forecast has to be earned, for example with a weather station. |
| Hear of an event right before players are warned, or prevent it | `WeatherAnnouncedEvent`, which can be cancelled |
| Hear that it starts or ends | `WeatherStartedEvent`, `WeatherEndedEvent` |
| Start an event, or end the current one | `WeatherApi.get().start(level, type, warn)`, `WeatherApi.get().stop(level)` |
| Decide yourself whether a crop grows | `CropGrowEvent.Pre` of NeoForge |
| Protect a crop from hail | `HailDamageCropEvent`, which can be cancelled |
| Know how cold a frost makes a place | `ClimateApi.get().temperature(level, pos)` of Kern, which includes it |
| Know in Kern's terms that a frost is active | `ClimateApi.get().conditions(level)` contains `raureif_wetter:late_frost` or `raureif_wetter:early_frost` |

```java
// In the constructor of your mod, if Wetter is loaded: NeoForge.EVENT_BUS.register(WeatherExample.class);
public final class WeatherExample {
    /** No early frost in the first year of a world. */
    @SubscribeEvent
    public static void onAnnounced(WeatherAnnouncedEvent event) {
        if (event.getEvent().type() == WeatherEventType.EARLY_FROST
                && ClimateApi.get().season(event.getLevel()).year() == 1) {
            event.setCanceled(true);
        }
    }

    /** Moss below the soil keeps a crop safe from hail. */
    @SubscribeEvent
    public static void onHail(HailDamageCropEvent event) {
        if (event.getLevel().getBlockState(event.getPos().below(2)).is(Blocks.MOSS_BLOCK)) {
            event.setCanceled(true);
        }
    }

    /**
     * For a weather station that players have to build: the redstone signal while an event is announced or running, and a
     * weaker one if the next event starts within a day.
     */
    public static int signal(ServerLevel level) {
        if (WeatherApi.get().currentEvent(level) != null) {
            return 15;
        }
        WeatherEventInfo next = WeatherApi.get().nextEvent(level);
        long now = ClimateApi.get().calendarTime(level);
        return next != null && next.start() - now <= 24_000 ? 7 : 0;
    }
}
```

- **The order** is always announced, started, ended. If an event is called off after the warning, `WeatherEndedEvent` follows at once, and its `hasStarted()` is false. Only if an operator or a mod starts an event while another one runs, the new one is announced before the old one ends.
- **If you cancel `WeatherAnnouncedEvent`,** the event is removed from the saved plan. Nobody is warned, nothing takes its place, and the sky stays dry for that time. If an operator has started it with the command, the command says that a mod does not allow it, `start` returns `CANCELLED`, and nothing else changes.
- **`start` follows the rules of `/raureif event start`.** Its result says whether the event has started, or why not. With `warn`, players get the usual warning first, and the season must have enough time left for both. Such an event does not count for advancements.
- **Your listener may start and stop events too.** What it does then counts from the next tick on. While it is told of an event that somebody starts, or that another one replaces, `start` returns `BUSY`, and also after 8 starts in one tick. Otherwise two listeners could replace each other's events for ever.
- **After a restart,** nothing is announced or started twice. Ask `currentEvent` for an event that is already running.
- **Growth has no event of its own.** Wetter listens to `CropGrowEvent.Pre` with low priority, and leaves a crop alone if a listener before it has already set a result. So `GROW` or `DO_NOT_GROW` of your mod always wins. Saplings are the exception: there, Wetter comes first in `BlockGrowFeatureEvent`, and cancels it if the tree has to wait.
- **`HailDamageCropEvent`** has the position and the crop before and after. You can only cancel it. To do something else, change the block yourself: Wetter then leaves it alone.
- All times are ticks of `ClimateApi.get().calendarTime(level)`.
- Thunderstorms and blizzards are only reported while they are in the sky. If `/weather clear` keeps a thunderstorm away, it ends, and it is announced again if it comes back. A blizzard does not come back.
- During a heatwave, `ClimateApi.get().conditions(level)` contains `raureif_wetter:heatwave`, and `dangerousOffset` returns 12. In a blizzard, it is `raureif_wetter:blizzard` and -10. The cold begins one tick after the snow. In biomes without rain and snow, such as deserts, `dangerousOffset` stays 0 in a blizzard, although the condition is active in the whole dimension.
- Everything is on the server only. While Raureif is [switched off](../guide/other-season-mods.md), there are no events and both queries return null.
