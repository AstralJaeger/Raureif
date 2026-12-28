package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.HudLine;
import io.github.astraljaeger.raureif.wetter.domain.EventNotice;
import io.github.astraljaeger.raureif.wetter.domain.WeatherEvent;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** The line with the event and the time left. Kern draws it. */
final class EventHud implements Supplier<@Nullable HudLine> {
    // The line is only built when the event, its phase or the second changes.
    @Nullable
    private EventNotice shown;

    private boolean running;
    private long seconds;

    @Nullable
    private HudLine line;

    @Override
    @Nullable
    public HudLine get() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || !WetterClientConfig.HUD.getAsBoolean()) {
            return null;
        }
        long time = ClientEvents.DISPLAY.now(minecraft.level.getGameTime());
        EventNotice notice = ClientEvents.DISPLAY.current(time);
        if (notice == null) {
            return null;
        }
        boolean runningNow = notice.isRunning(time);
        long secondsNow = notice.secondsLeft(time);
        if (line == null || notice != shown || runningNow != running || secondsNow != seconds) {
            shown = notice;
            running = runningNow;
            seconds = secondsNow;
            line = new HudLine(icon(notice.type()), EventTexts.line(notice, time));
        }
        return line;
    }

    private static ResourceLocation icon(WeatherEvent type) {
        return ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "event/" + type.id());
    }
}
