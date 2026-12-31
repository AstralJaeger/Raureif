package io.github.astraljaeger.raureif.pictures;

import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.pictures.FrostCheck.Place;
import io.github.astraljaeger.raureif.pictures.View.Seen;
import io.github.astraljaeger.raureif.wetter.platform.WetterScene;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.ErrorScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.Logger;

/**
 * One step after the other, from the title screen to the last picture. Each step has a limit. After that, or after any error, the
 * game ends at once and Gradle fails.
 */
final class Director {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final long SEED = 24;

    /** In the middle of winter, in the morning. */
    private static final String DATE = "raureif season set winter 18";

    private static final String TIME = "time set 3000";

    /** Client ticks in a row in which nothing was left to draw. */
    private static final int QUIET = 40;

    /** Until a change of the date or of a setting has reached everybody. */
    private static final int SETTLE = 100;

    /** Chunks at the edge can wait for neighbours that never come. In client ticks without any progress. */
    private static final int NO_PROGRESS = 400;

    /** Pixels between two places that are looked at. */
    private static final int GRID = 8;

    /** Of the picture, from 0 to 1. */
    private static final double LEAST_SNOW = 0.03;

    /** @param seconds after which it has failed */
    private record Step(String name, int seconds, Runnable begin, BooleanSupplier isDone) {}

    private final Minecraft minecraft = Minecraft.getInstance();
    private final Watchdog watchdog;
    private final List<Step> steps = List.of(
            new Step("start the game", 300, () -> {}, this::isOnTitleScreen),
            new Step("create the world", 300, this::createWorld, this::isInWorld),
            new Step("draw the land", 300, () -> {}, this::isDrawn),
            new Step("go to a good place", 240, this::choosePlace, () -> isThere() && isDrawn()),
            new Step("let it be winter", 480, this::makeWinter, () -> isSnowDone() && isDrawn()),
            new Step("take the picture without frost", 60, () -> without = take("forest-without-frost"), () -> true),
            new Step("let the frost come", 240, () -> WetterScene.showHoarfrost(true), this::isFrostDone),
            new Step("take the picture with frost", 60, () -> with = take("forest-with-frost"), () -> true),
            new Step("check them", 120, this::check, () -> true));

    private final List<String> report = new ArrayList<>();

    private int step = -1;
    private long begin;

    /** Client ticks since the step began. */
    private int ticks;

    private int quiet;
    private int waiting;
    private int sameWaiting;
    private boolean isOver;

    private View view;
    private Picture without;
    private Picture with;

    Director(Watchdog watchdog) {
        this.watchdog = watchdog;
    }

    void tick() {
        watchdog.onTick();
        if (isOver) {
            return;
        }
        try {
            ticks++;
            if (minecraft.screen instanceof ErrorScreen || minecraft.screen instanceof DisconnectedScreen) {
                throw new IllegalStateException("The game shows an error");
            }
            if (step < 0) {
                say("Graphics: " + GlUtil.getRenderer() + ", OpenGL " + GlUtil.getOpenGLVersion());
                next();
            } else if (steps.get(step).isDone.getAsBoolean()) {
                say(String.format("%4d s to %s", seconds(), steps.get(step).name));
                if (step == steps.size() - 1) {
                    quit();
                } else {
                    next();
                }
            } else if (seconds() > steps.get(step).seconds) {
                throw new IllegalStateException("It took longer than " + steps.get(step).seconds + " seconds");
            }
        } catch (RuntimeException | Error e) {
            fail(e);
        }
    }

    private void next() {
        step++;
        begin = System.nanoTime();
        ticks = 0;
        quiet = 0;
        waiting = Integer.MAX_VALUE;
        sameWaiting = 0;
        steps.get(step).begin.run();
    }

    private long seconds() {
        return (System.nanoTime() - begin) / 1_000_000_000;
    }

    private void say(String line) {
        LOGGER.info("PICTURES {}", line);
        report.add(line);
    }

    private void quit() {
        isOver = true;
        say("Done");
        writeReport();
        watchdog.onQuit();
        minecraft.stop();
    }

    private void fail(Throwable e) {
        isOver = true;
        say("FAILED at: " + (step < 0 ? "the first tick" : steps.get(step).name) + ". " + e.getMessage());
        say(String.format(
                "%d ticks, %d quiet, %d chunks are missing, snow waits in %d, screen %s, overlay %s",
                ticks, quiet, missingChunks(), waiting, name(minecraft.screen), name(minecraft.getOverlay())));
        LOGGER.error("PICTURES failed", e);
        try {
            take("failed");
        } catch (RuntimeException | Error second) {
            LOGGER.error("There is no picture of it", second);
        }
        writeReport();
        Watchdog.end(1);
    }

    private static String name(Object object) {
        return object == null ? "none" : object.getClass().getSimpleName();
    }

    private Path folder() {
        Path folder = minecraft.gameDirectory.toPath().resolve("pictures");
        try {
            return Files.createDirectories(folder);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void writeReport() {
        try {
            Files.write(folder().resolve("report.txt"), report);
        } catch (IOException | RuntimeException e) {
            LOGGER.error("The report could not be written", e);
        }
    }

    // The world

    private boolean isOnTitleScreen() {
        return minecraft.screen instanceof TitleScreen && minecraft.getOverlay() == null;
    }

    /** Only one biome, so that there is forest everywhere. The land is that of any other world. */
    private static WorldDimensions forest(RegistryAccess registries) {
        return WorldPresets.createNormalWorldDimensions(registries)
                .replaceOverworldGenerator(
                        registries,
                        new NoiseBasedChunkGenerator(
                                new FixedBiomeSource(
                                        registries.registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.TAIGA)),
                                registries.registryOrThrow(Registries.NOISE_SETTINGS)
                                        .getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD)));
    }

