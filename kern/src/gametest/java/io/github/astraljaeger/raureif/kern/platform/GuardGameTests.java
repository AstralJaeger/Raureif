package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.Guard;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** What happens if another mod is not as expected. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class GuardGameTests {
    private GuardGameTests() {}

    /** A newer version is only worth a line in the log. */
    @GameTest(template = "empty", batch = "guard")
    public static void newerVersionsAreNoted(GameTestHelper helper) {
        String loaded = ModList.get().getModContainerById("neoforge").orElseThrow().getModInfo().getVersion().toString();
        helper.assertTrue(Guard.noteNewerVersion("Test", "neoforge", "21.0.1"), "newer than tested");
        helper.assertTrue(Guard.noteNewerVersion("Test", "neoforge", loaded + "-beta"), "tested with a beta before it");
        helper.assertFalse(Guard.noteNewerVersion("Test", "neoforge", loaded), "the tested version");
        helper.assertFalse(Guard.noteNewerVersion("Test", "neoforge", "9999.0"), "older than tested");
        helper.assertFalse(Guard.noteNewerVersion("Test", "not_installed", "1.0"), "not installed");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "guard")
    public static void theFirstErrorSwitchesItOff(GameTestHelper helper) {
        for (Throwable error : List.of(
                new NoSuchMethodError("on purpose, for a test"), new NoClassDefFoundError("on purpose"), new IllegalStateException("on purpose"))) {
            List<String> lines = new ArrayList<>();
            AbstractAppender log = new AbstractAppender("raureif-guard-test", null, null, true, Property.EMPTY_ARRAY) {
                @Override
                public void append(LogEvent event) {
                    if (event.getLevel().isMoreSpecificThan(Level.INFO)) {
                        lines.add(event.getMessage().getFormattedMessage() + (event.getThrown() == null ? "" : " with a stack trace"));
                    }
                }
            };
            Logger logger = (Logger) LogManager.getLogger(Guard.class.getName());
            log.start();
            logger.addAppender(log);
            try {
                int[] runs = {0};
                Guard guard = new Guard("Test", "nothing but tests", () -> true);
                Guard other = new Guard("Test", "other tests", () -> true);
                Runnable broken = () -> {
                    runs[0]++;
                    throwIt(error);
                };
                helper.assertTrue(guard.isOn(), "on at first");
                guard.run(broken);
                guard.run(broken);
                guard.keepUp(broken);
                helper.assertValueEqual(runs[0], 1, "runs with " + error);
                helper.assertFalse(guard.isOn(), "still on after " + error);
                helper.assertTrue(other.isOn(), "another part is off too");
                helper.assertValueEqual(lines.size(), 1, "messages: " + lines);
                helper.assertTrue(
                        lines.get(0).startsWith("Test: nothing but tests are off") && lines.get(0).endsWith(error.toString()),
                        "what the log says: " + lines);
            } finally {
                logger.removeAppender(log);
                log.stop();
            }
        }
        helper.succeed();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void throwIt(Throwable error) throws T {
        throw (T) error;
    }

    @GameTest(template = "empty", batch = "guard")
    public static void theSettingCountsAtOnce(GameTestHelper helper) {
        boolean[] on = {false};
        List<String> runs = new ArrayList<>();
        Guard guard = new Guard("Test", "nothing but tests", () -> on[0]);
        guard.run(() -> runs.add("off"));
        guard.keepUp(() -> runs.add("kept up"));
        helper.assertFalse(guard.isOn(), "on");
        on[0] = true;
        guard.run(() -> runs.add("on"));
        helper.assertValueEqual(runs, List.of("kept up", "on"), "what has run");
        helper.succeed();
    }
}
