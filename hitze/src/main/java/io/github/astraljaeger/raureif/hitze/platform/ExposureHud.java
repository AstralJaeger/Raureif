package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.kern.api.HudLine;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** The line with the exposure. Kern draws it. */
final class ExposureHud implements Supplier<@Nullable HudLine> {
    // The line is only built when something has changed.
    private ExposurePayload shown = ExposurePayload.NONE;

    @Nullable
    private HudLine line;

    @Override
    @Nullable
    public HudLine get() {
        ExposurePayload now = ClientExposure.current();
        if (now.value() == 0 || !HitzeClientConfig.HUD.getAsBoolean()) {
            return null;
        }
        if (line == null || now != shown) {
            shown = now;
            line = new HudLine(
                    ResourceLocation.fromNamespaceAndPath(
                            HitzeMod.ID, "exposure/" + WarmthTexts.name(now.value())),
                    WarmthTexts.exposure(now.value(), now.trend()));
        }
        return line;
    }
}
