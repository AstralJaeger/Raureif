package io.github.astraljaeger.raureif.kern.application;

import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.kern.api.Forecast;
import io.github.astraljaeger.raureif.kern.api.ForecastSource;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/** The one mod that knows the weather to come, if there is any. */
public final class Forecasts {
    private static final Logger LOGGER = LogUtils.getLogger();

    // Mods register from several threads during setup.
    private final AtomicReference<ForecastSource> source = new AtomicReference<>();
    private volatile boolean failed;

    public void register(ForecastSource added) {
        if (!source.compareAndSet(null, Objects.requireNonNull(added, "source"))) {
            throw new IllegalStateException("Another mod plans the weather already: " + source.get().getClass().getName());
        }
    }

    public boolean isKnown() {
        return source.get() != null && !failed;
    }

    @Nullable
    public List<Forecast> upcoming(ServerLevel level, BlockPos pos, long until) {
        if (!isKnown()) {
            return null;
        }
        try {
            return source.get().upcoming(level, pos, until);
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            LOGGER.error("The forecast failed. Nobody is asked for it again until the game is restarted.", e);
            return null;
        }
    }
}
