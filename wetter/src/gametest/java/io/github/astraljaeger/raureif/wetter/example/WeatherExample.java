package io.github.astraljaeger.raureif.wetter.example;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.wetter.api.HailDamageCropEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherAnnouncedEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherApi;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventInfo;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;

/** The example in the README, and nothing else, so that a test proves that it works. */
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
