package io.github.astraljaeger.raureif.pictures;

import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.ErrorScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.slf4j.Logger;

/**
 * Runs all scenes, one step after the other. If one fails or takes too long, the next one begins, and the game ends with an error
 * when all are done.
 */
final class Director {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Minecraft minecraft = Minecraft.getInstance();
    private final Report report = new Report(minecraft.gameDirectory.toPath().resolve("pictures"));
    private final Watchdog watchdog;
    private final Stage stage;
    private final Deque<Scene> scenes;
    private final Deque<Stage.Step> steps = new ArrayDeque<>();
    private final List<String> failed = new ArrayList<>();
    private final long begin = System.nanoTime();

    private Scene scene;
    private long sceneBegin;
    private Stage.Step step;
    private long stepBegin;
    private boolean isStarted;
    private boolean isOver;

    /** @param isScouting whether to take other good views too */
    Director(Watchdog watchdog, List<Scene> scenes, boolean isScouting) {
        this.watchdog = watchdog;
        this.scenes = new ArrayDeque<>(scenes);
        stage = new Stage(report, isScouting);
    }

    void tick() {
        watchdog.onTick();
        if (isOver || !isStarted && !isOnTitleScreen()) {
            return;
        }
        if (!isStarted) {
            isStarted = true;
            report.say("Graphics: " + GlUtil.getRenderer() + ", OpenGL " + GlUtil.getOpenGLVersion());
        }
        try {
            if (step != null) {
                go();
            } else if (!steps.isEmpty()) {
                step = steps.removeFirst();
                stepBegin = System.nanoTime();
                stage.begin(step);
            } else {
                next();
            }
        } catch (RuntimeException | Error e) {
            fail(e);
        }
    }

    private boolean isOnTitleScreen() {
        return minecraft.screen instanceof TitleScreen && minecraft.getOverlay() == null;
    }

    private void go() {
        stage.tick();
        if (isErrorShown()) {
            throw new IllegalStateException("The game shows an error");
        }
        if (step.isDone().getAsBoolean()) {
            if (secondsSince(stepBegin) > 0) {
                report.say(String.format("%4d s to %s", secondsSince(stepBegin), step.name()));
            }
            step = null;
            // What it has added comes right after it.
            List<Stage.Step> added = stage.takeAdded();
            for (int i = added.size() - 1; i >= 0; i--) {
                steps.addFirst(added.get(i));
            }
        } else if (secondsSince(stepBegin) > step.seconds()) {
            throw new IllegalStateException("It took longer than " + step.seconds() + " seconds");
        }
    }

    private boolean isErrorShown() {
        return minecraft.screen instanceof ErrorScreen || minecraft.screen instanceof DisconnectedScreen;
    }

    private void next() {
        if (scene != null) {
            report.say(String.format("Scene %s is done after %d s", scene.name(), secondsSince(sceneBegin)));
        }
        scene = scenes.pollFirst();
        if (scene == null) {
            quit();
            return;
        }
        sceneBegin = System.nanoTime();
        report.say("");
        report.say("Scene " + scene.name());
        scene.plan(stage);
        steps.addAll(stage.takeAdded());
    }

    private void fail(Throwable e) {
        String name = scene == null ? "the start" : scene.name();
        failed.add(name);
        report.say("FAILED " + name + " at: " + (step == null ? "its plan" : step.name()) + ". " + e.getMessage());
        report.say(stage.state());
        LOGGER.error("PICTURES failed", e);
        try {
            stage.picture("failed/" + name);
        } catch (RuntimeException | Error second) {
            LOGGER.error("There is no picture of it", second);
        }
        if (isErrorShown()) {
            // It would stop the next scene too.
            minecraft.setScreen(new TitleScreen());
        }
        step = null;
        steps.clear();
        stage.takeAdded();
        scene = null;
    }

    private static long secondsSince(long time) {
        return (System.nanoTime() - time) / 1_000_000_000;
    }

    private void quit() {
        isOver = true;
        report.say("");
        checkLog();
        report.say(String.format("All scenes took %d s", secondsSince(begin)));
        if (failed.isEmpty()) {
            report.say("Everything is fine");
            watchdog.onQuit();
            minecraft.stop();
        } else {
            report.say("FAILED: " + String.join(", ", failed));
            Watchdog.end(1);
        }
    }

    private void checkLog() {
        try {
            List<String> problems = LogCheck.problems(Files.readAllLines(
                    minecraft.gameDirectory.toPath().resolve("logs/latest.log"), StandardCharsets.UTF_8));
            problems.stream().limit(10).forEach(report::say);
            if (!problems.isEmpty()) {
                report.say(problems.size() + " lines in the log about missing models or textures, or errors of our mods");
                failed.add("the log");
            }
        } catch (IOException e) {
            LOGGER.error("The log cannot be read", e);
            failed.add("the log");
        }
    }
}
