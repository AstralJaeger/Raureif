package io.github.astraljaeger.raureif.warte.platform;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** What a station shows from afar. Each one has a shape of its own, for those who cannot tell the colours apart. */
enum Sign implements StringRepresentable {
    /** Its mast is down. */
    BLIND,
    CALM,
    COMING,
    DANGER;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
