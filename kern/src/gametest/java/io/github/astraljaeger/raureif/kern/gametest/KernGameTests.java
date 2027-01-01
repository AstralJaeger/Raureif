package io.github.astraljaeger.raureif.kern.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.DayChangedEvent;
import io.github.astraljaeger.raureif.kern.api.LocalNumbers;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.kern.api.SeasonChangedEvent;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** All tests change the one world calendar, so each runs in its own batch. */
@GameTestHolder("raureif_kern")
@PrefixGameTestTemplate(false)
public final class KernGameTests {
    private static final String TEMPLATE = "empty";

    private KernGameTests() {}

    @GameTest(template = TEMPLATE, batch = "command")
    public static void commandSetsSeasonAndFiresEvents(GameTestHelper helper) {
        Runnable restore = rememberDate(helper);
        run(helper, "raureif season set spring 1");
        // The test world is kept between runs, so it may be in a later year. The command stays within the year.
        long year = ClimateApi.get().season(helper.getLevel()).year();
        int length = ClimateApi.get().season(helper.getLevel()).seasonLength();
        List<String> events = new ArrayList<>();
        Consumer<SeasonChangedEvent> onSeason = event -> events.add("season " + event.getCurrent().season());
        Consumer<DayChangedEvent> onDay = event -> events.add("day " + event.getCurrent().dayOfSeason());
        NeoForge.EVENT_BUS.addListener(SeasonChangedEvent.class, onSeason);
        NeoForge.EVENT_BUS.addListener(DayChangedEvent.class, onDay);
        try {
            run(helper, "raureif season set winter " + length);
            run(helper, "raureif season set winter " + (length + 1)); // rejected, must change nothing
        } finally {
            NeoForge.EVENT_BUS.unregister(onSeason);
            NeoForge.EVENT_BUS.unregister(onDay);
        }
        SeasonInfo info = ClimateApi.get().season(helper.getLevel());
        restore.run();
        helper.assertValueEqual(info, new SeasonInfo(Season.WINTER, length, length, 4 * length, year), "date");
        helper.assertValueEqual(events, List.of("season WINTER", "day " + length), "events");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "temperature")
    public static void seasonAndModifierChangeTemperature(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        ClimateApi climate = ClimateApi.get();
        helper.assertTrue(climate.hasSeasons(level), "the overworld has seasons");

        // The warmest and the coldest day of the year. If a season has an odd number of days, the day starts just
        // before the middle of the season.
        Runnable restore = rememberDate(helper);
        int length = climate.season(level).seasonLength();
        int middle = length / 2 + 1;
        double partOfYear = (middle - 1 - length / 2.0) / (4 * length);
        float difference = (float) (26 * Math.cos(2 * Math.PI * partOfYear));
        run(helper, "raureif season set summer " + middle);
        float summer = climate.temperature(level, pos);
        run(helper, "raureif season set winter " + middle);
        assertClose(helper, climate.temperature(level, pos), summer - difference, "winter");

        boolean[] active = {true};
        climate.registerModifier(
                ResourceLocation.fromNamespaceAndPath("raureif_kern", "gametest"),
                (modifierLevel, modifierPos) -> active[0] ? 7f : 0f);
        assertClose(helper, climate.temperature(level, pos), summer - difference + 7f, "winter with modifier");
        active[0] = false;
        restore.run();
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = "pause")
    public static void calendarPausesWithoutPlayers(GameTestHelper helper) {
        // The game test server has no players, so a day set by command must not move on.
        Runnable restore = rememberDate(helper);
        run(helper, "raureif season set fall 2");
        SeasonInfo before = ClimateApi.get().season(helper.getLevel());
        helper.runAfterDelay(40, () -> {
            SeasonInfo after = ClimateApi.get().season(helper.getLevel());
            restore.run();
            helper.assertValueEqual(after, before, "date");
            helper.succeed();
        });
    }

