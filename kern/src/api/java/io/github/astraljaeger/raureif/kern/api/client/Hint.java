package io.github.astraljaeger.raureif.kern.api.client;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * What a picture on a screen means.
 *
 * @param title short, so that it fits into one line
 * @param details more about it, in grey below the title
 * @param isShown false if only the narrator reads it, because everybody else sees it in the picture
 */
@ApiStatus.Experimental
public record Hint(Component title, List<Component> details, boolean isShown) {
    public Hint(Component title, List<Component> details) {
        this(title, details, true);
    }

    public static Hint of(Component title, Component... details) {
        return new Hint(title, List.of(details));
    }

    /** For a picture that speaks for itself. */
    public static Hint onlyForNarrator(Component title) {
        return new Hint(title, List.of(), false);
    }

    /** The narrator reads the title anyway, so it only gets the details from here. */
    @Nullable
    Tooltip tooltip() {
        if (!isShown) {
            return null;
        }
        MutableComponent all = Component.empty().append(title);
        MutableComponent more = Component.empty();
        for (Component detail : details) {
            all.append("\n").append(detail.copy().withStyle(ChatFormatting.GRAY));
            more.append(detail).append(" ");
        }
        return Tooltip.create(all, details.isEmpty() ? null : more);
    }
}
