package io.github.astraljaeger.raureif.pictures;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.astraljaeger.raureif.wetter.platform.WetterScene;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.StreamSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.Vec3;

/**
 * Everything that a scene can ask for. Each method only adds a step, which {@link Director} runs later, one after the other. So
 * what a step finds out can only be used inside of a later one.
 */
final class Stage {
    /** @param seconds after which it has failed */
    record Step(String name, int seconds, Runnable begin, BooleanSupplier isDone) {}

    /** Client ticks in a row in which nothing was left to draw. */
    private static final int QUIET = 40;

    /** After this, something changes all the time, such as snow that falls. In client ticks. */
    private static final int RESTLESS = 1_200;

    /** Until a change of the temperature has reached the player, which takes 9 seconds, and the sky has changed. */
    private static final int EASING = 220;

    /** Chunks at the edge can wait for neighbours that never come. In client ticks without any progress. */
    private static final int NO_PROGRESS = 300;

    /** Until villagers are in sight, in client ticks. */
    private static final int LONGEST_WALK = 800;

    /** One hardly sees a villager who is farther away, in blocks. */
    private static final int VILLAGER_SIGHT = 45;

    /** Places that are looked at in each line of a picture, however large it is. */
    private static final int COLUMNS = 160;

    private static final double MOST_OF_ONE_COLOUR = 0.8;

    private final Minecraft minecraft = Minecraft.getInstance();
    private final Report report;
    private final boolean isScouting;

    /** With shaders, limits for colours mean nothing. */
    private final boolean hasShaders = Boolean.getBoolean("raureif.pictures.shaders");

    private final List<Step> added = new ArrayList<>();

    private World world;
    private View view;

    // Of the step that runs now

    /** Client ticks since it began. */
    private int ticks;

    private int quiet;
    private int settled;
    private int waiting;
    private int sameWaiting;
    private boolean isSkipped;

    Stage(Report report, boolean isScouting) {
        this.report = report;
        this.isScouting = isScouting;
    }

    // For the director

    List<Step> takeAdded() {
        List<Step> steps = List.copyOf(added);
        added.clear();
        return steps;
    }

    void begin(Step step) {
        ticks = 0;
        quiet = 0;
        settled = 0;
        waiting = Integer.MAX_VALUE;
        sameWaiting = 0;
        isSkipped = false;
        step.begin.run();
    }

    void tick() {
        ticks++;
    }

    String state() {
        return String.format(
                "%d ticks, %d quiet, %d chunks are missing, snow waits in %d, screen %s, overlay %s",
                ticks, quiet, missingChunks(), waiting, name(minecraft.screen), name(minecraft.getOverlay()));
    }

    private static String name(Object object) {
        return object == null ? "none" : object.getClass().getSimpleName();
    }

    // The world

    void step(String name, int seconds, Runnable begin, BooleanSupplier isDone) {
        added.add(new Step(name, seconds, begin, isDone));
    }

    /** @param time in client ticks, of which there are 20 in a second */
    void pause(String name, int time) {
        step(name, time / 20 + 60, () -> {}, () -> ticks > time);
    }

    /** Creates it, or stays in it if the last scene was there too. */
    void world(World wanted) {
        step("leave the last world", 120, () -> {
            if (world != wanted || !isInWorld()) {
                world = null;
                // Not in the middle of a tick, which still needs the world.
                minecraft.tell(this::leave);
            }
        }, () -> world == wanted || ticks > 1 && minecraft.level == null && minecraft.screen instanceof TitleScreen);
        step("create the world", 180, () -> {
            if (world == null) {
                create(wanted);
            }
        }, () -> {
            boolean isThere = isInWorld();
            world = isThere ? wanted : world;
            return isThere;
        });
    }

    private void leave() {
        if (minecraft.level != null) {
            minecraft.level.disconnect();
            minecraft.disconnect(new GenericMessageScreen(Component.empty()));
        }
        minecraft.setScreen(new TitleScreen());
    }

