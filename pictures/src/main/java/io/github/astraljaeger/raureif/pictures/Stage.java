package io.github.astraljaeger.raureif.pictures;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.astraljaeger.raureif.wetter.platform.WetterScene;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;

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

    /** Ticks without clouds on a planned day. */
    private static final int CLEAR_HOURS = 4_000;

    /** Chunks at the edge can wait for neighbours that never come. In client ticks without any progress. */
    private static final int NO_PROGRESS = 300;

    /** Until villagers are in sight, in client ticks. */
    private static final int LONGEST_WALK = 800;

    /** One hardly sees a villager who is farther away, in blocks. */
    private static final int VILLAGER_SIGHT = 45;

    /** Places that are looked at in each line of a picture, however large it is. */
    private static final int COLUMNS = 160;

    private static final double MOST_OF_ONE_COLOUR = 0.8;

    private static final TooltipText NO_TOOLTIP = new TooltipText(List.of());

    /** Until a tooltip of Create has faded in, in client ticks. It takes 24 frames. */
    private static final int FADING = 160;

    /** Hundredths of a second from one picture of a film to the next. */
    private static final int FILM_DELAY = 8;

    private static final double FILM_TICKS = FILM_DELAY / 5.0;

    /** Ticks in a second while a film is taken, so that the processor has time to draw every picture of it. Nobody sees that in the film. */
    private static final int FILM_RATE = 5;

    private static final int USUAL_RATE = 20;

    private final Minecraft minecraft = Minecraft.getInstance();
    private final Report report;
    private final boolean isScouting;

    /** With shaders, limits for colours mean nothing. */
    private final boolean hasShaders = Boolean.getBoolean("raureif.pictures.shaders");

    private final List<Step> added = new ArrayList<>();

    private World world;
    private View view;

    /** The last one that was drawn. */
    private TooltipText tooltip = NO_TOOLTIP;

    /** The last picture with something over the world. */
    private Picture lastFlat;

    // Of the step that runs now

    /** Client ticks since it began. */
    private int ticks;

    private int quiet;
    private int settled;
    private int waiting;
    private int sameWaiting;
    private boolean isSkipped;

    /** The last pictures, or null if this step takes none. */
    private Deque<Picture> film;

    /** Dogs in sight, added up over all pictures that were taken. */
    private long dogsInSight;

    private int filmed;

    private int filmLength;
    private double nextPicture;

    /** When something has happened. */
    private int happened;

    Stage(Report report, boolean isScouting) {
        this.report = report;
        this.isScouting = isScouting;
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post event) -> film(ticks + event.getPartialTick().getGameTimeDeltaPartialTick(false)));
        // Those of items, and also those that Create shows with goggles.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderTooltipEvent.GatherComponents event) -> tooltip = new TooltipText(
                event.getTooltipElements().stream().flatMap(line -> line.left().stream()).map(FormattedText::getString).toList()));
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
        film = null;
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
            setGuiScale(0); // if the last scene has failed in a menu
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

    /** Waits until something is so on the server. */
    void waitFor(String name, int seconds, Predicate<ServerLevel> isSo) {
        step("wait for " + name, seconds, () -> {}, () -> {
            MinecraftServer server = minecraft.getSingleplayerServer();
            return ticks % 10 == 0 && server.submit(() -> isSo.test(server.overworld())).join();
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
            command(level, "tick rate " + USUAL_RATE); // if the last scene has failed in a film
            command(level, "raureif season set " + season + " " + day);
            command(level, "time set " + time);
            stopEvents(level);
            level.setWeatherParameters(20_000_000, 0, false, false);
        });
        settle();
    }

    /**
     * A day with the weather that Wetter has planned for it, so that something can be seen coming. A command keeps the sky clear for the
     * first hours.
     */
    void plannedDay(String season, int day, int time) {
        server("go to day " + day + " of " + season + ", with its weather", 60, level -> {
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(true, level.getServer());
            level.setWeatherParameters(CLEAR_HOURS, 0, false, false);
            command(level, "raureif season set " + season + " " + day);
            command(level, "time set " + time);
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

    private Stream<Cat> cats(List<String> names) {
        return StreamSupport.stream(minecraft.level.entitiesForRendering().spliterator(), false)
                .filter(entity -> entity instanceof Cat && entity.hasCustomName() && names.contains(entity.getCustomName().getString()))
                .map(Cat.class::cast);
    }

    /** Waits until all of them have found their place and lie there. */
    void waitForCats(List<String> names) {
        step("wait for " + String.join(" and ", names), 120, () -> {}, () -> cats(names).filter(Cat::isLying).count() == names.size());
        pause("let them curl up", 60);
    }

    /**
     * They lie at the fire, each in a block of its own, and one sees them.
     *
     * @param starts where they were at first, in the order of their names
     */
    Findings cats(List<String> names, List<BlockPos> starts, BlockPos fire) {
        Findings findings = new Findings();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            Cat cat = cats(List.of(name)).findFirst().orElseThrow(() -> new IllegalStateException(name + " is not there"));
            findings.atLeast(name + " lies", cat.isLying() ? 1 : 0, 1)
                    .atLeast(name + " is in the picture", isInSight(cat, 0.1, 0.9) ? 1 : 0, 1)
                    .atMost("blocks from " + name + " to the fire", cat.blockPosition().distManhattan(fire), 1)
                    .atLeast("blocks that " + name + " has walked", cat.blockPosition().distManhattan(starts.get(i)), 2);
        }
        return findings
                .atLeast("places where they lie", cats(names).map(Entity::blockPosition).distinct().count(), names.size())
                .atLeast("strength of the snowfall", minecraft.level.getRainLevel(1), 0.9);
    }

    /** Where a cat is in the last picture. */
    Picture.Part part(String name) {
        Cat cat = cats(List.of(name)).findFirst().orElseThrow(() -> new IllegalStateException(name + " is not there"));
        AABB box = cat.getBoundingBox();
        double left = 1;
        double top = 1;
        double right = 0;
        double bottom = 0;
        for (int corner = 0; corner < 8; corner++) {
            double[] point = view.lens().find(view.offset(new Vec3(
                    (corner & 1) == 0 ? box.minX : box.maxX,
                    (corner & 2) == 0 ? box.minY : box.maxY,
                    (corner & 4) == 0 ? box.minZ : box.maxZ)));
            left = Math.min(left, point[0]);
            top = Math.min(top, point[1]);
            right = Math.max(right, point[0]);
            bottom = Math.max(bottom, point[1]);
        }
        int width = minecraft.getMainRenderTarget().width;
        int height = minecraft.getMainRenderTarget().height;
        return new Picture.Part(
                (int) Math.max(0, left * width),
                (int) Math.max(0, top * height),
                (int) Math.min(width, right * width),
                (int) Math.min(height, bottom * height));
    }

    Stream<Wolf> dogsInSight() {
        return StreamSupport.stream(minecraft.level.entitiesForRendering().spliterator(), false)
                .filter(Wolf.class::isInstance)
                .map(Wolf.class::cast)
                .filter(dog -> isInSight(dog, 0.05, 0.95));
    }

    /** While the last film was taken. */
    Findings dogs(double least) {
        return new Findings().atLeast("dogs in the picture on average", (double) dogsInSight / filmed, least);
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
            minecraft.options.hideGui = true;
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

    /**
     * A moving picture of what leads to something, half as wide and high as the others.
     *
     * @param seconds how long it is
     * @param happens what it waits for
     * @param after seconds that it goes on then
     */
    void film(String name, double seconds, BooleanSupplier happens, double after, Consumer<List<Picture>> result) {
        server("slow down", 30, level -> command(level, "tick rate " + FILM_RATE));
        step("film " + name, 300, () -> {
            film = new ArrayDeque<>();
            filmLength = (int) (seconds * 100 / FILM_DELAY);
            nextPicture = 0;
            happened = 0;
            dogsInSight = 0;
            filmed = 0;
        }, () -> {
            if (happened == 0 && happens.getAsBoolean()) {
                happened = ticks;
            }
            if (happened == 0 || ticks < happened + after * USUAL_RATE || film.size() < filmLength) {
                return false;
            }
            List<Picture> pictures = List.copyOf(film);
            film = null;
            report.publishFilm(name, pictures, FILM_DELAY);
            result.accept(pictures);
            return true;
        });
        server("go on as usual", 30, level -> command(level, "tick rate " + USUAL_RATE));
    }

    /** @param now in ticks, also between two of them */
    private void film(double now) {
        if (film == null || now < nextPicture) {
            return;
        }
        nextPicture += FILM_TICKS;
        film.add(lastFrame().half());
        filmed++;
        dogsInSight += dogsInSight().count();
        if (film.size() > filmLength) {
            film.removeFirst();
        }
    }

    // Tooltips

    /** Everything that a player sees around the picture, until the camera moves again. */
    void showHud() {
        step("show what is around the picture", 30, () -> minecraft.options.hideGui = false, () -> true);
    }

    /** Waits until there is one, and until it can be read well. */
    void waitForTooltip() {
        step("wait for the tooltip", 60, () -> tooltip = NO_TOOLTIP, () -> {
            minecraft.getToasts().clear();
            minecraft.gui.getChat().clearMessages(false);
            return !tooltip.lines().isEmpty() && ticks > FADING;
        });
    }

    /** Puts the mouse on a slot of the open screen, and waits for the tooltip of what is in it. */
    void pointAt(int slot) {
        step("point at slot " + slot, 30, () -> {}, () -> {
            AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) minecraft.screen;
            Slot place = screen.getMenu().getSlot(slot);
            double scale = (double) minecraft.getWindow().getScreenWidth() / minecraft.getWindow().getGuiScaledWidth();
            // Not with the real mouse, because that only works in a window with the focus.
            setMouse("xpos", (screen.getGuiLeft() + place.x + 8) * scale);
            setMouse("ypos", (screen.getGuiTop() + place.y + 8) * scale);
            if (ticks == QUIET / 2) {
                tooltip = NO_TOOLTIP; // that of the last slot
            }
            return screen.getSlotUnderMouse() == place && !tooltip.lines().isEmpty() && ticks > QUIET;
        });
    }

    private void setMouse(String field, double value) {
        ObfuscationReflectionHelper.setPrivateValue(MouseHandler.class, minecraft.mouseHandler, value, field);
    }

    void sayTooltip() {
        step("read the tooltip", 30, () -> tooltip.lines().forEach(line -> report.say("    " + line.strip())), () -> true);
    }

    /** @param texts keys of a language file, or texts that are the same in all languages */
    void checkTooltip(List<String> texts) {
        step("check the tooltip", 30, () -> {
            List<String> missing = texts.stream()
                    .filter(text -> !tooltip.says(Language.getInstance().getOrDefault(text)))
                    .toList();
            if (!missing.isEmpty()) {
                throw new IllegalStateException("The tooltip does not say " + missing);
            }
        }, () -> true);
    }

    /** @param colour that much of its text has, and nothing else in the picture */
    void takeTooltip(String name, int colour) {
        takeFlat(name, picture -> Checks.text(picture, colour));
    }

    /** A number on a block, as in the value boxes of Create. @param place its middle */
    Findings label(Vec3 place) {
        return Checks.label(lastFlat, view.lens().find(view.offset(place)));
    }

    // Screens

    /** Opens the screen of a block, as a right click does. The camera must be close to it. */
    void open(String name, Function<ServerLevel, BlockPos> block) {
        server("click on " + name, 30, level -> {
            BlockPos pos = block.apply(level);
            ServerPlayer player = level.getServer().getPlayerList().getPlayers().getFirst();
            level.getBlockState(pos).useWithoutItem(level, player, new BlockHitResult(pos.getCenter(), Direction.UP, pos, false));
        });
        // Its numbers arrive a little later than the screen.
        step("wait for the screen of " + name, 30, () -> {}, () -> {
            minecraft.getToasts().clear();
            // The game puts it in the middle, where it would open a hint or light up a slot.
            setMouse("xpos", 0);
            setMouse("ypos", 0);
            return minecraft.screen != null && ticks > QUIET;
        });
    }

    /** A picture of the open screen, with what is behind it. */
    void takeScreen(String name) {
        takeFlat(name, Checks::window);
    }

    /** Something lies over the world, so nobody asks which blocks are where. */
    private void takeFlat(String name, Function<Picture, Findings> check) {
        step("take " + name, 60, () -> {
            Picture picture = picture("pictures/" + name);
            List<String> problems = new ArrayList<>(picture.problems(MOST_OF_ONE_COLOUR));
            problems.addAll(check.apply(picture).problems());
            if (!problems.isEmpty()) {
                throw new IllegalStateException(name + ": " + String.join(". ", problems));
            }
            report.publish(name, picture);
            lastFlat = picture;
        }, () -> true);
    }

    // Menus for the guide

    /** How large a pixel of the game is in them. */
    private static final int MENU_PIXEL = 2;

    /** Rows of a menu of the game above the items of the player. The feet of the armour stand in a smithing table are the lowest. */
    private static final int UPPER_PART = 80;

    /** Rows at the bottom of such a menu, below all slots. */
    private static final int LOWER_EDGE = 6;

    /** Everything on the screen has this size from now on. 0 is what the game would choose. */
    void guiScale(int scale) {
        step("make the screen " + scale + " times as large", 30, () -> setGuiScale(scale), () -> ticks > QUIET);
    }

    private void setGuiScale(int scale) {
        minecraft.options.guiScale().set(scale);
        minecraft.resizeDisplay();
    }

    void menuScale() {
        guiScale(MENU_PIXEL);
    }

    /** What is missing in the game would be pink and black. */
    private Picture cutMenu(String name, Picture all, Picture.Area window) {
        Picture menu = all.cut(window);
        List<String> problems = menu.problems(MOST_OF_ONE_COLOUR);
        if (!problems.isEmpty()) {
            throw new IllegalStateException(name + ": " + String.join(". ", problems));
        }
        return menu;
    }

    /** The open menu of the game without the items of the player, which are empty and would only need room. */
    void takeUpperPart(String name) {
        step("take " + name, 30, () -> {
            Picture all = picture("menus/" + name);
            Picture menu = cutMenu(name, all, all.window(MENU_PIXEL));
            report.publishMenu(name, menu.cut(new Picture.Area(0, 0, menu.width(), UPPER_PART * MENU_PIXEL))
                    .above(menu.cut(
                            new Picture.Area(0, menu.height() - LOWER_EDGE * MENU_PIXEL, menu.width(), LOWER_EDGE * MENU_PIXEL))));
        }, () -> true);
    }

    /**
     * The open menu with a number at each of its parts, where they really are.
     *
     * @param parts keys of their texts, in the order of the list in the guide. {@link #SLOT} is the first slot.
     */
    void takeWithNumbers(String name, List<String> parts) {
        step("take " + name, 30, () -> {
            Picture all = picture("menus/" + name);
            Picture.Area window = all.window(MENU_PIXEL);
            List<Numbers.Part> places = parts.stream().map(part -> place(part, window)).toList();
            report.publishMenu(name, Numbers.on(cutMenu(name, all, window), places, MENU_PIXEL));
        }, () -> true);
    }

    static final String SLOT = "slot";

    private Numbers.Part place(String part, Picture.Area window) {
        int x;
        int y;
        int height;
        if (part.equals(SLOT)) {
            AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) minecraft.screen;
            Slot slot = screen.getMenu().getSlot(0);
            x = screen.getGuiLeft() + slot.x - 1;
            y = screen.getGuiTop() + slot.y - 1;
            height = 18;
        } else {
            AbstractWidget widget = ScreenReader.widget(minecraft.screen, part);
            x = widget.getX();
            y = widget.getY();
            height = widget.getHeight();
        }
        return new Numbers.Part(x * MENU_PIXEL - window.x(), y * MENU_PIXEL - window.y(), height * MENU_PIXEL);
    }

    /** Waits until the open menu has something in a slot. It loses its word "Inventory", which has no place in {@link #takeUpperPart}. */
    void waitForItem(int slot) {
        step("wait for an item", 30, () -> ObfuscationReflectionHelper.setPrivateValue(
                AbstractContainerScreen.class, (AbstractContainerScreen<?>) minecraft.screen, -100, "inventoryLabelY"), () -> {
            minecraft.getToasts().clear();
            return minecraft.screen instanceof AbstractContainerScreen<?> screen
                    && screen.getMenu().getSlot(slot).hasItem()
                    && ticks > QUIET / 2; // some ticks have no frame
        });
    }

    /** Waits until the open screen says something. @param key of the text in the language file */
    void waitForText(String key) {
        step("read " + key, 30, () -> {}, () -> ScreenReader.keys(minecraft.screen).contains(key));
    }

    /** Goes once through the open screen with Tab, as somebody without a mouse, and notes what the narrator says. */
    void readWithKeyboard(List<String> keys) {
        step("go through the screen with Tab", 30, () -> {
            List<ScreenReader.Stop> stops = ScreenReader.walk(minecraft.screen);
            stops.forEach(stop -> report.say("    Tab: " + stop.says()));
            List<String> silent = stops.stream().filter(stop -> stop.says().isBlank()).map(ScreenReader.Stop::key).toList();
            List<String> missing = new ArrayList<>(keys);
            missing.removeAll(stops.stream().map(ScreenReader.Stop::key).toList());
            if (!missing.isEmpty() || !silent.isEmpty()) {
                throw new IllegalStateException("Tab does not reach " + missing + ", and nobody hears " + silent);
            }
        }, () -> true);
    }

    /** Goes to a picture with Tab, so that its hint is open. @param text the key of something that the narrator has to read there */
    void hintWithKeyboard(String key, String text) {
        step("go to " + key + " with Tab", 30, () -> {
            String says = ScreenReader.focus(minecraft.screen, key);
            report.say("    Hint: " + says);
            if (!new TooltipText(List.of(says)).says(Language.getInstance().getOrDefault(text))) {
                throw new IllegalStateException("The hint does not say " + text);
            }
        }, () -> ticks > QUIET); // a hint is not in the first frame, and some ticks have no frame
    }

    /** Goes to a button with Tab, and presses Enter. @param text on the button */
    void pressWithKeyboard(String text) {
        step("press " + text + " with Enter", 30, () -> ScreenReader.press(minecraft.screen, text), () -> true);
    }

    /** What the screen shows now, for the report. */
    void sayScreen() {
        step("read the screen", 30, () -> ScreenReader.texts(minecraft.screen).forEach(text -> report.say("    " + text)), () -> true);
    }

    /** The first number in a text of the open screen, or NaN. */
    double screenNumber(String key) {
        return ScreenReader.number(minecraft.screen, key);
    }

    void closeScreen() {
        step("close the screen", 30, () -> minecraft.player.closeContainer(), () -> minecraft.screen == null);
    }

    /** One picture made of others, without shaders. The one in the README comes from {@link MixedTitle}. */
    void title(String name, Supplier<List<Picture>> slices) {
        step("put " + name + " together", 60, () -> report.publish(name, Title.of(slices.get())), () -> true);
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
            return picture(image);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private Picture lastFrame() {
        try (NativeImage image = Screenshot.takeScreenshot(minecraft.getMainRenderTarget())) {
            return picture(image);
        }
    }

    private static Picture picture(NativeImage image) {
        int[] colours = new int[image.getWidth() * image.getHeight()];
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int colour = image.getPixelRGBA(x, y); // in truth with red in the last byte
                colours[y * image.getWidth() + x] = (colour & 255) << 16 | colour & 0xFF00 | colour >> 16 & 255;
            }
        }
        return new Picture(image.getWidth(), image.getHeight(), colours);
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
