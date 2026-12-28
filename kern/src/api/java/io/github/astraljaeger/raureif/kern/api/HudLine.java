package io.github.astraljaeger.raureif.kern.api;

import java.util.Objects;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

/**
 * A line that a mod shows next to the season, see {@link ClimateApi#registerHudLine}.
 *
 * @param icon a sprite of the GUI atlas, drawn with 16 x 16 pixels. The file of {@code yourmod:event/hail} is
 *     {@code assets/yourmod/textures/gui/sprites/event/hail.png}.
 * @param text short, because it is not wrapped
 */
@ApiStatus.Experimental
public record HudLine(ResourceLocation icon, Component text) {
    public HudLine {
        Objects.requireNonNull(icon, "icon");
        Objects.requireNonNull(text, "text");
    }
}