    private void create(World wanted) {
        minecraft.options.hideGui = true;
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        minecraft
                .createWorldOpenFlows()
                .createFreshLevel(
                        "pictures-" + wanted.name().toLowerCase(Locale.ROOT),
                        new LevelSettings(
                                "pictures", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(wanted.seed, wanted.hasStructures, false),
                        wanted.dimensions,
                        minecraft.screen);
    }

    private boolean isInWorld() {
        return minecraft.level != null
                && minecraft.player != null
                && minecraft.screen == null
                && minecraft.getOverlay() == null
                && minecraft.getSingleplayerServer() != null;
    }

    /** Does something on the server, which can take longer than a tick. */
    void server(String name, int seconds, Consumer<ServerLevel> task) {
        List<CompletableFuture<Void>> running = new ArrayList<>();
        step(name, seconds, () -> {
            MinecraftServer server = minecraft.getSingleplayerServer();
            running.add(server.submit(() -> task.accept(server.overworld())));
        }, () -> {
            if (!running.getFirst().isDone()) {
                return false;
            }
            running.getFirst().join();
            return true;
        });
    }

    /** As typed into the console of the server. @return what the command says, often a number of something */
    static int command(ServerLevel level, String command) {
        try {
            MinecraftServer server = level.getServer();
            return server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException(command + ": " + e.getMessage(), e);
        }
    }

    // Time and weather

    /** A day without any event, and with a clear sky. */
    void date(String season, int day, int time) {
        server("go to day " + day + " of " + season, 60, level -> {
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
            command(level, "raureif season set " + season + " " + day);
            command(level, "time set " + time);
            stopEvents(level);
            level.setWeatherParameters(20_000_000, 0, false, false);
        });
        settle();
    }

    private static void stopEvents(ServerLevel level) {
        try {
            command(level, "raureif event stop");
        } catch (IllegalStateException e) {
            // There is none, which is what this wants.
        }
    }

    /** Only the light changes. Villagers have no time to follow. */
    void time(int time) {
        server("wait until " + time, 60, level -> command(level, "time set " + time));
        pause("let the light follow", 20);
    }

    /** One of the events of Wetter, such as a blizzard. It lasts longer than any scene. */
    void event(String event) {
        server("let the sky go", 60, level -> {
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(true, level.getServer());
            level.setWeatherParameters(0, 0, false, false);
        });
        pause("wait for it", 20);
        server("start " + event, 60, level -> command(level, "raureif event start " + event));
        settle();
    }

    private void settle() {
        step("let everything follow", 300, () -> {}, () -> {
            if (ticks > EASING && !isSkipped) {
                isSkipped = true;
                WetterScene.skipFrost();
            }
            return isSnowDone() && ticks > EASING + 2 * QUIET;
        });
    }

    private boolean isSnowDone() {
        MinecraftServer server = minecraft.getSingleplayerServer();
        // If the server hangs, so does this, and then Watchdog ends the game.
        int now = server.submit(() -> WetterScene.chunksWaiting(server.overworld())).join();
        // Not every change is progress: while snow falls, some chunks come back.
        sameWaiting = now < waiting ? 0 : sameWaiting + 1;
        waiting = Math.min(now, waiting);
        return now == 0 || sameWaiting > NO_PROGRESS;
    }

    void showHoarfrost(boolean show) {
        step((show ? "show" : "hide") + " hoarfrost", 30, () -> WetterScene.showHoarfrost(show), () -> ticks > QUIET);
    }

    // The camera

    /**
     * Goes to a place, high above the ground, until all chunks around it are there.
     *
     * @param place on the server thread. Its height does not matter.
     */
    void place(String name, Function<ServerLevel, BlockPos> place) {
        server("find " + name, 180, level -> {
            BlockPos pos = place.apply(level);
            report.say("Place for " + name + ": " + pos.toShortString());
            level.getChunk(pos);
            int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) + 30;
            move(level, new View(new Vec3(pos.getX() + 0.5, height, pos.getZ() + 0.5), 0, 0, View.USUAL_FIELD));
        });
        step("load " + name, 180, () -> {}, () -> ticks > QUIET && missingChunks() == 0);
        // Snow in the new chunks has to follow the date too.
        step("let snow come to " + name, 180, () -> {}, () -> isSnowDone() && ticks > QUIET);
    }

