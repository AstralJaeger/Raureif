package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.server.command.CommandHelper;

/** Each test runs within one tick and undoes its changes through {@link Session}. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class GrowthCommandGameTests {
    private static final String TEMPLATE = "empty";
    private static final String PREFIX = "commands.raureif_wetter.growth.";
    private static final Component CROPS = Component.translatable(PREFIX + "crops");

    private GrowthCommandGameTests() {}

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void everyPlayerCanAskForGrowthAndWaterButNothingElse(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            CommandDispatcher<CommandSourceStack> commands =
                    session.level.getServer().getCommands().getDispatcher();
            CommandSourceStack operator = session.source(2);
            helper.assertValueEqual(
                    suggestions(commands, operator), List.of("climate", "event", "growth", "season", "water"), "for operators");
            for (int permission : new int[] {0, 1}) {
                CommandSourceStack player = session.source(permission);
                helper.assertValueEqual(suggestions(commands, player), List.of("growth", "water"), "for permission " + permission);
                helper.assertTrue(isAllowed(commands, "raureif growth", player), "growth for permission " + permission);
                helper.assertTrue(isAllowed(commands, "raureif water", player), "water for permission " + permission);
                for (String command : List.of(
                        "raureif season",
                        "raureif season set winter 5",
                        "raureif climate",
                        "raureif climate ~ ~ ~",
                        "raureif event",
                        "raureif event start hail",
                        "raureif event stop",
                        "raureif event preview hail")) {
                    // Not run, because some of these would also fail for other reasons.
                    helper.assertFalse(isComplete(commands, command, player), command + " for permission " + permission);
                    helper.assertTrue(isComplete(commands, command, operator), command + " for operators");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void tellsWhatHelps(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos roof = session.pos.above(5);
            BlockPos heat = session.pos.east(3);

            session.setClimate("winter", -13);
            session.assertAnswer(0, here("0.0", "-13"), options("0.0", "0.0", "1.0"), text("advice.heated_roof"));
            session.set(heat, Blocks.CAMPFIRE.defaultBlockState());
            session.assertAnswer(0, here("0.0", "-13"), options("0.0", "0.0", "1.0"), text("advice.heated_roof"));
            session.set(roof, Blocks.GLASS.defaultBlockState());
            session.assertAnswer(100, here("1.0", "-13"), options("0.0", "0.0", "1.0"), text("advice.good"));

            session.setClimate("winter", 0);
            session.set(heat, Blocks.AIR.defaultBlockState());
            session.assertAnswer(56, here("0.6", "0"), options("0.0", "0.6", "1.0"), text("advice.faster_with_heat"));
            session.set(roof, Blocks.AIR.defaultBlockState());
            session.assertAnswer(0, here("0.0", "0"), options("0.0", "0.6", "1.0"), text("advice.roof"));
            // Just below zero, which must not be shown as "-0".
            session.setClimate("winter", -0.2f);
            session.assertAnswer(0, here("0.0", "0"), options("0.0", "0.5", "1.0"), text("advice.roof"));

            session.setClimate("summer", 48);
            session.assertAnswer(0, here("0.0", "48"), options("0.0", "0.6", "0.6"), text("advice.shade"));
            session.set(roof, Blocks.GLASS.defaultBlockState());
            session.assertAnswer(63, here("0.6", "48"), options("0.0", "0.6", "0.6"), text("advice.best"));
            session.setClimate("summer", 80);
            session.assertAnswer(0, here("0.0", "80"), options("0.0", "0.0", "0.0"), text("advice.hopeless"));
            session.set(roof, Blocks.AIR.defaultBlockState());

            session.setClimate("spring", 12);
            session.assertAnswer(180, here("1.8", "12"), options("1.8", "1.8", "1.8"), text("advice.good"));
            session.setClimate("summer", 24);
            session.assertAnswer(100, here("1.0", "24"), options("1.0", "1.0", "1.0"), text("advice.good"));
            session.setClimate("fall", 24);
            session.assertAnswer(80, here("0.8", "24"), options("0.8", "1.0", "1.0"), text("advice.faster_with_roof"));
            // It does grow, so it must not say 0.0.
            session.setClimate("winter", 6.05f);
            session.assertAnswer(2, here("0.1", "6"), options("0.1", "1.0", "1.0"), text("advice.faster_with_roof"));
        }
        helper.succeed();
    }

    /** In the tests, yellow glass is greenhouse glass. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void knowsDevicesAndGreenhouseGlass(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            BlockPos roof = session.pos.above(5);
            BlockPos device = session.pos.east(12);
            session.device(device, ClimateSource.warm(12), ClimateSource.cold(12));
            session.set(roof, Blocks.GLASS.defaultBlockState());
            session.setClimate("winter", -13);
            session.assertAnswer(100, here("1.0", "-13"), options("0.0", "0.0", "1.0"), text("advice.good"));
            session.setClimate("summer", 80);
            session.assertAnswer(100, here("1.0", "80"), options("0.0", "0.0", "0.0"), text("advice.good"));
            session.set(roof, Blocks.YELLOW_STAINED_GLASS.defaultBlockState());
            session.assertAnswer(150, here("1.5", "80"), options("0.0", "0.0", "0.0"), text("advice.good"));
            session.setClimate("winter", -13);
            session.assertAnswer(150, here("1.5", "-13"), options("0.0", "0.0", "1.5"), text("advice.good"));
            session.device(device);
            session.assertAnswer(0, here("0.0", "-13"), options("0.0", "0.0", "1.5"), text("advice.heated_roof"));
        }
        helper.succeed();
    }

    /** The advice must fit what is already there. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void plantsWithTheirOwnSpeedGetTrueAdvice(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Component poppy = Blocks.POPPY.getName();
            session.set(session.pos, Blocks.POPPY.defaultBlockState()); // half as fast, in the data map
            session.setClimate("winter", 0);
            session.set(session.pos.above(5), Blocks.GLASS.defaultBlockState());
            session.assertAnswer(
                    28, text("here", poppy, number("0.3"), 0), options("0.0", "0.3", "0.5"), text("advice.faster_with_heat"));
            // Three times as fast. It could still grow much faster, although it is faster than wheat already.
            Component orchid = Blocks.BLUE_ORCHID.getName();
            session.set(session.pos, Blocks.BLUE_ORCHID.defaultBlockState());
            session.assertAnswer(
                    169, text("here", orchid, number("1.7"), 0), options("0.0", "1.7", "3.0"), text("advice.faster_with_heat"));
            session.set(session.pos.east(3), Blocks.CAMPFIRE.defaultBlockState());
            session.assertAnswer(
                    300, text("here", orchid, number("3.0"), 0), options("0.0", "1.7", "3.0"), text("advice.good"));
            session.set(session.pos, Blocks.POPPY.defaultBlockState());
            session.assertAnswer(
                    50, text("here", poppy, number("0.5"), 0), options("0.0", "0.3", "0.5"), text("advice.good"));
            session.setClimate("summer", 24);
            session.assertAnswer(
                    50, text("here", poppy, number("0.5"), 24), options("0.5", "0.5", "0.5"), text("advice.good"));
            session.set(session.pos, Blocks.DANDELION.defaultBlockState()); // speed 0
            for (float temperature : new float[] {0, 24, 60}) {
                session.setClimate("summer", temperature);
                session.assertAnswer(0, text("never", Blocks.DANDELION.getName()));
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void showsTheTemperatureByDayAlsoAtNight(GameTestHelper helper) {
        long time = helper.getLevel().getDayTime();
        try (Session session = new Session(helper)) {
            session.restore.push(() -> KernCalendar.setDayTime(session.level, time));
            KernCalendar.setDayTime(session.level, 18_000);
            session.setClimate("summer", 8);
            session.assertAnswer(75, here("0.8", "8"), options("0.8", "1.0", "1.0"), text("advice.faster_with_roof"));
        }
        helper.succeed();
    }

    /** Only possible with another command around it. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void neverLoadsChunks(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            CommandDispatcher<CommandSourceStack> commands =
                    session.level.getServer().getCommands().getDispatcher();
            BlockPos far = session.pos.offset(200_000, 0, 0);
            ChunkPos chunk = new ChunkPos(far);
            helper.assertFalse(session.level.hasChunk(chunk.x, chunk.z), "must not be loaded before");
            session.feet = Vec3.atBottomCenterOf(far);
            helper.assertFalse(isAllowed(commands, "raureif growth", session.source(0)), "answer without the chunk");
            helper.assertFalse(session.level.hasChunk(chunk.x, chunk.z), "must not be loaded afterwards");
        }
        helper.succeed();
    }

    /** Standing on farmland or mud, the feet are inside of the block. The plant above it counts, not the ground. */
    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void plantAtTheFeetCounts(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setClimate("winter", -10);
            session.set(session.pos, Blocks.DEAD_BUSH.defaultBlockState());
            for (Block ground : List.of(Blocks.FARMLAND, Blocks.MUD, Blocks.SOUL_SAND, Blocks.DIRT)) {
                BlockState state = ground.defaultBlockState();
                session.set(session.pos.below(), state);
                double top = state.getCollisionShape(session.level, session.pos.below()).max(Direction.Axis.Y);
                session.feet = Vec3.atBottomCenterOf(session.pos.below()).add(0, top, 0);
                session.assertAnswer(0, text("exempt", Blocks.DEAD_BUSH.getName()));
            }
            session.set(session.pos, Blocks.DEAD_BUSH.defaultBlockState());
            session.assertAnswer(0, text("exempt", Blocks.DEAD_BUSH.getName()));
            session.set(session.pos, Blocks.FERN.defaultBlockState());
            session.assertAnswer(
                    75,
                    text("here", Blocks.FERN.getName(), number("0.8"), -10),
                    options("0.8", "1.0", "1.0"),
                    text("advice.faster_with_roof"));
            // Neither has temperatures of its own, or is no crop.
            for (Block other : List.of(Blocks.WHEAT, Blocks.FLOWERING_AZALEA, Blocks.AIR)) {
                session.set(session.pos, other.defaultBlockState());
                session.assertAnswer(0, here("0.0", "-10"), options("0.0", "0.0", "1.0"), text("advice.heated_roof"));
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, skyAccess = true)
    public static void saysWhenNothingIsNeeded(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setClimate("winter", -30);
            ServerLevel overworld = session.level;
            for (var dimension : List.of(Level.NETHER, Level.END)) {
                session.where = overworld.getServer().getLevel(dimension);
                session.where.getChunkAt(session.pos); // as if a player were there
                session.assertAnswer(100, text("no_seasons", CROPS, number("1.0")));
            }
            session.where = overworld;
            session.override(WetterConfig.GROWTH, false);
            session.assertAnswer(0, text("switched_off"));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void allTextsExist(GameTestHelper helper) throws IOException {
        List<String> keys = List.of(
                "crops", "here", "watered", "options", "advice.good", "advice.best", "advice.roof", "advice.heated_roof",
                "advice.shade", "advice.hopeless", "advice.faster_with_roof", "advice.faster_with_heat",
                "advice.wet_farmland", "exempt", "never",
                "no_seasons", "switched_off");
        for (String language : List.of("en_us", "de_de")) {
            try (InputStreamReader reader = new InputStreamReader(
                    WetterMod.class.getResourceAsStream("/assets/raureif_wetter/lang/" + language + ".json"),
                    StandardCharsets.UTF_8)) {
                JsonObject texts = JsonParser.parseReader(reader).getAsJsonObject();
                Set<String> found = new TreeSet<>();
                texts.keySet().stream()
                        .filter(key -> key.startsWith(PREFIX))
                        .forEach(key -> found.add(key.substring(PREFIX.length())));
                helper.assertValueEqual(found, new TreeSet<>(keys), "texts in " + language);
                for (String remedy : List.of("roof", "heated_roof", "shade", "hopeless")) {
                    helper.assertTrue(
                            texts.has("message.raureif_wetter.crop." + remedy), "message " + remedy + " in " + language);
                }
            }
        }
        helper.succeed();
    }

    /**
     * Completes with the tree of commands that the game sends to a player with these permissions. A client only knows
     * this tree, and the server itself does not look at permissions when it completes a command.
     */
    private static List<String> suggestions(CommandDispatcher<CommandSourceStack> all, CommandSourceStack source) {
        RootCommandNode<SharedSuggestionProvider> sent = new RootCommandNode<>();
        CommandHelper.mergeCommandNode(
                all.getRoot(),
                sent,
                new HashMap<>(Map.of(all.getRoot(), sent)),
                source,
                context -> 0,
                suggestions -> null);
        CommandDispatcher<SharedSuggestionProvider> commands = new CommandDispatcher<>(sent);
        return commands.getCompletionSuggestions(commands.parse("raureif ", source)).join().getList().stream()
                .map(Suggestion::getText)
                .filter(name -> !Set.of("warmth", "air", "biomes", "aging").contains(name)) // of other mods, in the run with all of them
                .sorted()
                .toList();
    }

    /** Whether the game finds a command in the text that this source may use. */
    private static boolean isComplete(
            CommandDispatcher<CommandSourceStack> commands, String command, CommandSourceStack source) {
        ParseResults<CommandSourceStack> result = commands.parse(command, source);
        return !result.getReader().canRead() && result.getContext().getLastChild().getCommand() != null;
    }

    private static boolean isAllowed(
            CommandDispatcher<CommandSourceStack> commands, String command, CommandSourceStack source) {
        try {
            commands.execute(command, source.withSuppressedOutput());
            return true;
        } catch (CommandSyntaxException e) {
            return false;
        }
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(PREFIX + key, arguments);
    }

    private static Component here(String speed, String temperature) {
        return text("here", CROPS, number(speed), Integer.parseInt(temperature));
    }

    private static Component options(String open, String roof, String heated) {
        return text("options", number(open), number(roof), number(heated));
    }

    private static Component number(String text) {
        return LocalNumbers.exactly(Double.parseDouble(text), 1);
    }

    /** A place under the open sky, with default settings and 36 days per season whatever the config files say. */
    private static final class Session implements AutoCloseable {
        private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        private final GameTestHelper helper;
        private final ServerLevel level;
        private final BlockPos pos;
        private final Deque<Runnable> restore = new ArrayDeque<>();

        /** Where the command is run. */
        private ServerLevel where;

        private Vec3 feet;

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            where = level;
            pos = helper.absolutePos(BlockPos.ZERO).atY(150);
            feet = Vec3.atBottomCenterOf(pos);
            restore.push(KernCalendar.rememberDay(level));
            restore.push(() -> TestClimate.fix(null));
            override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
            override(WetterConfig.GROWTH, WetterConfig.GROWTH.getDefault());
        }

        <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        /** The middle of a season, and an exact temperature by day. */
        void setClimate(String season, float celsius) {
            level.getServer()
                    .getCommands()
                    .performPrefixedCommand(
                            level.getServer().createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set " + season + " 19");
            TestClimate.fix(celsius);
        }

        void device(BlockPos at, ClimateSource... sources) {
            restore.push(() -> ClimateApi.get().setSources(level, at));
            ClimateApi.get().setSources(level, at, sources);
        }

        void set(BlockPos target, BlockState state) {
            BlockState previous = level.getBlockState(target);
            restore.push(() -> level.setBlock(target, previous, FLAGS));
            level.setBlock(target, state, FLAGS);
        }

        CommandSourceStack source(int permission) {
            return level.getServer()
                    .createCommandSourceStack()
                    .withLevel(where)
                    .withPosition(feet)
                    .withPermission(permission);
        }

        void assertAnswer(int result, Component... expected) {
            List<Component> answers = new ArrayList<>();
            CommandSource output = new CommandSource() {
                @Override
                public void sendSystemMessage(Component message) {
                    answers.add(message);
                }

                @Override
                public boolean acceptsSuccess() {
                    return true;
                }

                @Override
                public boolean acceptsFailure() {
                    return true;
                }

                @Override
                public boolean shouldInformAdmins() {
                    return false;
                }
            };
            int[] actual = {-1};
            level.getServer()
                    .getCommands()
                    .performPrefixedCommand(
                            source(0).withSource(output).withCallback((success, value) -> actual[0] = value),
                            "raureif growth");
            helper.assertValueEqual(
                    answers.stream().map(Session::describe).toList(),
                    Arrays.stream(expected).map(Session::describe).toList(),
                    "answer");
            helper.assertValueEqual(actual[0], result, "result");
        }

        /** Without a language, so that the keys are compared. */
        private static String describe(Object message) {
            return message instanceof Component component && component.getContents() instanceof TranslatableContents text
                    ? text.getKey()
                            + Arrays.stream(text.getArgs()).map(Session::describe).toList()
                    : String.valueOf(message);
        }

        @Override
        public void close() {
            TestChunks.removeLamps(helper, pos.offset(-8, -8, -8), pos.offset(8, 8, 8));
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }
    }
}
