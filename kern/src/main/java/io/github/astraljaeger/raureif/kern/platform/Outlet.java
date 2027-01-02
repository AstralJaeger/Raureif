package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/** Where something warm or cold comes out of a device. */
final class Outlet {
    final BlockPos pos;
    ClimateSource source;

    /** The last one that was found, also while a new search waits. Null before the first one. */
    @Nullable
    SharedRoom room;

    /** Whether it is in the queue, or its room is being searched. */
    boolean waiting;

    /** Game time from which on a search makes sense. */
    long due;

    /** Comes whenever a room was found for it. */
    final Runnable onRoom;

    /** After its device has changed or gone. */
    boolean gone;

    Outlet(BlockPos pos, ClimateSource source, Runnable onRoom) {
        this.pos = pos;
        this.source = source;
        this.onRoom = onRoom;
    }
}