    private static void move(ServerLevel level, View view) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayers().getFirst();
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(
                level, view.eye().x, view.eye().y - player.getEyeHeight(), view.eye().z, view.yaw(), view.pitch());
    }

    void camera(Supplier<View> next) {
        server("move the camera", 30, level -> {
            view = next.get();
            report.say("Camera at " + view);
            move(level, view);
        });
        drawn();
    }

    /**
     * Moves the camera to a view that somebody has chosen. The land is not exactly the same in each new world, so a search can find
     * another one each time.
     *
     * @param name of the scene
     * @param search other views, the best first. Only with -Pscout, which takes a picture of each.
     */
    void camera(String name, View chosen, Function<ClientLevel, List<View>> search) {
        if (isScouting) {
            step("look for good views", 150, () -> {
                List<View> found = search.apply(minecraft.level);
                for (int i = 0; i < found.size(); i++) {
                    int number = i;
                    camera(() -> found.get(number));
                    step("take view " + number, 30, () -> picture("scout/" + name + "-" + number), () -> true);
                }
            }, () -> true);
        }
        camera(() -> chosen);
    }

    /**
     * Waits until some walk through a part of the picture, but not for long.
     *
     * @param left where that part begins, from 0 to 1
     */
    void waitForVillagers(double left, double right) {
        step("wait for villagers", 60, () -> {}, () -> {
            boolean isLate = ticks > LONGEST_WALK;
            if (ticks % 10 != 0 && !isLate) {
                return false;
            }
            long count = StreamSupport.stream(minecraft.level.entitiesForRendering().spliterator(), false)
                    .filter(entity -> entity instanceof Villager && isInSight(entity, left, right))
                    .count();
            if (count >= 2 || isLate) {
                report.say("    " + count + " villagers are in sight");
                return true;
            }
            return false;
        });
    }

    private boolean isInSight(Entity entity, double left, double right) {
        double[] offset = view.offset(entity.getEyePosition());
        double[] point = view.lens().find(offset);
        double distance = View.vector(offset).length();
        if (point == null || point[0] < left || point[0] > right || point[1] < 0 || point[1] > 1 || distance > VILLAGER_SIGHT) {
            return false;
        }
        Rays.Hit hit = Rays.look(minecraft.level, view.eye(), View.vector(offset).normalize());
        return hit == null || hit.distance() > distance;
    }

    /** Waits until everything in sight is drawn. */
    void drawn() {
        step("draw it", 240, () -> {
            minecraft.options.fov().set(view.fieldOfView());
            minecraft.getToasts().clear();
        }, () -> {
            boolean isThere = isPlayerThere() && missingChunks() == 0;
            int leaves = WetterScene.leavesWaiting();
            quiet = isThere && minecraft.levelRenderer.hasRenderedAllSections() ? quiet + 1 : 0;
            if (quiet == QUIET && leaves > 0) {
                // Hoarfrost comes a few sections at a time, and the game cannot know of the others. Sodium draws those at once.
                report.say("    All is drawn, but hoarfrost still has to change in " + leaves + " sections");
            }
            settled = quiet > 0 && leaves == 0 ? settled + 1 : 0;
            if (isThere && leaves == 0 && settled < QUIET && ticks > RESTLESS) {
                report.say("Something changes all the time here");
                return true;
            }
            return settled >= QUIET;
        });
    }

    /** Whoever uses the computer meanwhile can turn the player or open a menu by accident. */
    private boolean isPlayerThere() {
        return minecraft.screen == null
                && minecraft.player.getEyePosition().distanceTo(view.eye()) < 0.05
                && Mth.degreesDifferenceAbs(minecraft.player.getYRot(), view.yaw()) < 0.1
                && Math.abs(minecraft.player.getXRot() - view.pitch()) < 0.1;
    }

    private int missingChunks() {
        if (minecraft.level == null || minecraft.player == null) {
            return -1;
        }
        int[] missing = {0};
        ChunkTrackingView.of(minecraft.player.chunkPosition(), minecraft.options.getEffectiveRenderDistance())
                .forEach(chunk -> missing[0] +=
                        minecraft.level.getChunkSource().getChunk(chunk.x, chunk.z, ChunkStatus.FULL, false) == null ? 1 : 0);
        return missing[0];
    }

    // The pictures

    /** A picture for the README. */
    void take(String name, Consumer<Shot> result) {
        take(name, true, result);
    }

    /** A picture that is only there to compare another one with it. */
    void takeToCompare(String name, Consumer<Shot> result) {
        take(name, false, result);
    }

    private void take(String name, boolean isPublished, Consumer<Shot> result) {
        step("take " + name, 60, () -> {
            if (hasShaders && !areShadersOn()) {
                throw new IllegalStateException("Iris does not use the shader pack. The log says why");
            }
            Picture picture = picture((isPublished ? "pictures/" : "compare/") + name);
            report.say(String.format(Locale.ROOT, "%s: one frame took %.0f ms", name, minecraft.getFrameTimeNs() / 1e6));
            List<String> problems = picture.problems(MOST_OF_ONE_COLOUR);
            if (!problems.isEmpty()) {
                throw new IllegalStateException(name + ": " + String.join(". ", problems));
            }
            if (isPublished) {
                report.publish(name, picture);
            }
            result.accept(new Shot(name, picture, view.places(minecraft.level, picture.width(), picture.height(), picture.width() / COLUMNS)));
        }, () -> true);
    }

    /** One picture for the top of the README, made of others. On a screen with twice as many pixels, also a large one. */
    void title(String name, Supplier<List<Picture>> slices) {
        step("put " + name + " together", 60, () -> {
            Picture title = Title.of(slices.get());
            if (title.width() == 2 * Title.WIDTH) {
                report.publish(name + "-large", title);
                title = title.half();
            }
            report.publish(name, title);
        }, () -> true);
    }

    /** If a shader pack does not work, Iris goes on without it. By reflection, because Iris is mostly not there. */
    private static boolean areShadersOn() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            return (boolean) api.getMethod("isShaderPackInUse").invoke(api.getMethod("getInstance").invoke(null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What the last frame has shown. @param name without the ending */
    Picture picture(String name) {
        try (NativeImage image = Screenshot.takeScreenshot(minecraft.getMainRenderTarget())) {
            image.writeToFile(report.file(name + ".png"));
            int[] colours = new int[image.getWidth() * image.getHeight()];
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int colour = image.getPixelRGBA(x, y); // in truth with red in the last byte
                    colours[y * image.getWidth() + x] = (colour & 255) << 16 | colour & 0xFF00 | colour >> 16 & 255;
                }
            }
            return new Picture(image.getWidth(), image.getHeight(), colours);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whether a picture shows what it is for. If not, the scene has failed. */
    void check(String name, Supplier<Findings> check) {
        step("check " + name, 60, () -> {
            Findings findings = check.get();
            findings.lines().forEach(line -> report.say("    " + line));
            if (!findings.problems().isEmpty() && !hasShaders) {
                throw new IllegalStateException(name + ": " + String.join("; ", findings.problems()));
            }
        }, () -> true);
    }

    /** Where the player is, so right after {@link #place} in the middle of that. */
    BlockPos playerPos() {
        return minecraft.player.blockPosition();
    }

    View view() {
        return view;
    }

    ClientLevel level() {
        return minecraft.level;
    }

    void say(String line) {
        report.say(line);
    }
}
