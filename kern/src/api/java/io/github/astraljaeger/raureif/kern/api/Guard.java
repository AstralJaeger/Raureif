package io.github.astraljaeger.raureif.kern.api;

import com.mojang.logging.LogUtils;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import org.jetbrains.annotations.ApiStatus;
import org.slf4j.Logger;

/**
 * Runs code that uses the classes of another mod. If that mod has changed and the code fails, it is switched off until the
 * game is started again, the log says so in one line, and the game goes on. Use one guard for each part that players could
 * do without. It cannot notice if a method of the other mod now does something else without failing.
 *
 * <p>All code that names a class of the other mod must be in a class of its own that is only touched inside of {@link #run} and {@link #keepUp}.
 * Java then looks for the foreign classes there, and not already when your mod is loaded.
 */
@ApiStatus.Experimental
public final class Guard {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final String mod;
    private final String part;
    private final BooleanSupplier setting;
    private volatile boolean failed;

    /**
     * @param mod name of your mod, for the log
     * @param part what is missing without this code, for the log, in the plural, such as {@code "roofs on trains"}
     * @param setting whether the server wants this part. Asked each time, so a change counts at once.
     */
    public Guard(String mod, String part, BooleanSupplier setting) {
        this.mod = Objects.requireNonNull(mod, "mod");
        this.part = Objects.requireNonNull(part, "part");
        this.setting = Objects.requireNonNull(setting, "setting");
    }

    /** Whether {@link #run} does anything. */
    public boolean isOn() {
        return !failed && setting.getAsBoolean();
    }

    /** Does nothing if the part is switched off or has failed before. Never throws a RuntimeException or a LinkageError. */
    public void run(Runnable code) {
        if (isOn()) {
            keepUp(code);
        }
    }

    /** The same also while the setting is off. For code that only remembers something, so that a change can count at once. */
    public void keepUp(Runnable code) {
        if (failed) {
            return;
        }
        try {
            code.run();
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            LOGGER.error(
                    "{}: {} are off until the next start, because the other mod does not work as expected: {}", mod, part, e.toString());
            LOGGER.debug("The reason:", e);
        }
    }
}
