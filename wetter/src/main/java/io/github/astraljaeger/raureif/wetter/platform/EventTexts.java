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

    /** For the text that appears once above the hotbar. If players can do something about the event, it says what. */
    static Component announcement(EventNotice notice, long gameTime) {
        Component line = line(notice, gameTime);
        return notice.type() == WeatherEvent.HEATWAVE || notice.type() == WeatherEvent.BLIZZARD
                ? Component.translatable(
                        "hud.raureif_wetter.event.with_hint",
                        line,
                        Component.translatable("hud.raureif_wetter.event.hint." + notice.type().id()))
                : line;
    }

    /** The event and the time until it starts or ends. */
    static Component line(EventNotice notice, long gameTime) {
        return Component.translatable(
                "hud.raureif_wetter.event." + (notice.isRunning(gameTime) ? "running" : "announced"),
                name(notice.type()),
                EventNotice.clock(notice.secondsLeft(gameTime)));
    }
}
