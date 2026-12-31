package io.github.astraljaeger.raureif.wetter.platform;

import java.lang.ref.WeakReference;
import java.util.Collection;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/**
 * Something for each dimension, which is forgotten together with it. Almost all questions in a row are about the same
 * dimension, so the last one is found at once. Only used on the server thread.
 */
final class PerLevel<T> {
    private final Map<ServerLevel, T> all = new WeakHashMap<>();
    private final Function<ServerLevel, T> maker;

    private WeakReference<ServerLevel> last = new WeakReference<>(null);

    @Nullable
    private T valueOfLast;

    PerLevel(Function<ServerLevel, T> maker) {
        this.maker = maker;
    }

    /** Makes it if there is none yet. */
    T of(ServerLevel level) {
        T known = known(level);
        return known != null ? known : remember(level, all.computeIfAbsent(level, maker));
    }

    @Nullable
    T known(ServerLevel level) {
        if (valueOfLast != null && last.refersTo(level)) {
            return valueOfLast;
        }
        T known = all.get(level);
        return known == null ? null : remember(level, known);
    }

    private T remember(ServerLevel level, T value) {
        if (!last.refersTo(level)) {
            last = new WeakReference<>(level);
        }
        valueOfLast = value;
        return value;
    }

    void remove(ServerLevel level) {
        all.remove(level);
        valueOfLast = null;
    }

    void clear() {
        all.clear();
        valueOfLast = null;
    }

    Collection<T> values() {
        return all.values();
    }

    void forEach(BiConsumer<ServerLevel, T> action) {
        all.forEach(action);
    }
}