    private void createWorld() {
        // It was on while the models were made, or there could be no frost later.
        WetterScene.showHoarfrost(false);
        minecraft.options.hideGui = true;
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        minecraft
                .createWorldOpenFlows()
                .createFreshLevel(
                        "pictures",
                        new LevelSettings(
                                "pictures",
                                GameType.SPECTATOR,
                                false,
                                Difficulty.PEACEFUL,
                                true,
                                rules,
                                WorldDataConfiguration.DEFAULT),
                        new WorldOptions(SEED, false, false),
                        Director::forest,
                        minecraft.screen);
    }

    private boolean isInWorld() {
        return minecraft.level != null
                && minecraft.player != null
                && minecraft.screen == null
                && minecraft.getOverlay() == null;
    }

    private int missingChunks() {
        if (minecraft.level == null || minecraft.player == null) {
            return -1;
        }
        int[] missing = {0};
        ChunkTrackingView.of(minecraft.player.chunkPosition(), minecraft.options.getEffectiveRenderDistance())
                .forEach(chunk -> missing[0] += hasChunk(chunk) ? 0 : 1);
        return missing[0];
    }

    private boolean hasChunk(ChunkPos chunk) {
        return minecraft.level.getChunkSource().getChunk(chunk.x, chunk.z, ChunkStatus.FULL, false) != null;
    }

    private boolean isDrawn() {
        quiet = missingChunks() == 0 && minecraft.levelRenderer.hasRenderedAllSections() ? quiet + 1 : 0;
        return quiet >= QUIET;
    }

    // The scene

    private void choosePlace() {
        view = View.find(minecraft.level, minecraft.player.blockPosition());
        if (view == null) {
            throw new IllegalStateException("There is no place with a good view");
        }
        say("Camera at " + view);
        onServer((server, level) -> {
            ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
            player.teleportTo(
                    level, view.eye().x, view.eye().y - player.getEyeHeight(), view.eye().z, view.yaw(), view.pitch());
            return 0;
        });
    }

    private boolean isThere() {
        return minecraft.player.getEyePosition().distanceTo(view.eye()) < 0.05;
    }

    private void makeWinter() {
        onServer((server, level) -> {
            for (String command : List.of(DATE, TIME, "weather clear")) {
                try {
                    server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                    throw new IllegalStateException(command, e);
                }
            }
            return 0;
        });
    }

    private boolean isSnowDone() {
        int now = onServer((server, level) -> WetterScene.chunksWaiting(level));
        sameWaiting = now == waiting ? sameWaiting + 1 : 0;
        waiting = now;
        return ticks > SETTLE && (now == 0 || now > 0 && sameWaiting > NO_PROGRESS);
    }

    private boolean isFrostDone() {
        return ticks > SETTLE && isDrawn();
    }

    private interface Task {
        int run(MinecraftServer server, ServerLevel level);
    }

    /** Waits for it. If the server hangs, so does this, and then {@link Watchdog} ends the game. */
    private int onServer(Task task) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        return server.submit(() -> task.run(server, server.overworld())).join();
    }

    // The pictures

    /** Of the last frame. */
    private Picture take(String name) {
        minecraft.getToasts().clear();
        try (NativeImage image = Screenshot.takeScreenshot(minecraft.getMainRenderTarget())) {
            image.writeToFile(folder().resolve(name + ".png"));
            int[] colours = new int[image.getWidth() * image.getHeight()];
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int colour = image.getPixelRGBA(x, y); // in truth with red in the last byte
                    colours[y * image.getWidth() + x] =
                            (colour & 255) << 16 | colour & 0xFF00 | colour >> 16 & 255;
                }
            }
            return new Picture(image.getWidth(), image.getHeight(), colours);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void check() {
        List<String> problems = new ArrayList<>();
        without.problems().forEach(problem -> problems.add("Without frost: " + problem));
        with.problems().forEach(problem -> problems.add("With frost: " + problem));

        List<Place> places = new ArrayList<>();
        Map<Seen, Integer> seen = new EnumMap<>(Seen.class);
        for (int x = GRID / 2; x < with.width(); x += GRID) {
            for (int y = GRID / 2; y < with.height(); y += GRID) {
                Seen what = view.at(minecraft.level, x, y, with.width(), with.height());
                seen.merge(what, 1, Integer::sum);
                places.add(new Place(x, y, what == Seen.LEAVES));
            }
        }
        say("In the picture, by the blocks of the world: " + seen + " of " + places.size());
        if (seen.getOrDefault(Seen.SNOW, 0) < LEAST_SNOW * places.size()) {
            problems.add("There is hardly any snow");
        }
        FrostCheck frost = FrostCheck.of(without, with, places);
        say(frost.toString());
        BlockPos pos = BlockPos.containing(view.eye());
        say(String.format("%.1f degrees at the camera", ClimateApi.get().clientTemperature(minecraft.level, pos)));
        if (!frost.isFrostThere()) {
            problems.add("The leaves are not clearly whiter");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException(String.join(". ", problems));
        }
    }
}
