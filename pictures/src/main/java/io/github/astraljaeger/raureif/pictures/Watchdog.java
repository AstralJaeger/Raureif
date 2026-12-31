package io.github.astraljaeger.raureif.pictures;

import com.mojang.logging.LogUtils;
import java.util.Map;
import org.slf4j.Logger;

/** Ends the game if it hangs, whatever it does then. A thread of its own, because a game that hangs has no time for anything. */
final class Watchdog extends Thread {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** In seconds. Until then, the game loads all mods, models and textures. */
    private static final int FIRST_TICK = 600;

    private static final int NEXT_TICK = 180;
    private static final int EVERYTHING = 60 * Integer.getInteger("raureif.pictures.minutes");
    private static final int QUIT = 60;

    private final long begin = System.nanoTime();
    private volatile long lastTick;
    private volatile boolean hasTicked;
    private volatile long quitSince;
    private volatile boolean isQuitting;

    Watchdog() {
        super("raureif-pictures-watchdog");
        setDaemon(true);
    }

    void onTick() {
        lastTick = System.nanoTime();
        hasTicked = true;
    }

    /** All pictures are done, and now the game only has to end. */
    void onQuit() {
        quitSince = System.nanoTime();
        isQuitting = true;
    }

    private static long secondsSince(long time) {
        return (System.nanoTime() - time) / 1_000_000_000;
    }

    @Override
    public void run() {
        while (true) {
            if (isQuitting) {
                if (secondsSince(quitSince) > QUIT) {
                    LOGGER.warn("The pictures are done, but the game does not quit, so it is ended");
                    end(0);
                }
            } else if (secondsSince(begin) > EVERYTHING) {
                hang("The game has run for " + EVERYTHING + " seconds");
            } else if (hasTicked ? secondsSince(lastTick) > NEXT_TICK : secondsSince(begin) > FIRST_TICK) {
                hang(hasTicked ? "No tick for " + NEXT_TICK + " seconds" : "The game has not started after " + FIRST_TICK + " seconds");
            }
            pause(1_000);
        }
    }

    private static void hang(String reason) {
        LOGGER.error("{}, so it is ended. This is what it was doing:", reason);
        for (Map.Entry<Thread, StackTraceElement[]> thread : Thread.getAllStackTraces().entrySet()) {
            StringBuilder text = new StringBuilder(thread.getKey().toString());
            for (StackTraceElement line : thread.getValue()) {
                text.append("\n    at ").append(line);
            }
            LOGGER.error("{}", text);
        }
        end(2);
    }

    /** At once. To end it properly could hang again. */
    static void end(int code) {
        pause(2_000); // for the log
        Runtime.getRuntime().halt(code);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