    /** With Kern alone, there is nothing for other players. Commands of other mods for them would still work. */
    @GameTest(template = TEMPLATE)
    public static void commandsAreOnlyForOperators(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        CommandDispatcher<CommandSourceStack> commands = new CommandDispatcher<>();
        EventHooks.onCommandRegister(
                commands,
                Commands.CommandSelection.DEDICATED,
                CommandBuildContext.simple(
                        server.registryAccess(), server.getWorldData().enabledFeatures()));
        CommandNode<CommandSourceStack> raureif = commands.getRoot().getChild("raureif");
        // In the run with all mods, there are more, and some of those are for every player.
        boolean alone = ModList.get().getMods().stream()
                        .filter(mod -> mod.getModId().startsWith("raureif_"))
                        .count()
                == 1;
        List<String> names =
                raureif.getChildren().stream().map(CommandNode::getName).sorted().toList();
        helper.assertTrue(alone ? names.equals(List.of("climate", "season")) : names.size() > 2, "commands " + names);
        for (int permission = 0; permission <= 4; permission++) {
            CommandSourceStack source = server.createCommandSourceStack().withPermission(permission);
            boolean operator = permission >= 2;
            helper.assertValueEqual(raureif.canUse(source), operator || !alone, "raureif, permission " + permission);
            for (String name : List.of("climate", "season")) {
                helper.assertValueEqual(
                        raureif.getChild(name).canUse(source), operator, name + ", permission " + permission);
            }
        }
        // Another mod adds a command for every player under the same name, as Wetter does.
        commands.register(Commands.literal("raureif").then(Commands.literal("for_everyone")));
        CommandSourceStack player = server.createCommandSourceStack().withPermission(0);
        helper.assertTrue(raureif.canUse(player), "raureif with a command for every player");
        helper.assertFalse(raureif.getChild("season").canUse(player), "season must stay closed");
        helper.succeed();
    }

    /** Only what somebody may use, and each line with a text of the mod that has the command. */
    @GameTest(template = TEMPLATE)
    public static void commandAloneListsTheOthers(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (int permission : new int[] {0, 4}) {
            List<Component> answers = new ArrayList<>();
            CommandSource listener = new CommandSource() {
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
                    return false;
                }

                @Override
                public boolean shouldInformAdmins() {
                    return false;
                }
            };
            CommandSourceStack source =
                    server.createCommandSourceStack().withSource(listener).withPermission(permission);
            List<String> names = server.getCommands().getDispatcher().getRoot().getChild("raureif").getChildren().stream()
                    .filter(branch -> branch.canUse(source))
                    .map(CommandNode::getName)
                    .sorted()
                    .toList();
            server.getCommands().performPrefixedCommand(source, "raureif");
            helper.assertValueEqual(answers.size(), names.isEmpty() ? 0 : names.size() + 1, "lines for permission " + permission);
            for (int i = 0; i < names.size(); i++) {
                String line = answers.get(i + 1).getString();
                helper.assertTrue(line.startsWith("/raureif " + names.get(i) + ": "), "line without a text: " + line);
            }
        }
        helper.succeed();
    }

    /** 1.5 or 1,5: the sign is a text, and the English one also works without Kern on the client. */
    @GameTest(template = TEMPLATE)
    public static void numbersFollowTheLanguage(GameTestHelper helper) {
        Map<Component, String> numbers = new LinkedHashMap<>();
        numbers.put(LocalNumbers.exactly(1.5, 1), "1.5");
        numbers.put(LocalNumbers.exactly(-3.24, 1), "-3.2");
        numbers.put(LocalNumbers.exactly(-0.4, 1), "-0.4");
        numbers.put(LocalNumbers.exactly(-0.04, 1), "0.0");
        numbers.put(LocalNumbers.exactly(20, 1), "20.0");
        numbers.put(LocalNumbers.exactly(Float.NaN, 1), "NaN");
        numbers.put(LocalNumbers.exactly(Float.NEGATIVE_INFINITY, 1), "-Infinity");
        numbers.put(LocalNumbers.atMost(20, 1), "20");
        numbers.put(LocalNumbers.atMost(0, 2), "0");
        numbers.put(LocalNumbers.atMost(0.25f, 2), "0.25");
        numbers.put(LocalNumbers.atMost(3.999, 2), "4");
        numbers.forEach((number, expected) -> {
            helper.assertValueEqual(number.getString(), expected, "English");
            if (number.getContents() instanceof TranslatableContents text) {
                helper.assertValueEqual(
                        String.format("%s,%s", text.getArgs()), expected.replace('.', ','), "with the text of another language");
            }
        });
        helper.succeed();
    }

    /** The command stays within the year, so this is exact. */
    private static Runnable rememberDate(GameTestHelper helper) {
        SeasonInfo date = ClimateApi.get().season(helper.getLevel());
        return () -> run(
                helper,
                "raureif season set " + date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason());
    }

    private static void assertClose(GameTestHelper helper, float actual, float expected, String name) {
        helper.assertTrue(Math.abs(actual - expected) < 0.01f, name + ": expected " + expected + ", got " + actual);
    }

    private static void run(GameTestHelper helper, String command) {
        var server = helper.getLevel().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }
}
