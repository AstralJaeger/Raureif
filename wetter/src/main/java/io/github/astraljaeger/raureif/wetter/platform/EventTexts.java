package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.EventNotice;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import net.minecraft.network.chat.Component;

/** Texts about weather events for commands and the screen. */
final class EventTexts {
    private EventTexts() {}

    static Component name(WeatherEvent type) {
        return Component.translatable("weather_event.raureif_wetter." + type.id());
    }

    /** The event and the time until it starts or ends. */
    static Component line(EventNotice notice, long gameTime) {
        return Component.translatable(
                "hud.raureif_wetter.event." + (notice.isRunning(gameTime) ? "running" : "announced"),
                name(notice.type()),
                EventNotice.clock(notice.secondsLeft(gameTime)));
    }
}
