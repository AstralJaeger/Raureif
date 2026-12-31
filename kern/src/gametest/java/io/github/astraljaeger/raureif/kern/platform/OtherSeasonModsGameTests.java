package io.github.astraljaeger.raureif.kern.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.DayChangedEvent;
import io.github.astraljaeger.raureif.kern.domain.CalendarDate;
import io.github.astraljaeger.raureif.kern.domain.Season;
import io.github.astraljaeger.raureif.kern.domain.WorldCalendar;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.i18n.FMLTranslations;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * The other mods are not installed here, so the tests only pretend that they are. Each test runs within one tick and
 * undoes its changes through {@link Session}.
 */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class OtherSeasonModsGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "other_season_mods";

    /** Modifiers cannot be removed, so this one is only registered once, even if the test runs again. */
    private static boolean modifierRegistered;

    private static int modifierCalls;

    private OtherSeasonModsGameTests() {}

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void onlyListedModsAreRecognised(GameTestHelper helper) {
        List<String> listed = List.of("sereneseasons", "homeostaticseasons", "eclipticseasons");
        for (String id : listed) {
            helper.assertValueEqual(OtherSeasonMods.find(id::equals), List.of(id), "only " + id);
        }
        helper.assertValueEqual(OtherSeasonMods.find(id -> true), listed, "all of them");
        // An addon that needs Serene Seasons anyway, a mod without seasons, and Kern itself.
        List<String> others = List.of("sereneseasonsplus", "homeostatic", KernMod.ID);
        helper.assertValueEqual(OtherSeasonMods.find(others::contains), List.of(), "similar mods");
        helper.assertTrue(ClimateApi.get().isActive(), "Raureif must be active without another season mod");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void apiIsNeutralWhileOff(GameTestHelper helper) {
        ClimateApi climate = ClimateApi.get();
        ServerLevel level = helper.getLevel();
        ServerLevel nether = level.getServer().getLevel(Level.NETHER);
        BlockPos pos = helper.absolutePos(BlockPos.ZERO);
        try (Session session = new Session(helper)) {
            float before = climate.temperature(level, pos);
            helper.assertTrue(before != 15f, "the test needs a temperature other than 15");
            helper.assertFalse(climate.hasSeasons(nether), "the Nether has no seasons");
            helper.assertTrue(climate.season(nether) != null, "but the date is known there");

            session.switchOff();
            if (!modifierRegistered) {
                climate.registerModifier(
                        ResourceLocation.fromNamespaceAndPath(KernMod.ID, "gametest_off"),
                        (modifierLevel, modifierPos) -> {
                            modifierCalls++;
                            return 0f;
                        });
                modifierRegistered = true;
            }
            modifierCalls = 0;
            helper.assertFalse(climate.isActive(), "active");
            for (ServerLevel dimension : List.of(level, nether)) {
                String name = " in " + dimension.dimension().location();
                helper.assertTrue(climate.season(dimension) == null, "date" + name);
                helper.assertFalse(climate.hasSeasons(dimension), "seasons" + name);
                helper.assertValueEqual(climate.temperature(dimension, pos), 15f, "temperature" + name);
                helper.assertValueEqual(climate.dayTemperature(dimension, pos), 15f, "temperature by day" + name);
            }
            helper.assertValueEqual(modifierCalls, 0, "modifier calls while off");
            assertBlockQueriesWork(helper, pos);

            session.switchOn();
            helper.assertTrue(climate.isActive(), "active again");
            helper.assertValueEqual(climate.temperature(level, pos), before, "temperature afterwards");
            helper.assertValueEqual(modifierCalls, 1, "modifier calls afterwards");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void calendarStandsStillWhileOff(GameTestHelper helper) {
        List<Integer> days = new ArrayList<>();
        Consumer<DayChangedEvent> onDay = event -> days.add(event.getCurrent().dayOfSeason());
        NeoForge.EVENT_BUS.addListener(DayChangedEvent.class, onDay);
        try (Session session = new Session(helper)) {
            CalendarSync.sendIfChanged(session.server);
            // One tick before day 6, which nobody has been told about yet.
            session.moveTo(5, 1);
            long ticks = session.calendar.elapsedTicks();
            session.switchOff();
            session.tick(100);
            helper.assertValueEqual(session.calendar.elapsedTicks(), ticks, "ticks while off");
            helper.assertValueEqual(days, List.of(), "events while off");
            helper.assertTrue(CalendarSync.sendIfChanged(session.server), "the date must not have been sent while off");

            session.switchOn();
            session.tick(1);
            helper.assertValueEqual(session.calendar.elapsedTicks(), ticks + 1, "ticks after switching on");
            helper.assertValueEqual(days, List.of(6), "events after switching on");
        } finally {
            NeoForge.EVENT_BUS.unregister(onDay);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void worldSaveKeepsCalendarFileWhileOff(GameTestHelper helper) throws IOException {
        try (Session session = new Session(helper)) {
            session.tick(1);
            session.saveWorld();
            Path file = session.server.getWorldPath(LevelResource.ROOT).resolve("data/raureif_kern_calendar.dat");
            byte[] content = Files.readAllBytes(file);
            FileTime written = Files.getLastModifiedTime(file);

            session.switchOff();
            session.tick(100);
            session.saveWorld();
            helper.assertFalse(CalendarData.of(session.server).isDirty(), "the calendar must not wait to be saved");
            helper.assertValueEqual(Files.getLastModifiedTime(file), written, "time of the last write while off");
            helper.assertTrue(Arrays.equals(Files.readAllBytes(file), content), "content while off");

            // Proves that the checks above would notice a write.
            session.switchOn();
            session.tick(1);
            session.saveWorld();
            helper.assertFalse(Arrays.equals(Files.readAllBytes(file), content), "content must change when on");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void onlyOperatorsAreToldOnJoin(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            helper.assertValueEqual(session.join(2), List.of("date"), "sent to an operator while active");
            session.switchOff();
            helper.assertValueEqual(
                    session.join(2), List.of(OtherSeasonMods.message().getString()), "sent to an operator while off");
            helper.assertValueEqual(session.join(0), List.of(), "sent to other players while off");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void commandsExplainWhyWhileOff(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.switchOff();
            long ticks = session.calendar.elapsedTicks();
            CommandDispatcher<CommandSourceStack> commands = new CommandDispatcher<>();
            EventHooks.onCommandRegister(
                    commands,
                    Commands.CommandSelection.DEDICATED,
                    CommandBuildContext.simple(
                            session.server.registryAccess(),
                            session.server.getWorldData().enabledFeatures()));
            for (int permission : new int[] {0, 4}) {
                CommandSourceStack source = session.server.createCommandSourceStack().withPermission(permission);
                for (String command : List.of(
                        "raureif", "raureif season", "raureif season set winter 5", "raureif climate", "raureif x y")) {
                    String answer;
                    try {
                        commands.execute(command, source);
                        answer = "no error";
                    } catch (CommandSyntaxException e) {
                        answer = e.getRawMessage().getString();
                    }
                    helper.assertValueEqual(answer, OtherSeasonMods.message().getString(), command);
                }
            }
            helper.assertValueEqual(session.calendar.elapsedTicks(), ticks, "ticks");
        }
        helper.succeed();
    }

    /** The warning screen and the chat use different placeholders, so each language has the text twice. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void warningIsTheSameEverywhere(GameTestHelper helper) throws IOException {
        for (String language : List.of("en_us", "de_de")) {
            JsonObject texts;
            try (InputStreamReader reader = new InputStreamReader(
                    KernMod.class.getResourceAsStream("/assets/raureif_kern/lang/" + language + ".json"),
                    StandardCharsets.UTF_8)) {
                texts = JsonParser.parseReader(reader).getAsJsonObject();
            }
            String chat = texts.get(OtherSeasonMods.MESSAGE_KEY).getAsString();
            String screen = texts.get(OtherSeasonMods.LOAD_WARNING_KEY).getAsString();
            helper.assertValueEqual(
                    FMLTranslations.parseFormat(screen, "Serene Seasons"),
                    String.format(chat, "Serene Seasons"),
                    language);
            // Whoever also removes Weite would damage a world that was created with it.
            helper.assertTrue(
                    language.equals("en_us")
                            ? chat.contains("except Weite and Wege. Keep Weite:")
                            : chat.contains("außer Weite und Wege. Behalte Weite:"),
                    "Weite in " + language);
        }
        try (Session session = new Session(helper)) {
            session.switchOff();
            // The IDs stand in for the names, because the mods are not installed.
            helper.assertValueEqual(OtherSeasonMods.names(), "sereneseasons + eclipticseasons", "names");
            helper.assertValueEqual(
                    OtherSeasonMods.message(),
                    Component.translatable(OtherSeasonMods.MESSAGE_KEY, OtherSeasonMods.names()),
                    "message");
        }
        helper.succeed();
    }

    private static void assertBlockQueriesWork(GameTestHelper helper, BlockPos pos) {
        ClimateApi climate = ClimateApi.get();
        ServerLevel level = helper.getLevel();
        // The test framework puts a barrier above the test.
        helper.assertTrue(climate.isSheltered(level, pos), "sheltered below the barrier");
        BlockPos high = pos.atY(200);
        helper.assertFalse(climate.isSheltered(level, high), "sheltered above the barrier");
        helper.assertFalse(climate.hasHeatSourceNearby(level, high, 5), "heat without a source");
        BlockState previous = level.getBlockState(high);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        level.setBlock(high, Blocks.MAGMA_BLOCK.defaultBlockState(), flags);
        try {
            helper.assertTrue(climate.hasHeatSourceNearby(level, high, 5), "heat from a magma block");
        } finally {
            level.setBlock(high, previous, flags);
        }
    }

    /**
     * Pretends that other season mods are installed, on a world in winter where the calendar runs without players. On
     * close, also after a failure, it undoes this and restores the calendar and the setting.
     */
    private static final class Session implements AutoCloseable {
        // The same as in the other tests, because NeoForge keeps a list of all names it has seen.
        private static final GameProfile PLAYER =
                new GameProfile(UUID.fromString("5e6bd2c2-7d0c-4f5e-9d52-3b0e6a1c9f47"), "calendar-test");

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final WorldCalendar calendar;
        private static final int LENGTH = 12;

        private final int previousLength = KernConfig.SEASON_LENGTH.getAsInt();
        private final long previousTicks;
        private final boolean previousPause = KernConfig.PAUSE_WHEN_EMPTY.getAsBoolean();

        Session(GameTestHelper helper) {
            this.helper = helper;
            server = helper.getLevel().getServer();
            calendar = CalendarData.of(server).calendar();
            previousTicks = calendar.elapsedTicks();
            KernConfig.SEASON_LENGTH.set(LENGTH);
            KernConfig.PAUSE_WHEN_EMPTY.set(false);
            moveTo(4, WorldCalendar.TICKS_PER_DAY);
        }

        void switchOff() {
            OtherSeasonMods.setInstalled(List.of("sereneseasons", "eclipticseasons"));
        }

        void switchOn() {
            OtherSeasonMods.setInstalled(List.of());
        }

        /** Moves to a day in winter, with the given number of ticks left before the next day. */
        void moveTo(int day, int ticksLeft) {
            calendar.moveTo(new CalendarDate(1, Season.WINTER, day, LENGTH));
            for (int i = ticksLeft; i < WorldCalendar.TICKS_PER_DAY; i++) {
                calendar.advance();
            }
        }

        void tick(int count) {
            for (int i = 0; i < count; i++) {
                EventHooks.fireServerTickPost(() -> true, server);
            }
        }

        /** Like the regular save of a running world, but waits until the files are written. */
        void saveWorld() {
            server.saveEverything(true, true, true);
        }

        /**
         * Fires the login of a player who is not added to the world, so nothing is saved for them.
         *
         * @return the chat messages they are sent, and "date" for the date
         */
        List<String> join(int permissionLevel) {
            CommonListenerCookie cookie = CommonListenerCookie.createInitial(PLAYER, false);
            ServerPlayer player = new ServerPlayer(server, helper.getLevel(), PLAYER, cookie.clientInformation()) {
                @Override
                protected int getPermissionLevel() {
                    return permissionLevel;
                }
            };
            Connection network = new Connection(PacketFlow.SERVERBOUND);
            EmbeddedChannel channel = new EmbeddedChannel(network);
            NetworkRegistry.configureMockConnection(network);
            new ServerGamePacketListenerImpl(server, network, player, cookie); // sets itself as player.connection
            // Otherwise the date would go to the players in the world instead.
            CalendarSync.sendIfChanged(server);
            EventHooks.firePlayerLoggedIn(player);
            List<String> received = new ArrayList<>();
            for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
                if (message instanceof ClientboundSystemChatPacket chat) {
                    received.add(chat.content().getString());
                } else if (message instanceof ClientboundCustomPayloadPacket packet
                        && packet.payload() instanceof CalendarPayload) {
                    received.add("date");
                }
            }
            return received;
        }

        @Override
        public void close() {
            switchOn();
            KernConfig.PAUSE_WHEN_EMPTY.set(previousPause);
            KernConfig.SEASON_LENGTH.set(previousLength);
            calendar.moveTo(new WorldCalendar(previousTicks).date(previousLength));
            while (calendar.elapsedTicks() < previousTicks) {
                calendar.advance();
            }
            CalendarData.of(server).setDirty();
        }
    }
}
