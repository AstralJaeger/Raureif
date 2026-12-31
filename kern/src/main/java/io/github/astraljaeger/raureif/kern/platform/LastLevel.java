package io.github.astraljaeger.raureif.kern.platform;

import java.util.function.Function;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * Remembers the answer for the dimension that was asked about last. Within a tick, thousands of questions in a row are about
 * the same one. Must be told to {@link #forget} when an answer can change, and when a server stops.
 */
final class LastLevel<T> {
    private record Known<T>(ServerLevel level, T value) {}

    private final Function<ServerLevel, T> lookup;

    /** One object for both, so that another thread never gets the answer for another dimension. */
    @Nullable
    private volatile Known<T> known;

    LastLevel(Function<ServerLevel, T> lookup) {
        this.lookup = lookup;
    }

    T of(ServerLevel level) {
        Known<T> last = known;
        if (last != null && last.level == level) {
            return last.value;
        }
        T value = lookup.apply(level);
        // Another thread could still have an old answer after the server thread has forgotten it.
        if (level.getServer().isSameThread()) {
            known = new Known<>(level, value);
        }
        return value;
    }

    void forget() {
        known = null;
    }
}
